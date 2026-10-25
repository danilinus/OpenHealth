package com.example.openhealth.domain

import java.time.LocalDate
import java.time.LocalDateTime

/** Следующий момент уведомления по графику — для планировщика напоминаний (AlarmManager). */
object NextReminder {
	/**
	 * Первый плановый момент строго позже [moment], или `null`, если напоминания выключены, график пуст/удалён
	 * или приёмы закончились до [moment]. Поиск идёт по дням, но ограничен промежутком, после которого приём
	 * точно есть (иначе график без приёмов давал бы бесконечный цикл).
	 */
	fun after(schedule: Schedule, moment: LocalDateTime): LocalDateTime? {
		if (!schedule.remindersEnabled || schedule.deleted || schedule.times.isEmpty()) return null
		val times = schedule.times.distinct().sorted()
		val startDay = moment.toLocalDate()
		val firstDay = if (startDay.isBefore(schedule.startDate)) schedule.startDate else startDay
		val lastDay = firstDay.plusDays(maxGapDays(schedule))
		var date: LocalDate = firstDay
		while (!date.isAfter(lastDay)) {
			schedule.endDate?.let { if (date.isAfter(it)) return null }
			if (ScheduleCalculator.occursOn(schedule, date)) {
				times.firstOrNull { date.atTime(it).isAfter(moment) }?.let { return date.atTime(it) }
			}
			date = date.plusDays(1)
		}
		return null
	}

	/** Больше любого промежутка между приёмами графика: по нему ограничен поиск. */
	private fun maxGapDays(schedule: Schedule): Long =
		maxOf(7, schedule.periodN ?: 0, (schedule.takeDays ?: 0) + (schedule.pauseDays ?: 0)).toLong() + 1
}
