package com.example.openhealth.reminders

import com.example.openhealth.domain.BuiltinRecordType
import com.example.openhealth.domain.DoseAttribution
import com.example.openhealth.domain.RecordType
import java.time.Instant
import android.content.BroadcastReceiver
import android.app.Notification
import android.content.Context
import android.os.Build
import com.example.openhealth.domain.ProfileColorMode
import android.util.Log
import com.example.openhealth.App
import com.example.openhealth.data.HealthRepository
import com.example.openhealth.domain.DoseEvent
import com.example.openhealth.domain.DoseKey
import com.example.openhealth.domain.DoseStatus
import com.example.openhealth.domain.MissedDoses
import com.example.openhealth.domain.Medication
import com.example.openhealth.domain.ProfiledSchedule
import com.example.openhealth.domain.MeasurementPlan
import com.example.openhealth.domain.ScheduleCalculator
import com.example.openhealth.domain.ReminderAlarm
import com.example.openhealth.domain.ReminderChanges
import com.example.openhealth.domain.ReminderPlanner
import com.example.openhealth.domain.Schedule
import com.example.openhealth.domain.SnoozePolicy
import com.example.openhealth.domain.StockCalculator
import com.example.openhealth.ui.profile.DoseLogic
import com.example.openhealth.ui.theme.seedIconColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.UUID

/**
 * Напоминания: приёмы (будильники графиков), отложенные приёмы, напоминания о записях и низкий остаток.
 * Один экземпляр на приложение (App.kt).
 *
 * Состояние — наборы ключей [ReminderAlarm.key] в SharedPreferences: по ним известно, что стоит в системе, и это можно снять.
 * Решение «что снять и что поставить» принимает чистый [ReminderPlanner]; здесь только вызовы системы и база.
 * Все изменения состояния идут под [mutex], чтобы перепланирование и обработка срабатывания не перемешивались.
 */
class Reminders(private val app: App) {
	private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
	private val mutex = Mutex()
	private val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
	private val notifications = ReminderNotifications(app)
	private val zone: ZoneId get() = ZoneId.systemDefault()

	/** Создаёт каналы уведомлений и перепланирует напоминания. Вызывается при старте приложения. */
	fun start() {
		rescheduleAll()
	}

	/** Перепланирует все напоминания: после изменения графика или препарата. */
	fun rescheduleAll() = launchSafely {
		// Названия каналов в настройках Android — на языке, выбранном сейчас
		notifications.createChannels()
		if (exactStateChanged()) rescheduleExact() else reschedule()
	}

	/** Разрешение на точные будильники выдали или отозвали с прошлой постановки: стоящие будильники надо поставить заново. */
	private fun exactStateChanged(): Boolean =
		!prefs.contains(KEY_EXACT) || prefs.getBoolean(KEY_EXACT, false) != ReminderPermissions.exactAlarmsAllowed(app)

	/**
	 * Ставит все будильники заново: после выдачи разрешения на точные. Планировщик не трогает неизменившиеся будильники,
	 * поэтому без этого уже стоящие неточные (с окном до часа) остались бы такими. Повторы и отсрочки ставятся тоже.
	 */
	suspend fun rescheduleExact() = mutex.withLock {
		prefs.edit().remove(KEY_DOSE_ALARMS).remove(KEY_RECORD_ALARMS).apply()
		rearmRepeats()
		rescheduleLocked()
	}

	/** Повторы и отсрочки приёмов и измерений, которые ещё впереди, ставятся заново тем же моментом. */
	private fun rearmRepeats() {
		val now = System.currentTimeMillis()
		for ((key, at) in loadRepeats()) {
			if (at <= now || key.startsWith(RECORD_SNOOZE_PREFIX)) continue
			if (key.startsWith(RECORD_REPEAT_PREFIX)) {
				val alarm = ReminderAlarm.fromKey(key.removePrefix(RECORD_REPEAT_PREFIX))
				SystemAlarms.set(app, ReminderIntents.recordRepeatIntent(app, alarm), recordRepeatRequestCode(alarm), at)
			} else {
				val alarm = ReminderAlarm.fromKey(key)
				SystemAlarms.set(app, ReminderIntents.snoozeIntent(app, alarm), snoozeRequestCode(alarm), at)
			}
		}
	}

	/** Проверяет низкий остаток препарата: уведомляет один раз, при пересечении порога. */
	fun checkLowStock(profileId: String, medicationId: String) = launchSafely { lowStockCheck(profileId, medicationId) }

	/** Выполняет [block] в фоне и завершает [result] после него: для BroadcastReceiver с goAsync(). */
	fun runAsync(result: BroadcastReceiver.PendingResult, block: suspend () -> Unit) = launchSafely(result, block)

	/** Перепланирует все напоминания: после перезагрузки и смены часового пояса (будильники системой сбрасываются). */
	suspend fun reschedule() = mutex.withLock { rescheduleLocked() }

	private suspend fun rescheduleLocked() {
		prefs.edit().putBoolean(KEY_EXACT, ReminderPermissions.exactAlarmsAllowed(app)).apply()
		purgeOrphanedNotices()
		syncPendingDoses(nowLocal())
		applyDoseChanges(fired = null)
		applyRecordChanges(fired = null)
		syncRecordNotices(nowLocal())
		scheduleMissedChecks()
		sweepLowStock()
		notifications.pruneSummaries()
		scheduleHeartbeat()
	}

	/** Остатки всех препаратов проверяются заново: «хватит на N дней» уменьшается со временем и без приёмов. Под [mutex]. */
	private suspend fun sweepLowStock() {
		for (profile in app.registry.profiles.first()) {
			for (medication in app.registry.repository(profile.id).observeMedications().first()) {
				if (medication.lowStockNotify && medication.stockAmount != null) lowStockCheck(profile.id, medication.id)
			}
		}
	}

	/** Страховочный будильник: раз в несколько часов сверяет уведомления с дневником, даже если цепочка будильников оборвалась. */
	suspend fun onHeartbeat() = mutex.withLock {
		purgeOrphanedNotices()
		syncPendingDoses(nowLocal())
		syncRecordNotices(nowLocal())
		sweepLowStock()
		notifications.pruneSummaries()
		scheduleHeartbeat()
	}

	/** Пользователь смахнул уведомление приёма: если приём всё ещё ждёт, оно вернётся через срок отсрочки по умолчанию. */
	suspend fun onDismissed(alarm: ReminderAlarm) = mutex.withLock {
		if (!profileExists(alarm.profileId)) return@withLock
		val repo = app.registry.repository(alarm.profileId)
		val schedule = repo.findSchedule(alarm.scheduleId)?.takeIf { it.remindersEnabled } ?: return@withLock
		val event = repo.doseFor(schedule.id, alarm.atMillis)
		if (event?.status in closedDoseStatuses) return@withLock
		armRepeat(alarm, force = true, repo = repo)
	}

	/** Ежедневная проверка порога ночного приёма: помечает пропущенные и снимает их уведомления. Ставит следующую проверку. */
	suspend fun onMissedCheck() = mutex.withLock {
		purgeOrphanedNotices()
		syncPendingDoses(nowLocal())
		scheduleMissedChecks()
	}

	/** Срабатывание будильника приёма: ставит следующий приём графика и показывает уведомление, если приём ещё не отмечен. */
	suspend fun onDoseDue(alarm: ReminderAlarm) = mutex.withLock {
		applyDoseChanges(fired = alarm)
		notifyIfDue(alarm)
	}

	/**
	 * Срабатывание напоминания о записи: ставит следующее и показывает уведомление, если пора. Сначала подтягивается
	 * Health Connect: если измерение уже сделано (умные весы), уведомления не будет.
	 */
	suspend fun onRecordDue(alarm: ReminderAlarm) {
		refreshFromHealthConnect(alarm)
		mutex.withLock {
			applyRecordChanges(fired = alarm)
			notifyRecordIfDue(alarm)
		}
	}

	/**
	 * Проверка Health Connect, пока висит уведомление измерения: измерение с весов или часов закрывает плановое, и
	 * уведомление пропадает, даже если приложение закрыто. Пока измерение ждёт, проверка ставится снова.
	 */
	suspend fun onRecordPoll(alarm: ReminderAlarm) {
		refreshFromHealthConnect(alarm)
		mutex.withLock {
			val type = openRecordType(alarm)
			if (type == null) return@withLock dropRecordNotice(alarm)
			// Отложенное измерение не опрашивается: проверка вернётся вместе с уведомлением
			if ((loadRepeats()[RECORD_SNOOZE_PREFIX + alarm.key] ?: 0L) > System.currentTimeMillis()) return@withLock
			armHealthConnectPoll(alarm, type, force = true)
		}
	}

	/** Вид открытого планового измерения [alarm]: оно напоминает, не внесено и срок не вышел. `null` — уведомление не нужно. */
	private suspend fun openRecordType(alarm: ReminderAlarm): RecordType? {
		if (!profileExists(alarm.profileId)) return null
		val repo = app.registry.repository(alarm.profileId)
		val schedule = repo.observeMeasurementSchedules().first().firstOrNull { it.id == alarm.scheduleId }?.takeIf { it.remindersEnabled } ?: return null
		val type = repo.observeRecordTypes(activeOnly = true).first().firstOrNull { it.id == schedule.typeId } ?: return null
		val moment = Instant.ofEpochMilli(alarm.atMillis).atZone(zone).toLocalDateTime()
		if (isMeasurementDone(alarm.profileId, repo, schedule.typeId, moment) || recordDeadlinePassed(repo, moment)) return null
		return type
	}

	/**
	 * Фоновая сверка с Health Connect профиля [alarm] перед решением об уведомлении измерения. Вне [mutex]: сверка сама
	 * перепланирует напоминания, если что-то пришло. Ничего не делает, если вид не загружается или нет фонового доступа.
	 */
	private suspend fun refreshFromHealthConnect(alarm: ReminderAlarm) {
		val kind = recordKind(alarm) ?: return
		app.healthConnect.syncForReminder(alarm.profileId, kind)
	}

	/** Встроенный вид планового измерения [alarm] (вес, давление…): только их приносит Health Connect. */
	private suspend fun recordKind(alarm: ReminderAlarm): BuiltinRecordType? {
		if (!profileExists(alarm.profileId)) return null
		val repo = app.registry.repository(alarm.profileId)
		val schedule = repo.observeMeasurementSchedules().first().firstOrNull { it.id == alarm.scheduleId } ?: return null
		return repo.observeRecordTypes(activeOnly = true).first().firstOrNull { it.id == schedule.typeId }?.builtinKey
	}

	/**
	 * Ставит проверку Health Connect для показанного уведомления измерения через [HEALTH_CONNECT_POLL_MILLIS], если этот
	 * вид загружается в фоне. [force] — заменить стоящую; без него уже стоящая не трогается (иначе каждая сверка отодвигала бы её).
	 */
	private suspend fun armHealthConnectPoll(alarm: ReminderAlarm, type: RecordType, force: Boolean) {
		val intent = ReminderIntents.recordPollIntent(app, alarm)
		val code = recordPollRequestCode(alarm)
		if (!app.healthConnect.importsInBackground(alarm.profileId, type.builtinKey)) return SystemAlarms.cancel(app, intent, code)
		if (!force && SystemAlarms.exists(app, intent, code)) return
		SystemAlarms.set(app, intent, code, System.currentTimeMillis() + HEALTH_CONNECT_POLL_MILLIS, exact = false)
	}

	/**
	 * «Отложить» из уведомления: закрывает уведомление и ставит разовый будильник для того же графика и момента.
	 * [minutes] — на сколько минут; `null` — длительность по умолчанию из настроек. Отметку не создаёт.
	 * Отложенный будильник не входит в состояние планировщика, поэтому перепланирование его не снимает.
	 */
	suspend fun snooze(alarm: ReminderAlarm, minutes: Int? = null) {
		val at = SnoozePolicy.fireAt(System.currentTimeMillis(), minutes ?: snoozeMinutes())
		snoozeUntil(alarm, at)
	}

	/**
	 * «Отложить» на свой момент [atMillis] (epoch millis). Момент в прошлом или отметка приёма отменяют отсрочку.
	 * Под [mutex]: нажатие в уведомлении часто будит процесс, и тут же идёт перепланирование при старте приложения —
	 * без блокировки оно могло прочитать приём ещё не отложенным и перебить будильник отсрочки.
	 */
	suspend fun snoozeUntil(alarm: ReminderAlarm, atMillis: Long) = mutex.withLock { snoozeLocked(alarm, atMillis) }

	private suspend fun snoozeLocked(alarm: ReminderAlarm, atMillis: Long) {
		dropNotice(alarm)
		if (atMillis <= System.currentTimeMillis()) return
		if (!profileExists(alarm.profileId)) return
		val repo = app.registry.repository(alarm.profileId)
		val schedule = repo.findSchedule(alarm.scheduleId) ?: return
		val closed = repo.doseFor(alarm.scheduleId, alarm.atMillis)?.let { it.status in closedDoseStatuses } == true
		if (closed) return
		// Отсрочка записывается в приём (SNOOZED) всегда — её видно на экране, даже если график не напоминает.
		// Повторное уведомление ставится, только если напоминания графика включены.
		repo.snoozeDose(DoseKey(schedule.id, schedule.medicationId, alarm.atMillis), atMillis)
		if (SnoozePolicy.allowed(true, schedule.remindersEnabled, false)) {
			SystemAlarms.set(app, ReminderIntents.snoozeIntent(app, alarm), snoozeRequestCode(alarm), atMillis)
			// Момент отсрочки запоминается, как у повтора: если система снимет будильник, он будет поставлен заново
			synchronized(prefs) { saveRepeats(loadRepeats() + (alarm.key to atMillis)) }
			addNotice(alarm)
		}
		renderNotices(alarm.profileId, alert = false)
	}

	/** Срабатывание отложенного приёма: повторно показывает уведомление, если приём ещё не отмечен. */
	suspend fun onSnoozeDue(alarm: ReminderAlarm) = mutex.withLock { notifyIfDue(alarm, repeat = true) }

	/** Приёмы профиля, которые сейчас ждут отметки и показываются уведомлением: наступили, срок не вышел, не отмечены. */
	private suspend fun pendingNotices(profileId: String): List<PendingNotice> {
		if (!profileExists(profileId)) return emptyList()
		val repo = app.registry.repository(profileId)
		val nowLocal = nowLocal()
		val today = nowLocal.toLocalDate()
		val threshold = repo.observeNightThreshold().first()
		val nowMillis = System.currentTimeMillis()
		val medications = repo.observeMedications().first().associateBy { it.id }
		return repo.observeSchedules().first().filter { it.remindersEnabled }.flatMap { schedule ->
			val medication = medications[schedule.medicationId] ?: return@flatMap emptyList()
			ScheduleCalculator.plannedMoments(schedule, today.minusDays(1), today)
				.filter { MissedDoses.isPending(it, nowLocal, threshold) }
				.mapNotNull { moment ->
					val alarm = ReminderAlarm(profileId, schedule.id, moment.atZone(zone).toInstant().toEpochMilli())
					if (waitsForNotice(repo.doseFor(schedule.id, alarm.atMillis), nowMillis)) PendingNotice(alarm, medication, schedule) else null
				}
		}.sortedBy { it.alarm.atMillis }
	}

	/**
	 * Приводит уведомления приёмов профиля к дневнику: один приём — своё уведомление с кнопками, два и больше — одно
	 * объединённое (отдельные снимаются). [alert] — прозвучать заново (наступил новый приём или сработал повтор).
	 */
	private suspend fun renderNotices(profileId: String, alert: Boolean) {
		val pending = pendingNotices(profileId)
		val minutes = snoozeMinutes()
		if (pending.size >= 2) {
			pending.forEach { notifications.cancelDose(it.alarm) }
			notifications.showDoseGroup(profileId, pending.map { it.medication to it.schedule }, minutes, alert, lookFor(profileId))
		} else {
			notifications.cancelDoseGroup(profileId)
			pending.firstOrNull()?.let { notifications.showDose(it.alarm, it.medication, it.schedule, minutes, alert, lookFor(profileId)) }
		}
	}

	/** «Принять все» и «Пропустить все» из объединённого уведомления: отмечает все ожидающие приёмы профиля. */
	suspend fun markGroup(profileId: String, status: DoseStatus) = mutex.withLock {
		pendingNotices(profileId).forEach { markDoseLocked(it.alarm, status) }
	}

	/** «Отложить» из объединённого уведомления: откладывает все ожидающие приёмы профиля на срок по умолчанию. */
	suspend fun snoozeGroup(profileId: String) = mutex.withLock {
		val at = SnoozePolicy.fireAt(System.currentTimeMillis(), snoozeMinutes())
		pendingNotices(profileId).forEach { snoozeLocked(it.alarm, at) }
	}

	/** Смахнули объединённое уведомление: повторы всех его приёмов ставятся заново. */
	suspend fun onGroupDismissed(profileId: String) = mutex.withLock {
		if (!profileExists(profileId)) return@withLock
		val repo = app.registry.repository(profileId)
		pendingNotices(profileId).forEach { armRepeat(it.alarm, force = true, repo = repo) }
	}

	/** Отметка приёма из уведомления: «принял» или «пропустил». Списывает остаток так же, как отметка на экране. */
	suspend fun markDose(alarm: ReminderAlarm, status: DoseStatus) = mutex.withLock { markDoseLocked(alarm, status) }

	private suspend fun markDoseLocked(alarm: ReminderAlarm, status: DoseStatus) {
		dropNotice(alarm)
		if (!profileExists(alarm.profileId)) return
		val repo = app.registry.repository(alarm.profileId)
		val schedule = repo.findSchedule(alarm.scheduleId) ?: return
		val medication = repo.findMedication(schedule.medicationId) ?: return
		val now = System.currentTimeMillis()
		val previous = repo.doseFor(schedule.id, alarm.atMillis)
		val next = DoseLogic.plannedMark(previous, status, medication.id, schedule, alarm.atMillis, now, DoseKey(schedule.id, medication.id, alarm.atMillis).eventId())
		// Отметка «Принял» ставит takenAt = now; день приёма определит ночное правило по takenAt
		val key = DoseKey(schedule.id, medication.id, alarm.atMillis)
		when (status) {
			DoseStatus.TAKEN -> repo.markTaken(key, takenAt = now, dosage = next.dosage, note = next.note)
			DoseStatus.SKIPPED -> repo.markSkipped(key, note = next.note)
			else -> repo.saveDoseEvent(next.copy(updatedAt = now))
		}
		val updated = DoseLogic.stockAfter(medication, previous, next, listOf(schedule))
		if (!DoseLogic.sameAmount(updated.stockAmount, medication.stockAmount)) {
			repo.saveMedication(updated.copy(updatedAt = now))
			lowStockCheck(alarm.profileId, medication.id)
		}
		renderNotices(alarm.profileId, alert = false)
	}

	/** Уведомление о приёме, если график ещё напоминает и приём не отмечен. */
	/**
	 * Уведомление о приёме, если график ещё напоминает и приём не отмечен. После показа ставится повтор через срок
	 * отсрочки по умолчанию: пока приём не принят и не пропущен, уведомление снова звенит и всплывает (до ночного
	 * порога). Повтор — тот же разовый будильник, что и «Отложить», поэтому новая отсрочка его заменяет.
	 * [repeat] — показ по повтору или отсрочке: уведомление пересоздаётся, чтобы прозвучать заново.
	 */
	private suspend fun notifyIfDue(alarm: ReminderAlarm, repeat: Boolean = false) {
		if (!profileExists(alarm.profileId)) return dropNotice(alarm)
		val repo = app.registry.repository(alarm.profileId)
		// График или препарат удалён, напоминания выключены: ни уведомления, ни повтора быть не должно
		val schedule = repo.findSchedule(alarm.scheduleId)?.takeIf { it.remindersEnabled } ?: return dropNotice(alarm)
		val medication = repo.findMedication(schedule.medicationId) ?: return dropNotice(alarm)
		val nowMillis = System.currentTimeMillis()
		if (!waitsForNotice(repo.doseFor(schedule.id, alarm.atMillis), nowMillis)) return
		val minutes = snoozeMinutes()
		addNotice(alarm)
		armRepeat(alarm, force = true, repo = repo)
		// Несколько приёмов, которые пора принять, показываются одним уведомлением
		renderNotices(alarm.profileId, alert = true)
	}

	/**
	 * Ставит повтор неотмеченного приёма (через срок отсрочки по умолчанию, до ночного порога) и запоминает его момент:
	 * [force] — заменить уже стоящий. Без [force] повтор ставится, только если запомненный уже прошёл или его нет: наличие
	 * PendingIntent об этом не говорит (он остаётся и после срабатывания будильника).
	 */
	private suspend fun armRepeat(alarm: ReminderAlarm, force: Boolean, repo: HealthRepository) {
		val nowMillis = System.currentTimeMillis()
		val remembered = loadRepeats()[alarm.key]
		if (!force && remembered != null && remembered > nowMillis) {
			// Повтор уже назначен: ставим его заново тем же моментом — после перезагрузки или остановки приложения
			// системного будильника могло уже не быть, а запомненный момент остался
			return SystemAlarms.set(app, ReminderIntents.snoozeIntent(app, alarm), snoozeRequestCode(alarm), remembered)
		}
		val planned = Instant.ofEpochMilli(alarm.atMillis).atZone(zone).toLocalDateTime()
		val deadline = DoseAttribution.deadline(planned, repo.observeNightThreshold().first()).atZone(zone).toInstant().toEpochMilli()
		val at = SnoozePolicy.repeatAt(nowMillis, snoozeMinutes(), deadline)
		if (at == null) return forgetRepeat(alarm)
		SystemAlarms.set(app, ReminderIntents.snoozeIntent(app, alarm), snoozeRequestCode(alarm), at)
		synchronized(prefs) { saveRepeats(loadRepeats() + (alarm.key to at)) }
	}

	private fun forgetRepeat(alarm: ReminderAlarm) = synchronized(prefs) { saveRepeats(loadRepeats() - alarm.key) }

	/** Момент ближайшего повтора каждого уведомления: ключ [ReminderAlarm.key] → epoch millis. */
	private fun loadRepeats(): Map<String, Long> = prefs.getStringSet(KEY_REPEATS, null).orEmpty().mapNotNull { entry ->
		val index = entry.lastIndexOf('#')
		entry.substring(index + 1).toLongOrNull()?.let { entry.substring(0, index) to it }
	}.toMap()

	private fun saveRepeats(repeats: Map<String, Long>) {
		prefs.edit().putStringSet(KEY_REPEATS, repeats.map { "${it.key}#${it.value}" }.toSet()).apply()
	}

	/**
	 * Уведомление о записи. Если отсчёт сместился (запись внесли после постановки будильника), момент уже не совпадает
	 * с расчётом: такое напоминание не нужно, а следующее уже поставлено перепланированием.
	 */
	private suspend fun notifyRecordIfDue(alarm: ReminderAlarm, repeat: Boolean = false) {
		if (!profileExists(alarm.profileId)) return dropRecordNotice(alarm)
		val repo = app.registry.repository(alarm.profileId)
		val schedule = repo.observeMeasurementSchedules().first().firstOrNull { it.id == alarm.scheduleId }?.takeIf { it.remindersEnabled }
			?: return dropRecordNotice(alarm)
		val type = repo.observeRecordTypes(activeOnly = true).first().firstOrNull { it.id == schedule.typeId } ?: return dropRecordNotice(alarm)
		val moment = Instant.ofEpochMilli(alarm.atMillis).atZone(zone).toLocalDateTime()
		if (isMeasurementDone(alarm.profileId, repo, schedule.typeId, moment) || recordDeadlinePassed(repo, moment)) return dropRecordNotice(alarm)
		// Отсрочка отработала: дальше повторы идут как обычно
		synchronized(prefs) { saveRepeats(loadRepeats() - (RECORD_SNOOZE_PREFIX + alarm.key)) }
		notifications.showRecord(alarm, type, snoozeMinutes(), alert = repeat, look = lookFor(alarm.profileId))
		armRecordRepeat(alarm, force = true, repo = repo)
		armHealthConnectPoll(alarm, type, force = false)
	}

	/** Срок измерения вышел: ночной порог после планового момента, как у приёма. */
	private suspend fun recordDeadlinePassed(repo: HealthRepository, moment: LocalDateTime): Boolean {
		val deadline = DoseAttribution.deadline(moment, repo.observeNightThreshold().first()).atZone(zone).toInstant().toEpochMilli()
		return System.currentTimeMillis() >= deadline
	}

	/** Повтор уведомления измерения, как у приёма ([armRepeat]): через срок отсрочки по умолчанию, до ночного порога. */
	private suspend fun armRecordRepeat(alarm: ReminderAlarm, force: Boolean, repo: HealthRepository) {
		val nowMillis = System.currentTimeMillis()
		val key = RECORD_REPEAT_PREFIX + alarm.key
		val remembered = loadRepeats()[key]
		if (!force && remembered != null && remembered > nowMillis) {
			// Как у приёма: назначенный повтор ставится заново тем же моментом, если система его сняла
			return SystemAlarms.set(app, ReminderIntents.recordRepeatIntent(app, alarm), recordRepeatRequestCode(alarm), remembered)
		}
		val planned = Instant.ofEpochMilli(alarm.atMillis).atZone(zone).toLocalDateTime()
		val deadline = DoseAttribution.deadline(planned, repo.observeNightThreshold().first()).atZone(zone).toInstant().toEpochMilli()
		val at = SnoozePolicy.repeatAt(nowMillis, snoozeMinutes(), deadline)
		if (at == null) return synchronized(prefs) { saveRepeats(loadRepeats() - key) }
		SystemAlarms.set(app, ReminderIntents.recordRepeatIntent(app, alarm), recordRepeatRequestCode(alarm), at)
		synchronized(prefs) { saveRepeats(loadRepeats() + (key to at)) }
	}

	/** Снимает уведомление измерения и его повтор. */
	private fun dropRecordNotice(alarm: ReminderAlarm) {
		notifications.cancelRecord(alarm)
		SystemAlarms.cancel(app, ReminderIntents.recordRepeatIntent(app, alarm), recordRepeatRequestCode(alarm))
		SystemAlarms.cancel(app, ReminderIntents.recordPollIntent(app, alarm), recordPollRequestCode(alarm))
		synchronized(prefs) { saveRepeats(loadRepeats() - (RECORD_REPEAT_PREFIX + alarm.key) - (RECORD_SNOOZE_PREFIX + alarm.key)) }
	}

	/** Повторное срабатывание уведомления измерения: показывается заново (со звуком), если записи всё ещё нет. */
	suspend fun onRecordRepeat(alarm: ReminderAlarm) {
		refreshFromHealthConnect(alarm)
		mutex.withLock { notifyRecordIfDue(alarm, repeat = true) }
	}

	/** Смахнули уведомление измерения: оно вернётся через срок отсрочки по умолчанию, пока записи нет. */
	suspend fun onRecordDismissed(alarm: ReminderAlarm) = mutex.withLock {
		if (!profileExists(alarm.profileId)) return@withLock
		val repo = app.registry.repository(alarm.profileId)
		val schedule = repo.observeMeasurementSchedules().first().firstOrNull { it.id == alarm.scheduleId } ?: return@withLock
		val moment = Instant.ofEpochMilli(alarm.atMillis).atZone(zone).toLocalDateTime()
		if (isMeasurementDone(alarm.profileId, repo, schedule.typeId, moment)) return@withLock
		armRecordRepeat(alarm, force = true, repo = repo)
	}

	/** Измерение на [moment] уже внесено: записей этого вида за день не меньше, чем плановых измерений до него включительно. */
	// Записи из Health Connect, скрытые в профиле, не считаются: как и на экране, плановое измерение остаётся открытым
	private suspend fun isMeasurementDone(profileId: String, repo: HealthRepository, typeId: String, moment: LocalDateTime): Boolean {
		val day = moment.toLocalDate()
		val schedules = repo.observeMeasurementSchedules(typeId).first()
		val records = app.registry.repository(profileId).observeRecords(typeId, day.atStartOfDay(zone).toInstant().toEpochMilli(), day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()).first().size
		val skipped = repo.observeSkippedMeasurements().first()
		return MeasurementPlan.slots(day, schedules, mapOf(typeId to records), skipped).firstOrNull { it.moment == moment }?.closed == true
	}

	/**
	 * «Отложить» измерение: уведомление снимается и возвращается через [minutes] минут (`null` — срок по умолчанию из
	 * настроек). Запись не создаётся.
	 */
	suspend fun snoozeRecord(alarm: ReminderAlarm, minutes: Int? = null) {
		val at = SnoozePolicy.fireAt(System.currentTimeMillis(), minutes ?: snoozeMinutes())
		snoozeRecordUntil(alarm, at)
	}

	/** «Отложить» измерение до [atMillis]: до этого момента уведомления нет, потом оно показывается заново. */
	suspend fun snoozeRecordUntil(alarm: ReminderAlarm, atMillis: Long) = mutex.withLock {
		dropRecordNotice(alarm)
		if (atMillis <= System.currentTimeMillis() || !profileExists(alarm.profileId)) return@withLock
		SystemAlarms.set(app, ReminderIntents.recordRepeatIntent(app, alarm), recordRepeatRequestCode(alarm), atMillis)
		synchronized(prefs) {
			saveRepeats(loadRepeats() + (RECORD_REPEAT_PREFIX + alarm.key to atMillis) + (RECORD_SNOOZE_PREFIX + alarm.key to atMillis))
		}
	}

	/** «Пропустить» измерение из уведомления: оно закрывается без записи, уведомление снимается. */
	suspend fun skipRecord(alarm: ReminderAlarm) = mutex.withLock {
		dropRecordNotice(alarm)
		if (!profileExists(alarm.profileId)) return@withLock
		val repo = app.registry.repository(alarm.profileId)
		val moment = Instant.ofEpochMilli(alarm.atMillis).atZone(zone).toLocalDateTime()
		val key = MeasurementPlan.slotKey(alarm.scheduleId, moment)
		repo.saveSkippedMeasurements(MeasurementPlan.prune(repo.observeSkippedMeasurements().first() + key, moment.toLocalDate()))
	}

	/**
	 * Уведомления измерений сверяются с дневником (сегодня и вчера: запись после полуночи относится к вчерашнему измерению):
	 * внесённое или просроченное снимается, а наступившее и не внесённое показывается снова — смахнутое возвращается.
	 * Вызывать под [mutex].
	 */
	private suspend fun syncRecordNotices(nowLocal: LocalDateTime) {
		val today = nowLocal.toLocalDate()
		for (profile in app.registry.profiles.first()) {
			val repo = app.registry.repository(profile.id)
			val types = repo.observeRecordTypes(activeOnly = true).first().associateBy { it.id }
			for (schedule in repo.observeMeasurementSchedules().first()) {
				val type = types[schedule.typeId]
				for (slot in ScheduleCalculator.plannedMoments(schedule.asSchedule(), today.minusDays(1), today)) {
					val alarm = ReminderAlarm(profile.id, schedule.id, slot.atZone(zone).toInstant().toEpochMilli())
					val open = type != null && schedule.remindersEnabled && !slot.isAfter(nowLocal) &&
						!isMeasurementDone(profile.id, repo, schedule.typeId, slot) && !recordDeadlinePassed(repo, slot)
					val snoozedUntil = loadRepeats()[RECORD_SNOOZE_PREFIX + alarm.key]?.takeIf { it > System.currentTimeMillis() }
					when {
						!open || type == null -> dropRecordNotice(alarm)
						snoozedUntil != null -> {
							// Отложенное измерение молчит до своего срока, но будильник отсрочки остаётся и ставится заново:
							// раньше сверка снимала его вместе с уведомлением, и отложенное больше не напоминало
							notifications.cancelRecord(alarm)
							SystemAlarms.set(app, ReminderIntents.recordRepeatIntent(app, alarm), recordRepeatRequestCode(alarm), snoozedUntil)
						}
						else -> {
							notifications.showRecord(alarm, type, snoozeMinutes(), look = lookFor(profile.id))
							armRecordRepeat(alarm, force = false, repo = repo)
							armHealthConnectPoll(alarm, type, force = false)
						}
					}
				}
			}
		}
	}

	/**
	 * Приёмы, ожидающие отметки, показываются постоянным уведомлением. Просроченные (порог прошёл) помечаются
	 * пропущенными в репозитории, и их уведомления снимаются. Отметка после полуночи относится к вчерашнему приёму:
	 * поэтому окно — вчера и сегодня. Вызывать под [mutex].
	 */
	private suspend fun syncPendingDoses(nowLocal: LocalDateTime) {
		val today = nowLocal.toLocalDate()
		val from = today.minusDays(1)
		val snoozeMinutes = snoozeMinutes()
		val nowMillis = System.currentTimeMillis()
		val slotKeys = HashSet<String>()
		for (profile in app.registry.profiles.first()) {
			val repo = app.registry.repository(profile.id)
			val threshold = repo.observeNightThreshold().first()
			repo.markOverdueDoses()
			val medications = repo.observeMedications().first().associateBy { it.id }
			for (schedule in repo.observeSchedules().first()) {
				val medication = medications[schedule.medicationId] ?: continue
				if (!schedule.remindersEnabled) continue
				MissedDoses.overdueSlots(schedule, from, today, nowLocal, threshold, emptySet(), zone).forEach {
					notifications.cancelDose(ReminderAlarm(profile.id, schedule.id, it))
				}
					ScheduleCalculator.plannedMoments(schedule, from, today.plusDays(1)).forEach { slot ->
					slotKeys += ReminderAlarm(profile.id, schedule.id, slot.atZone(zone).toInstant().toEpochMilli()).key
				}
				ScheduleCalculator.plannedMoments(schedule, from, today).forEach { moment ->
					if (!MissedDoses.isPending(moment, nowLocal, threshold)) return@forEach
					val alarm = ReminderAlarm(profile.id, schedule.id, moment.atZone(zone).toInstant().toEpochMilli())
					val event = repo.doseFor(schedule.id, alarm.atMillis)
					val snoozedUntil = event?.takeIf { it.status == DoseStatus.SNOOZED }?.snoozedUntil?.takeIf { it > nowMillis }
					if (snoozedUntil != null) {
						// Отложенный приём молчит до своего срока, но его будильник ставится заново: после перезагрузки,
						// остановки приложения или отсрочки на другом устройстве системного будильника может не быть
						notifications.cancelDose(alarm)
						SystemAlarms.set(app, ReminderIntents.snoozeIntent(app, alarm), snoozeRequestCode(alarm), snoozedUntil)
						synchronized(prefs) { saveRepeats(loadRepeats() + (alarm.key to snoozedUntil)) }
						addNotice(alarm)
						return@forEach
					}
					// Отмеченный в приложении приём больше не ждёт: снимаем постоянное уведомление
					if (!waitsForNotice(event, nowMillis)) return@forEach notifications.cancelDose(alarm)
					addNotice(alarm)
						// Повтор: ставим, только если запомненный уже прошёл или его нет, иначе каждый запуск приложения отодвигал бы его
					armRepeat(alarm, force = false, repo = repo)
				}
			}
			renderNotices(profile.id, alert = false)
		}
		dropStaleNotices(slotKeys)
	}

	/**
	 * Уведомления слотов, которых в текущем часовом поясе нет (пояс сменился, график изменился), снимаются: их заменяют
	 * уведомления актуальных слотов. Вызывать под [mutex].
	 */
	private fun dropStaleNotices(slotKeys: Set<String>) {
		loadAlarms(KEY_NOTICES).filter { it.key !in slotKeys && it.atMillis < System.currentTimeMillis() }.forEach { dropNotice(it) }
	}

	/** Проверка порога каждого профиля — на ближайший порог после текущего момента (ежедневно). Вызывать под [mutex]. */
	private suspend fun scheduleMissedChecks() {
		val now = ZonedDateTime.now(zone)
		for (profile in app.registry.profiles.first()) {
			val threshold = app.registry.repository(profile.id).observeNightThreshold().first()
			var at = now.toLocalDate().atTime(threshold).atZone(zone)
			if (!at.isAfter(now)) at = at.plusDays(1)
			SystemAlarms.set(app, ReminderIntents.missedIntent(app, profile.id), missedRequestCode(profile.id), at.toInstant().toEpochMilli())
		}
	}

	/**
	 * Снимает уведомления и повторы приёмов, чьё напоминание удалено или выключено (график, препарат, профиль).
	 * Повтор-будильник не входит в состояние планировщика, поэтому без этой уборки он пережил бы удаление.
	 * Вызывать под [mutex]; если график не прочитать, уборка пропускается.
	 */
	private suspend fun purgeOrphanedNotices() {
		val notices = loadAlarms(KEY_NOTICES)
		if (notices.isEmpty()) return
		val stale = System.currentTimeMillis() - NOTICE_TTL_MILLIS
		(ReminderPlanner.orphanedNotices(notices, activeSchedules()) + notices.filter { it.atMillis < stale }).distinct().forEach { dropNotice(it) }
	}

	/** Запоминает показанное уведомление (и его повтор), чтобы суметь снять его после удаления графика. */
	private fun addNotice(alarm: ReminderAlarm) = synchronized(prefs) {
		saveAlarms(KEY_NOTICES, (loadAlarms(KEY_NOTICES) + alarm).toSet())
	}

	/** Снимает уведомление приёма и его повторный будильник, забывает о них. */
	private fun dropNotice(alarm: ReminderAlarm) {
		forgetRepeat(alarm)
		notifications.cancelDose(alarm)
		SystemAlarms.cancel(app, ReminderIntents.snoozeIntent(app, alarm), snoozeRequestCode(alarm))
		synchronized(prefs) { saveAlarms(KEY_NOTICES, (loadAlarms(KEY_NOTICES) - alarm).toSet()) }
	}

	private fun nowLocal(): LocalDateTime = LocalDateTime.now(zone)

	/** Длительность отсрочки по умолчанию — для подписи кнопки «Отложить N мин». */
	private suspend fun snoozeMinutes(): Int = SnoozePolicy.normalize(app.settings.settings.first().snoozeMinutes)

	/** Сводит будильники приёмов с графиками. Вызывать под [mutex]. */
	private suspend fun applyDoseChanges(fired: ReminderAlarm?) {
		val previous = loadAlarms(KEY_DOSE_ALARMS)
		val changes = ReminderPlanner.changes(previous, activeSchedules(), System.currentTimeMillis(), zone, fired)
		commit(KEY_DOSE_ALARMS, previous, fired, changes, set = ::setDoseAlarm, cancel = ::cancelDoseAlarm)
	}

	/** Сводит будильники записей с видами. Вызывать под [mutex]. */
	private suspend fun applyRecordChanges(fired: ReminderAlarm?) {
		val previous = loadAlarms(KEY_RECORD_ALARMS)
		val changes = ReminderPlanner.changes(previous, activeMeasurementSchedules(), System.currentTimeMillis(), zone, fired)
		commit(KEY_RECORD_ALARMS, previous, fired, changes, set = ::setRecordAlarm, cancel = ::cancelRecordAlarm)
	}

	private fun commit(
		prefsKey: String,
		previous: List<ReminderAlarm>,
		fired: ReminderAlarm?,
		changes: ReminderChanges,
		set: (ReminderAlarm) -> Unit,
		cancel: (ReminderAlarm) -> Unit,
	) {
		changes.toCancel.forEach(cancel)
		changes.toSet.forEach(set)
		val kept = previous.filterNot { it == fired || it in changes.toCancel }
		saveAlarms(prefsKey, kept.toSet() + changes.toSet)
	}

	/** Графики всех профилей, у которых препарат не удалён. Ошибка чтения одного профиля прерывает перепланирование: тогда его будильники не трогаются. */
	private suspend fun activeSchedules(): List<ProfiledSchedule> = app.registry.profiles.first().flatMap { profile ->
		val repo = app.registry.repository(profile.id)
		val medicationIds = repo.observeMedications().first().map { it.id }.toSet()
		repo.observeSchedules().first().filter { it.medicationId in medicationIds }.map { ProfiledSchedule(profile.id, it) }
	}

	/** Графики измерений активных видов: по ним ставятся напоминания о записи. */
	private suspend fun activeMeasurementSchedules(): List<ProfiledSchedule> = app.registry.profiles.first().flatMap { profile ->
		val repo = app.registry.repository(profile.id)
		val typeIds = repo.observeRecordTypes(activeOnly = true).first().map { it.id }.toSet()
		repo.observeMeasurementSchedules().first().filter { it.typeId in typeIds }.map { ProfiledSchedule(profile.id, it.asSchedule()) }
	}

	private fun setDoseAlarm(alarm: ReminderAlarm) =
		SystemAlarms.set(app, ReminderIntents.alarmIntent(app, alarm), requestCode(alarm), alarm.atMillis)

	private fun cancelDoseAlarm(alarm: ReminderAlarm) =
		SystemAlarms.cancel(app, ReminderIntents.alarmIntent(app, alarm), requestCode(alarm))

	private fun setRecordAlarm(alarm: ReminderAlarm) =
		SystemAlarms.set(app, ReminderIntents.recordAlarmIntent(app, alarm), recordRequestCode(alarm), alarm.atMillis)

	private fun cancelRecordAlarm(alarm: ReminderAlarm) =
		SystemAlarms.cancel(app, ReminderIntents.recordAlarmIntent(app, alarm), recordRequestCode(alarm))

	private suspend fun lowStockCheck(profileId: String, medicationId: String) {
		if (!profileExists(profileId)) return
		val repo = app.registry.repository(profileId)
		val medication = repo.observeMedications().first().firstOrNull { it.id == medicationId }
		val schedules = repo.observeSchedules().first().filter { it.medicationId == medicationId }
		val now = nowLocal()
		val flag = lowStockFlag(profileId, medicationId)
		when {
			medication == null || !StockCalculator.needsLowStockNotice(medication, schedules, now) -> prefs.edit().remove(flag).apply()
			prefs.getBoolean(flag, false) -> Unit
			else -> {
				val daysLeft = StockCalculator.daysRunningOut(medication, schedules, now).takeUnless { StockCalculator.belowThreshold(medication) }
				notifications.showLowStock(profileId, medication, lookFor(profileId), daysLeft)
				prefs.edit().putBoolean(flag, true).apply()
			}
		}
	}

	private fun scheduleHeartbeat() {
		SystemAlarms.set(app, ReminderIntents.heartbeatIntent(app), HEARTBEAT_REQUEST_CODE, System.currentTimeMillis() + HEARTBEAT_MILLIS)
	}

	/**
	 * Вид профиля в уведомлении: имя (когда профилей несколько) и цвет из его цветов интерфейса — свой выбранный или системный
	 * (Monet). `null` — профиля нет.
	 */
	private suspend fun lookFor(profileId: String): ProfileLook? {
		val profiles = app.registry.profiles.first()
		val profile = profiles.firstOrNull { it.id == profileId } ?: return null
		val colorOn = app.settings.settings.first().profileColorInNotifications
		val color = if (!colorOn) Notification.COLOR_DEFAULT else when (profile.colorMode) {
			ProfileColorMode.CUSTOM -> profile.colorSeed ?: Notification.COLOR_DEFAULT
			ProfileColorMode.MONET ->
				if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) app.getColor(android.R.color.system_accent1_500) else Notification.COLOR_DEFAULT
			ProfileColorMode.APP -> Notification.COLOR_DEFAULT
		}
		val icon = profile.colorSeed?.takeIf { colorOn && profile.colorMode == ProfileColorMode.CUSTOM }?.let(::seedIconColors)
		return ProfileLook(profile.name.takeIf { profiles.size > 1 }, color, icon)
	}

	/** Профиль ещё существует. Репозиторий удалённого профиля не открываем: это создало бы его файл базы заново. */
	private suspend fun profileExists(profileId: String): Boolean = app.registry.profile(profileId).first() != null

	private fun loadAlarms(prefsKey: String): List<ReminderAlarm> =
		prefs.getStringSet(prefsKey, null).orEmpty().map { ReminderAlarm.fromKey(it) }

	private fun saveAlarms(prefsKey: String, alarms: Set<ReminderAlarm>) {
		prefs.edit().putStringSet(prefsKey, alarms.map { it.key }.toSet()).apply()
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
		private const val KEY_DOSE_ALARMS = "alarms"
		private const val KEY_RECORD_ALARMS = "record_alarms"
		private const val KEY_NOTICES = "dose_notices"
		private const val KEY_REPEATS = "dose_repeats"

		/** Были ли разрешены точные будильники при последней постановке. */
		private const val KEY_EXACT = "exact_alarms"

		/** Приставка ключа повтора измерения в [KEY_REPEATS]: не пересекается с повторами приёмов. */
		private const val RECORD_REPEAT_PREFIX = "rec#"

		/** Приставка ключа отсрочки измерения в [KEY_REPEATS]: пока срок не вышел, уведомления о нём нет. */
		private const val RECORD_SNOOZE_PREFIX = "recz#"

		/** Период страховочной сверки уведомлений с дневником. */
		private const val HEARTBEAT_MILLIS = 3 * 60 * 60_000L

		/** requestCode страховочной сверки. */
		private const val HEARTBEAT_REQUEST_CODE = 0x4842

		/** Через сколько после планового момента уведомление забывается: ночной порог давно прошёл. */
		private const val NOTICE_TTL_MILLIS = 2 * 24 * 60 * 60_000L
		private const val TAG = "Reminders"

		/** requestCode PendingIntent: уникален для пары график + момент, поэтому совпадает у одного будильника при снятии и постановке. */
		private fun requestCode(alarm: ReminderAlarm): Int = alarm.key.hashCode()

		/** requestCode отложенного будильника: отдельный от основного, чтобы они не подменяли друг друга. */
		private fun snoozeRequestCode(alarm: ReminderAlarm): Int = "${alarm.key}|snooze".hashCode()

		/** requestCode ежедневной проверки порога профиля. */
		private fun missedRequestCode(profileId: String): Int = "missed|$profileId".hashCode()

		/** requestCode повтора уведомления измерения. */
		private fun recordRepeatRequestCode(alarm: ReminderAlarm): Int = "recrep|${alarm.key}".hashCode()

		/** requestCode проверки Health Connect для уведомления измерения. */
		private fun recordPollRequestCode(alarm: ReminderAlarm): Int = "recpoll|${alarm.key}".hashCode()

		/** Как часто, пока висит уведомление измерения, проверять Health Connect: не пришло ли измерение с весов или часов. */
		private const val HEALTH_CONNECT_POLL_MILLIS = 15 * 60_000L

		/** requestCode напоминания о записи: отдельное пространство от приёмов. */
		private fun recordRequestCode(alarm: ReminderAlarm): Int = "rec|${alarm.key}".hashCode()

		/** Ключ флага «низкий остаток уже показан»: сбрасывается, когда остаток снова выше порога. */
		internal fun lowStockFlag(profileId: String, medicationId: String): String = "low|$profileId|$medicationId"
	}
}

private suspend fun HealthRepository.findSchedule(id: String): Schedule? =
	observeSchedules().first().firstOrNull { it.id == id }

private suspend fun HealthRepository.findMedication(id: String): Medication? =
	observeMedications().first().firstOrNull { it.id == id }

/** Статусы, после которых приём больше не ждёт уведомления. */
private val closedDoseStatuses = setOf(DoseStatus.TAKEN, DoseStatus.SKIPPED, DoseStatus.MISSED)

/**
 * Нужно ли показывать уведомление о приёме с отметкой [event]: без отметки — да; отложенный приём ждёт до своего
 * snoozedUntil; отмеченный, пропущенный и просроченный — нет.
 */
private fun waitsForNotice(event: DoseEvent?, nowMillis: Long): Boolean = when (event?.status) {
	null, DoseStatus.PLANNED -> true
	DoseStatus.SNOOZED -> (event.snoozedUntil ?: 0L) <= nowMillis
	else -> false
}

/** Приём, который сейчас ждёт отметки: для уведомления. */
private class PendingNotice(val alarm: ReminderAlarm, val medication: Medication, val schedule: Schedule)
