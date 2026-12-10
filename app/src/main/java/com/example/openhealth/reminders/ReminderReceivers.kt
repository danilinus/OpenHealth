package com.example.openhealth.reminders

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.openhealth.app
import com.example.openhealth.domain.DoseStatus
import com.example.openhealth.domain.ReminderAlarm

/** Действия и данные намерений напоминаний. Экстры — профиль, график и плановый момент. */
internal object ReminderIntents {
	const val ACTION_DOSE_DUE = "com.example.openhealth.reminders.DOSE_DUE"
	const val ACTION_TAKEN = "com.example.openhealth.reminders.TAKEN"
	const val ACTION_SKIPPED = "com.example.openhealth.reminders.SKIPPED"
	const val ACTION_SNOOZE = "com.example.openhealth.reminders.SNOOZE"
	const val ACTION_SNOOZE_DUE = "com.example.openhealth.reminders.SNOOZE_DUE"
	const val ACTION_RECORD_DUE = "com.example.openhealth.reminders.RECORD_DUE"
	const val ACTION_MISSED_CHECK = "com.example.openhealth.reminders.MISSED_CHECK"
	const val ACTION_HEARTBEAT = "com.example.openhealth.reminders.HEARTBEAT"
	const val ACTION_DISMISSED = "com.example.openhealth.reminders.DISMISSED"
	const val ACTION_GROUP_TAKEN = "com.example.openhealth.reminders.GROUP_TAKEN"
	const val ACTION_GROUP_SKIPPED = "com.example.openhealth.reminders.GROUP_SKIPPED"
	const val ACTION_GROUP_SNOOZE = "com.example.openhealth.reminders.GROUP_SNOOZE"
	const val ACTION_GROUP_DISMISSED = "com.example.openhealth.reminders.GROUP_DISMISSED"
	const val ACTION_RECORD_REPEAT = "com.example.openhealth.reminders.RECORD_REPEAT"
	const val ACTION_RECORD_DISMISSED = "com.example.openhealth.reminders.RECORD_DISMISSED"
	const val ACTION_RECORD_SNOOZE = "com.example.openhealth.reminders.RECORD_SNOOZE"
	const val ACTION_RECORD_SKIP = "com.example.openhealth.reminders.RECORD_SKIP"
	const val ACTION_RECORD_POLL = "com.example.openhealth.reminders.RECORD_POLL"

	private const val EXTRA_PROFILE = "profileId"
	private const val EXTRA_SCHEDULE = "scheduleId"
	private const val EXTRA_AT = "atMillis"

	/** Намерение будильника. Совпадает с тем, что снимается: AlarmManager сравнивает его по действию и компоненту. */
	fun alarmIntent(context: Context, alarm: ReminderAlarm): Intent =
		Intent(context, DoseAlarmReceiver::class.java).setAction(ACTION_DOSE_DUE).putAlarm(alarm)

	/** Намерение ежедневной проверки порога. Профиль нужен только для различия будильников (по одному на профиль). */
	fun missedIntent(context: Context, profileId: String): Intent =
		Intent(context, MissedCheckReceiver::class.java).setAction(ACTION_MISSED_CHECK).putExtra(EXTRA_PROFILE, profileId)

	/** Повтор уведомления измерения. */
	fun recordRepeatIntent(context: Context, alarm: ReminderAlarm): Intent =
		Intent(context, RecordAlarmReceiver::class.java).setAction(ACTION_RECORD_REPEAT).putAlarm(alarm)

	/** Проверка Health Connect, пока висит уведомление измерения. */
	fun recordPollIntent(context: Context, alarm: ReminderAlarm): Intent =
		Intent(context, RecordAlarmReceiver::class.java).setAction(ACTION_RECORD_POLL).putAlarm(alarm)

	/** Страховочная сверка уведомлений с дневником. */
	fun heartbeatIntent(context: Context): Intent =
		Intent(context, MissedCheckReceiver::class.java).setAction(ACTION_HEARTBEAT)

	/** Намерение напоминания о записи. */
	fun recordAlarmIntent(context: Context, alarm: ReminderAlarm): Intent =
		Intent(context, RecordAlarmReceiver::class.java).setAction(ACTION_RECORD_DUE).putAlarm(alarm)

	/** Намерение отложенного срабатывания; в отличие от основного будильника, не совпадает с ним по действию. */
	fun snoozeIntent(context: Context, alarm: ReminderAlarm): Intent =
		Intent(context, DoseAlarmReceiver::class.java).setAction(ACTION_SNOOZE_DUE).putAlarm(alarm)

	/** Действие объединённого уведомления: относится ко всем ожидающим приёмам профиля. */
	fun groupActionIntent(context: Context, action: String, profileId: String): Intent =
		Intent(context, DoseActionReceiver::class.java).setAction(action).putExtra(EXTRA_PROFILE, profileId)

	fun profileFrom(intent: Intent): String? = intent.getStringExtra(EXTRA_PROFILE)

	fun actionIntent(context: Context, action: String, alarm: ReminderAlarm): Intent =
		Intent(context, DoseActionReceiver::class.java).setAction(action).putAlarm(alarm)

	fun alarmFrom(intent: Intent): ReminderAlarm? {
		val profileId = intent.getStringExtra(EXTRA_PROFILE) ?: return null
		val scheduleId = intent.getStringExtra(EXTRA_SCHEDULE) ?: return null
		if (!intent.hasExtra(EXTRA_AT)) return null
		return ReminderAlarm(profileId, scheduleId, intent.getLongExtra(EXTRA_AT, 0))
	}

	private fun Intent.putAlarm(alarm: ReminderAlarm): Intent = this
		.putExtra(EXTRA_PROFILE, alarm.profileId)
		.putExtra(EXTRA_SCHEDULE, alarm.scheduleId)
		.putExtra(EXTRA_AT, alarm.atMillis)
}

/** Срабатывание будильника приёма: показывает уведомление и ставит следующий приём графика. */
class DoseAlarmReceiver : BroadcastReceiver() {
	override fun onReceive(context: Context, intent: Intent) {
		val alarm = ReminderIntents.alarmFrom(intent) ?: return
		val reminders = context.app.reminders
		if (intent.action == ReminderIntents.ACTION_SNOOZE_DUE) {
			reminders.runAsync(goAsync()) { reminders.onSnoozeDue(alarm) }
		} else {
			reminders.runAsync(goAsync()) { reminders.onDoseDue(alarm) }
		}
	}
}

/** Ночной порог: помечает пропущенные приёмы и снимает их уведомления. */
class MissedCheckReceiver : BroadcastReceiver() {
	override fun onReceive(context: Context, intent: Intent) {
		val reminders = context.app.reminders
		if (intent.action == ReminderIntents.ACTION_HEARTBEAT) {
			reminders.runAsync(goAsync()) {
				reminders.onHeartbeat()
				// Заодно подтягиваются данные Health Connect: взвешивание на умных весах закроет плановое
				context.app.healthConnect.syncAllInBackground()
				context.app.backup.runAutoIfDue()
			}
		} else {
			reminders.runAsync(goAsync()) { reminders.onMissedCheck() }
		}
	}
}

/** Срабатывание напоминания о записи: показывает уведомление с кнопкой «Подтвердить» и ставит следующее. */
class RecordAlarmReceiver : BroadcastReceiver() {
	override fun onReceive(context: Context, intent: Intent) {
		val alarm = ReminderIntents.alarmFrom(intent) ?: return
		val reminders = context.app.reminders
		when (intent.action) {
			ReminderIntents.ACTION_RECORD_REPEAT -> reminders.runAsync(goAsync()) { reminders.onRecordRepeat(alarm) }
			ReminderIntents.ACTION_RECORD_POLL -> reminders.runAsync(goAsync()) { reminders.onRecordPoll(alarm) }
			else -> reminders.runAsync(goAsync()) { reminders.onRecordDue(alarm) }
		}
	}
}

/** Кнопки «Принял» и «Пропустить» в уведомлении: отметка приёма без открытия приложения. */
class DoseActionReceiver : BroadcastReceiver() {
	override fun onReceive(context: Context, intent: Intent) {
		// Объединённое уведомление: действие для всех ожидающих приёмов профиля
		if (intent.action in setOf(ReminderIntents.ACTION_GROUP_TAKEN, ReminderIntents.ACTION_GROUP_SKIPPED, ReminderIntents.ACTION_GROUP_SNOOZE, ReminderIntents.ACTION_GROUP_DISMISSED)) {
			val profileId = ReminderIntents.profileFrom(intent) ?: return
			val reminders = context.app.reminders
			when (intent.action) {
				ReminderIntents.ACTION_GROUP_TAKEN -> reminders.runAsync(goAsync()) { reminders.markGroup(profileId, DoseStatus.TAKEN) }
				ReminderIntents.ACTION_GROUP_SKIPPED -> reminders.runAsync(goAsync()) { reminders.markGroup(profileId, DoseStatus.SKIPPED) }
				ReminderIntents.ACTION_GROUP_SNOOZE -> reminders.runAsync(goAsync()) { reminders.snoozeGroup(profileId) }
				else -> reminders.runAsync(goAsync()) { reminders.onGroupDismissed(profileId) }
			}
			return
		}
		val alarm = ReminderIntents.alarmFrom(intent) ?: return
		val status = when (intent.action) {
			ReminderIntents.ACTION_TAKEN -> DoseStatus.TAKEN
			ReminderIntents.ACTION_SKIPPED -> DoseStatus.SKIPPED
			ReminderIntents.ACTION_RECORD_SNOOZE -> {
				val reminders = context.app.reminders
				reminders.runAsync(goAsync()) { reminders.snoozeRecord(alarm) }
				return
			}
			ReminderIntents.ACTION_RECORD_SKIP -> {
				val reminders = context.app.reminders
				reminders.runAsync(goAsync()) { reminders.skipRecord(alarm) }
				return
			}
			ReminderIntents.ACTION_RECORD_DISMISSED -> {
				val reminders = context.app.reminders
				reminders.runAsync(goAsync()) { reminders.onRecordDismissed(alarm) }
				return
			}
			ReminderIntents.ACTION_DISMISSED -> {
				val reminders = context.app.reminders
				reminders.runAsync(goAsync()) { reminders.onDismissed(alarm) }
				return
			}
			ReminderIntents.ACTION_SNOOZE -> {
				val reminders = context.app.reminders
				reminders.runAsync(goAsync()) { reminders.snooze(alarm) }
				return
			}
			else -> return
		}
		val reminders = context.app.reminders
		reminders.runAsync(goAsync()) { reminders.markDose(alarm, status) }
	}
}

/** После перезагрузки системные будильники пропадают; смена часового пояса и времени сдвигает их моменты. */
class BootReceiver : BroadcastReceiver() {
	override fun onReceive(context: Context, intent: Intent) {
		val reminders = context.app.reminders
		if (intent.action == AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED) {
			reminders.runAsync(goAsync()) { reminders.rescheduleExact() }
		} else {
			reminders.runAsync(goAsync()) { reminders.reschedule() }
		}
	}
}
