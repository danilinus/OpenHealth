package com.example.openhealth.domain

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Будильник напоминания: что напоминать (график приёма или вид записи — [scheduleId]) и момент срабатывания (epoch millis).
 * На одно напоминание в системе стоит один будильник — следующий момент. [key] однозначно задаёт будильник;
 * по нему вычисляются requestCode PendingIntent и id уведомления.
 */
data class ReminderAlarm(val profileId: String, val scheduleId: String, val atMillis: Long) {
	val key: String get() = "$profileId|$scheduleId|$atMillis"

	/** Ключ напоминания без момента: одно напоминание — одна запись в состоянии планировщика. */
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

/** Напоминание для перепланирования: профиль, идентификатор ([ReminderAlarm.scheduleId]) и следующий момент (`null` — нет). */
data class ReminderTarget(val profileId: String, val id: String, val nextMillis: Long?)

/**
 * Перепланирование напоминаний без Android: по целям и уже стоящим будильникам решает, что снять и что поставить.
 * Сами вызовы AlarmManager делает слой reminders. Одинаково работает для приёмов (графики) и записей (виды).
 */
object ReminderPlanner {
	/**
	 * Будильник, который стоит дольше этого срока после своего момента, считается потерянным (например, после
	 * принудительной остановки приложения): его напоминание перепланируется заново. Более свежие будильники — в полёте,
	 * их обработает приёмник срабатывания, поэтому перепланирование их не трогает.
	 */
	const val STALE_MILLIS = 2 * 60_000L

	/**
	 * Что делать при перепланировании.
	 * - [previous] — будильники, которые приложение считает поставленными.
	 * - [targets] — напоминания, которые должны стоять (уже без удалённых и выключенных).
	 * - [fired] — будильник, который только что сработал: его запись считается выполненной и заменяется следующим моментом.
	 * Для каждого напоминания ставится [ReminderTarget.nextMillis]. Будильники, которые ещё не сработали, переставляются
	 * на тот же момент (это нужно, если система их сняла).
	 */
	fun reconcile(
		previous: Collection<ReminderAlarm>,
		targets: List<ReminderTarget>,
		nowMillis: Long,
		fired: ReminderAlarm? = null,
	): ReminderChanges {
		val stored = previous.filterNot { it == fired }.associateBy { it.scheduleKey }
		val wanted = targets.map { "${it.profileId}|${it.id}" }.toSet()
		val toCancel = ArrayList<ReminderAlarm>()
		val toSet = ArrayList<ReminderAlarm>()

		// Напоминания, которые больше не нужны (удалены, выключены, препарат или вид удалён)
		stored.values.filter { it.scheduleKey !in wanted }.forEach { toCancel += it }

		for (target in targets) {
			val key = "${target.profileId}|${target.id}"
			val old = stored[key]
			if (old != null && old.atMillis <= nowMillis && nowMillis - old.atMillis < STALE_MILLIS) continue // в полёте
			val next = target.nextMillis?.let { ReminderAlarm(target.profileId, target.id, it) }
			if (old != null && old != next) toCancel += old
			next?.let { toSet += it }
		}
		return ReminderChanges(toCancel, toSet)
	}

	/**
	 * Показанные уведомления и отложенные будильники ([notices]), чьё напоминание больше не нужно: график или препарат
	 * удалён, напоминания графика выключены, профиль удалён. Их уведомление и повтор надо снять.
	 */
	fun orphanedNotices(notices: Collection<ReminderAlarm>, activeSchedules: List<ProfiledSchedule>): List<ReminderAlarm> {
		val wanted = activeSchedules.filter { it.schedule.remindersEnabled }.map { "${it.profileId}|${it.schedule.id}" }.toSet()
		return notices.filter { it.scheduleKey !in wanted }
	}

	/** Перепланирование приёмов: следующий момент каждого графика из [NextReminder], строго позже [nowMillis]. */
	fun changes(
		previous: Collection<ReminderAlarm>,
		schedules: List<ProfiledSchedule>,
		nowMillis: Long,
		zone: ZoneId,
		fired: ReminderAlarm? = null,
	): ReminderChanges {
		val now: LocalDateTime = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDateTime()
		val targets = schedules.map { item ->
			val next = NextReminder.after(item.schedule, now)?.atZone(zone)?.toInstant()?.toEpochMilli()
			ReminderTarget(item.profileId, item.schedule.id, next)
		}
		return reconcile(previous, targets, nowMillis, fired)
	}
}
