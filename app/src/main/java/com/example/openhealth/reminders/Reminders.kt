package com.example.openhealth.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.os.Build
import android.util.Log
import com.example.openhealth.App
import com.example.openhealth.data.HealthRepository
import com.example.openhealth.domain.DoseEvent
import com.example.openhealth.domain.DoseStatus
import com.example.openhealth.domain.Medication
import com.example.openhealth.domain.ProfiledSchedule
import com.example.openhealth.domain.ReminderAlarm
import com.example.openhealth.domain.ReminderPlanner
import com.example.openhealth.domain.Schedule
import com.example.openhealth.domain.SnoozePolicy
import com.example.openhealth.domain.StockCalculator
import com.example.openhealth.ui.profile.DoseLogic
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.ZoneId
import java.util.UUID

/**
 * Напоминания о приёме: будильники AlarmManager, уведомления и низкий остаток. Один экземпляр на приложение (App.kt).
 *
 * Состояние — набор ключей [ReminderAlarm.key] в SharedPreferences: по нему известно, что стоит в системе, и можно
 * это снять. Решение «что снять и что поставить» принимает чистый [ReminderPlanner]; здесь только вызовы системы и база.
 * Все изменения состояния идут под [mutex], чтобы перепланирование и обработка срабатывания не перемешивались.
 */
class Reminders(private val app: App) {
	private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
	private val mutex = Mutex()
	private val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
	private val alarmManager = app.getSystemService(AlarmManager::class.java)
	private val notifications = ReminderNotifications(app)

	/** Создаёт каналы уведомлений и перепланирует напоминания. Вызывается при старте приложения. */
	fun start() {
		notifications.createChannels()
		rescheduleAll()
	}

	/** Перепланирует все напоминания: после изменения графика или препарата. */
	fun rescheduleAll() = launchSafely { reschedule() }

	/** Проверяет низкий остаток препарата: уведомляет один раз, при пересечении порога. */
	fun checkLowStock(profileId: String, medicationId: String) = launchSafely { lowStockCheck(profileId, medicationId) }

	/** Выполняет [block] в фоне и завершает [result] после него: для BroadcastReceiver с goAsync(). */
	fun runAsync(result: BroadcastReceiver.PendingResult, block: suspend () -> Unit) = launchSafely(result, block)

	/** Перепланирует все напоминания: после перезагрузки и смены часового пояса (будильники системой сбрасываются). */
	suspend fun reschedule() = mutex.withLock { applyChanges(fired = null) }

	/** Срабатывание будильника: ставит следующий приём графика и показывает уведомление, если приём ещё не отмечен. */
	suspend fun onDoseDue(alarm: ReminderAlarm) = mutex.withLock {
		applyChanges(fired = alarm)
		notifyIfDue(alarm)
	}

	/**
	 * «Отложить» из уведомления: закрывает уведомление и ставит разовый будильник на [SnoozePolicy.fireAt] для того же
	 * графика и момента. Отметку не создаёт. Отложенный будильник не входит в состояние планировщика, поэтому
	 * перепланирование его не снимает.
	 */
	suspend fun snooze(alarm: ReminderAlarm) {
		notifications.cancelDose(alarm)
		if (!profileExists(alarm.profileId)) return
		val repo = app.registry.repository(alarm.profileId)
		val schedule = repo.findSchedule(alarm.scheduleId)
		val marked = repo.doseAt(alarm.scheduleId, alarm.atMillis) != null
		if (!SnoozePolicy.allowed(schedule != null, schedule?.remindersEnabled == true, marked)) return
		val minutes = SnoozePolicy.normalize(app.settings.settings.first().snoozeMinutes)
		val at = SnoozePolicy.fireAt(System.currentTimeMillis(), minutes)
		val pending = PendingIntent.getBroadcast(
			app, snoozeRequestCode(alarm), ReminderIntents.snoozeIntent(app, alarm),
			PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
		)
		setExact(pending, at)
	}

	/** Срабатывание отложенного приёма: повторно показывает уведомление, если приём ещё не отмечен. */
	suspend fun onSnoozeDue(alarm: ReminderAlarm) = notifyIfDue(alarm)

	/** Уведомление о приёме, если график ещё напоминает и приём не отмечен. */
	private suspend fun notifyIfDue(alarm: ReminderAlarm) {
		if (!profileExists(alarm.profileId)) return
		val repo = app.registry.repository(alarm.profileId)
		val schedule = repo.findSchedule(alarm.scheduleId)?.takeIf { it.remindersEnabled } ?: return
		val medication = repo.findMedication(schedule.medicationId) ?: return
		if (repo.doseAt(schedule.id, alarm.atMillis) != null) return
		notifications.showDose(alarm, medication, schedule)
	}

	/** Отметка приёма из уведомления: «принял» или «пропустил». Списывает остаток так же, как отметка на экране. */
	suspend fun markDose(alarm: ReminderAlarm, status: DoseStatus) {
		notifications.cancelDose(alarm)
		if (!profileExists(alarm.profileId)) return
		val repo = app.registry.repository(alarm.profileId)
		val schedule = repo.findSchedule(alarm.scheduleId) ?: return
		val medication = repo.findMedication(schedule.medicationId) ?: return
		val now = System.currentTimeMillis()
		val previous = repo.doseAt(schedule.id, alarm.atMillis)
		val next = DoseLogic.plannedMark(previous, status, medication.id, schedule, alarm.atMillis, now, UUID.randomUUID().toString())
		repo.saveDoseEvent(next.copy(updatedAt = now))
		val updated = DoseLogic.stockAfter(medication, previous, next)
		if (!DoseLogic.sameAmount(updated.stockAmount, medication.stockAmount)) {
			repo.saveMedication(updated.copy(updatedAt = now))
			lowStockCheck(alarm.profileId, medication.id)
		}
	}

	/** Сводит системные будильники с графиками. Вызывать под [mutex]. */
	private suspend fun applyChanges(fired: ReminderAlarm?) {
		val previous = loadAlarms()
		val changes = ReminderPlanner.changes(previous, activeSchedules(), System.currentTimeMillis(), ZoneId.systemDefault(), fired)
		changes.toCancel.forEach { cancelSystemAlarm(it) }
		changes.toSet.forEach { setSystemAlarm(it) }
		val kept = previous.filterNot { it == fired || it in changes.toCancel }
		saveAlarms(kept.toSet() + changes.toSet)
	}

	/** Графики всех профилей, у которых препарат не удалён. Ошибка чтения одного профиля прерывает перепланирование: тогда его будильники не трогаются. */
	private suspend fun activeSchedules(): List<ProfiledSchedule> = app.registry.profiles.first().flatMap { profile ->
		val repo = app.registry.repository(profile.id)
		val medicationIds = repo.observeMedications().first().map { it.id }.toSet()
		repo.observeSchedules().first().filter { it.medicationId in medicationIds }.map { ProfiledSchedule(profile.id, it) }
	}

	private fun setSystemAlarm(alarm: ReminderAlarm) {
		val pending = PendingIntent.getBroadcast(
			app, requestCode(alarm), ReminderIntents.alarmIntent(app, alarm),
			PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
		)
		setExact(pending, alarm.atMillis)
	}

	/** Ставит [pending] на [atMillis]: точно, если разрешено, иначе неточно. */
	private fun setExact(pending: PendingIntent, atMillis: Long) {
		val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
		try {
			if (exact) {
				alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pending)
			} else {
				// Точные будильники не разрешены: напоминание придёт с небольшой задержкой, но придёт
				alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pending)
			}
		} catch (e: SecurityException) {
			// Разрешение отозвано между проверкой и постановкой: ставим неточный будильник, чтобы приём не потерялся
			alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pending)
		}
	}

	private fun cancelSystemAlarm(alarm: ReminderAlarm) {
		val pending = PendingIntent.getBroadcast(
			app, requestCode(alarm), ReminderIntents.alarmIntent(app, alarm),
			PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
		) ?: return
		alarmManager.cancel(pending)
		pending.cancel()
	}

	/** Профиль ещё существует. Репозиторий удалённого профиля не открываем: это создало бы его файл базы заново. */
	private suspend fun profileExists(profileId: String): Boolean = app.registry.profile(profileId).first() != null

	private suspend fun lowStockCheck(profileId: String, medicationId: String) {
		if (!profileExists(profileId)) return
		val medication = app.registry.repository(profileId).observeMedications().first().firstOrNull { it.id == medicationId }
		val flag = lowStockFlag(profileId, medicationId)
		when {
			medication == null || !StockCalculator.needsLowStockNotice(medication) -> prefs.edit().remove(flag).apply()
			prefs.getBoolean(flag, false) -> Unit
			else -> {
				notifications.showLowStock(profileId, medication)
				prefs.edit().putBoolean(flag, true).apply()
			}
		}
	}

	private fun loadAlarms(): List<ReminderAlarm> =
		prefs.getStringSet(KEY_ALARMS, null).orEmpty().map { ReminderAlarm.fromKey(it) }

	private fun saveAlarms(alarms: Set<ReminderAlarm>) {
		prefs.edit().putStringSet(KEY_ALARMS, alarms.map { it.key }.toSet()).apply()
	}

	private fun launchSafely(result: BroadcastReceiver.PendingResult? = null, block: suspend () -> Unit) {
		scope.launch {
			try {
				block()
			} catch (e: Exception) {
				Log.w(TAG, "Напоминания не обновлены", e)
			} finally {
				result?.finish()
			}
		}
	}

	companion object {
		internal const val PREFS = "reminders"
		private const val KEY_ALARMS = "alarms"
		private const val TAG = "Reminders"

		/** requestCode PendingIntent: уникален для пары график + момент, поэтому совпадает у одного будильника при снятии и постановке. */
		private fun requestCode(alarm: ReminderAlarm): Int = alarm.key.hashCode()

		/** requestCode отложенного будильника: отдельный от основного, чтобы они не подменяли друг друга. */
		private fun snoozeRequestCode(alarm: ReminderAlarm): Int = "${alarm.key}|snooze".hashCode()

		/** Ключ флага «низкий остаток уже показан»: сбрасывается, когда остаток снова выше порога. */
		internal fun lowStockFlag(profileId: String, medicationId: String): String = "low|$profileId|$medicationId"
	}
}

private suspend fun HealthRepository.findSchedule(id: String): Schedule? =
	observeSchedules().first().firstOrNull { it.id == id }

private suspend fun HealthRepository.findMedication(id: String): Medication? =
	observeMedications().first().firstOrNull { it.id == id }

/** Отметка планового приёма этого графика на момент [plannedAt], если она уже есть. */
private suspend fun HealthRepository.doseAt(scheduleId: String, plannedAt: Long): DoseEvent? =
	observeDoseEvents(plannedAt, plannedAt + 1).first().firstOrNull { it.scheduleId == scheduleId && it.plannedAt == plannedAt }
