package com.example.openhealth.domain

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/** Напоминания о записи вида: «раз в N дней — взвеситься». Отдельно от напоминаний о приёмах. */
object RecordReminders {
	/**
	 * Ближайшее напоминание строго позже [now]. Отсчёт от [anchor]: момента последней записи вида,
	 * а если записей ещё не было — момента активации (см. [anchor]). Первое напоминание — через интервал после anchor.
	 * `null`, если напоминание выключено или вид неактивен/удалён.
	 */
	fun next(type: RecordType, anchor: LocalDateTime, now: LocalDateTime): LocalDateTime? {
		val reminder = type.reminder
		if (!reminder.enabled || !type.active || type.deleted) return null
		val step = reminder.intervalDays.toLong()
		val first = anchor.toLocalDate().plusDays(step)
		if (first.atTime(reminder.time).isAfter(now)) return first.atTime(reminder.time)
		// пропускаем целые интервалы, которые уже прошли, и дальше шагаем по одному
		val passed = ChronoUnit.DAYS.between(first, now.toLocalDate()) / step
		var date: LocalDate = first.plusDays(passed * step)
		while (!date.atTime(reminder.time).isAfter(now)) date = date.plusDays(step)
		return date.atTime(reminder.time)
	}

	/** Точка отсчёта: последняя запись вида, а если записей нет — момент активации. `null`, если нет ни того, ни другого. */
	fun anchor(lastRecordedAt: Long?, activatedAt: Long?): Long? = lastRecordedAt ?: activatedAt
}
