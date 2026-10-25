package com.example.openhealth.domain

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** Момент напоминания о записи вида: переводит [RecordReminders] из эпох в локальное время и обратно. */
object RecordReminderPlanner {
	/**
	 * Следующее напоминание о виде [type] строго позже [nowMillis], epoch millis; `null`, если напоминание не нужно.
	 * Отсчёт — последняя запись вида [lastRecordedAt], а без неё — активация вида ([RecordType.activatedAt]).
	 */
	fun nextAt(type: RecordType, lastRecordedAt: Long?, nowMillis: Long, zone: ZoneId): Long? {
		val anchorMillis = RecordReminders.anchor(lastRecordedAt, type.activatedAt) ?: return null
		val anchor = local(anchorMillis, zone)
		val next = RecordReminders.next(type, anchor, local(nowMillis, zone)) ?: return null
		return next.atZone(zone).toInstant().toEpochMilli()
	}

	private fun local(millis: Long, zone: ZoneId): LocalDateTime = Instant.ofEpochMilli(millis).atZone(zone).toLocalDateTime()
}
