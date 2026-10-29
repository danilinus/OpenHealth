package com.example.openhealth.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/**
 * Плановые приёмы графика по календарным датам. Часовой пояс здесь не участвует: момент для напоминания
 * переводится в epoch millis уже в слое напоминаний. Границы [from] и [to] включительные.
 */
object ScheduleCalculator {
	/** Битовая маска дней недели: бит 0 — понедельник, бит 6 — воскресенье. */
	fun weekdayMask(days: Collection<DayOfWeek>): Int = days.fold(0) { mask, day -> mask or (1 shl day.ordinal) }

	/** Есть ли в этот день плановые приёмы по графику (без учёта времени суток). */
	fun occursOn(schedule: Schedule, date: LocalDate): Boolean {
		if (schedule.deleted || date.isBefore(schedule.startDate)) return false
		if (schedule.endDate?.let { date.isAfter(it) } == true) return false
		val offset = ChronoUnit.DAYS.between(schedule.startDate, date)
		return when (schedule.periodType) {
			PeriodType.DAILY -> true
			PeriodType.EVERY_N_DAYS -> offset % schedule.periodN!! == 0L
			PeriodType.WEEKDAYS -> ((schedule.weekdayMask!! shr date.dayOfWeek.ordinal) and 1) == 1
			PeriodType.CYCLE -> offset % (schedule.takeDays!! + schedule.pauseDays!!) < schedule.takeDays
			PeriodType.ROTATION -> schedule.rotation[(offset % schedule.rotation.size).toInt()].isNotEmpty()
		}
	}

	/** Времена приёма в [date] по возрастанию; пусто, если в этот день приёмов нет. */
	fun timesOn(schedule: Schedule, date: LocalDate): List<LocalTime> {
		if (!occursOn(schedule, date)) return emptyList()
		val times = if (schedule.periodType == PeriodType.ROTATION) {
			schedule.rotation[(ChronoUnit.DAYS.between(schedule.startDate, date) % schedule.rotation.size).toInt()]
		} else {
			schedule.times
		}
		return times.distinct().sorted()
	}

	/** Все плановые моменты графика в диапазоне [from]..[to], по возрастанию. */
	fun plannedMoments(schedule: Schedule, from: LocalDate, to: LocalDate): List<LocalDateTime> {
		if (schedule.deleted || schedule.times.isEmpty()) return emptyList()
		val first = if (from.isAfter(schedule.startDate)) from else schedule.startDate
		val endDate = schedule.endDate
		val last = if (endDate != null && endDate.isBefore(to)) endDate else to
		val result = ArrayList<LocalDateTime>()
		var date = first
		while (!date.isAfter(last)) {
			timesOn(schedule, date).forEach { result += date.atTime(it) }
			date = date.plusDays(1)
		}
		return result
	}
}
