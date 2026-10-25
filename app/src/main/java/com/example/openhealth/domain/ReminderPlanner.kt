package com.example.openhealth.domain

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Будильник напоминания: график и момент срабатывания (epoch millis). На один график в системе стоит один будильник —
 * следующий приём. [key] однозначно задаёт будильник; по нему же вычисляются requestCode PendingIntent и id уведомления.
 */
data class ReminderAlarm(val profileId: String, val scheduleId: String, val atMillis: Long) {
	val key: String get() = "$profileId|$scheduleId|$atMillis"

	/** Ключ графика без момента: один график — одна запись в состоянии планировщика. */
	val scheduleKey: String get() = "$profileId|$scheduleId"

	companion object {
		/** Обратно из [key]. UUID не содержат `|`, поэтому разбор однозначен. */
		fun fromKey(key: String): ReminderAlarm {
			val (profileId, scheduleId, millis) = key.split('|')
			return ReminderAlarm(profileId, scheduleId, millis.toLong())
		}
	}
}

/** График вместе с профилем, которому он принадлежит. */
data class ProfiledSchedule(val profileId: String, val schedule: Schedule)

/** Что сделать с системными будильниками: снять [toCancel] и поставить [toSet]. */
data class ReminderChanges(val toCancel: List<ReminderAlarm>, val toSet: List<ReminderAlarm>)

/**
 * Перепланирование напоминаний без Android: по графикам и уже стоящим будильникам решает, что снять и что поставить.
 * Сами вызовы AlarmManager делает слой reminders.
 */
object ReminderPlanner {
	/**
	 * Будильник, который стоит дольше этого срока после своего момента, считается потерянным (например, после
	 * принудительной остановки приложения): его график перепланируется заново. Более свежие будильники — в полёте,
	 * их обработает приёмник срабатывания, поэтому перепланирование их не трогает.
	 */
	const val STALE_MILLIS = 2 * 60_000L

	/**
	 * Что делать при перепланировании.
	 * - [previous] — будильники, которые приложение считает поставленными.
	 * - [schedules] — графики, по которым нужны напоминания (уже без удалённых препаратов и профилей).
	 * - [fired] — будильник, который только что сработал: его запись считается выполненной и заменяется следующим моментом.
	 * Для каждого графика ставится следующий момент из [NextReminder] строго позже [nowMillis]. Будильники, которые
	 * ещё не сработали, переставляются на тот же момент (это нужно, если система их сняла).
	 */
	fun changes(
		previous: Collection<ReminderAlarm>,
		schedules: List<ProfiledSchedule>,
		nowMillis: Long,
		zone: ZoneId,
		fired: ReminderAlarm? = null,
	): ReminderChanges {
		val now: LocalDateTime = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDateTime()
		val stored = previous.filterNot { it == fired }.associateBy { it.scheduleKey }
		val wanted = schedules.map { "${it.profileId}|${it.schedule.id}" }.toSet()
		val toCancel = ArrayList<ReminderAlarm>()
		val toSet = ArrayList<ReminderAlarm>()

		// Графики, которые больше не должны напоминать (удалены, выключены, препарат удалён)
		stored.values.filter { it.scheduleKey !in wanted }.forEach { toCancel += it }

		for (item in schedules) {
			val old = stored["${item.profileId}|${item.schedule.id}"]
			if (old != null && old.atMillis <= nowMillis && nowMillis - old.atMillis < STALE_MILLIS) continue // в полёте
			val next = NextReminder.after(item.schedule, now)
				?.atZone(zone)?.toInstant()?.toEpochMilli()
				?.let { ReminderAlarm(item.profileId, item.schedule.id, it) }
			if (old != null && old != next) toCancel += old
			next?.let { toSet += it }
		}
		return ReminderChanges(toCancel, toSet)
	}
}
