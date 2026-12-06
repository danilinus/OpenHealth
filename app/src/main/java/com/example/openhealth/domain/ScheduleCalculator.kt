package com.example.openhealth.domain

import java.math.BigDecimal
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
		if (schedule.finishedAt?.let { date.isAfter(it.toLocalDate()) } == true) return false
		if (schedule.startFrom?.let { date.isBefore(it.toLocalDate()) } == true) return false
		val offset = ChronoUnit.DAYS.between(schedule.startDate, date)
		return when (schedule.periodType) {
			PeriodType.DAILY -> true
			PeriodType.EVERY_N_DAYS -> offset % schedule.periodN!! == 0L
			PeriodType.WEEKDAYS -> ((schedule.weekdayMask!! shr date.dayOfWeek.ordinal) and 1) == 1
			PeriodType.CYCLE -> {
				val phases = schedule.takePhases
				if (schedule.takeAmount != null && phases != null && phases.isNotEmpty() && !date.isAfter(phases.last().endInclusive.plusDays(schedule.pauseDays!!.toLong()))) {
					phases.any { date in it }
				} else {
					offset % (schedule.takeDays!! + schedule.pauseDays!!) < schedule.takeDays
				}
			}
			PeriodType.ROTATION -> schedule.rotation[(offset % schedule.rotation.size).toInt()].isNotEmpty()
		}
	}

	/**
	 * Курс по количеству ([Schedule.takeAmount]): раскладывает отрезки приёма с учётом фактически принятого. День приёма
	 * входит в отрезок, пока набранное за него количество не достигнет нормы курса; затем идёт пауза и начинается новый отрезок.
	 * [takenByDay] — принятое по дням (в единицах дозировки). За прошлые дни берётся оно, за сегодня и дальше — не меньше
	 * плана. Остальные графики возвращаются без изменений.
	 */
	fun resolveCourse(schedule: Schedule, takenByDay: Map<LocalDate, BigDecimal>, today: LocalDate): Schedule {
		val amount = schedule.takeAmount ?: return schedule
		if (schedule.periodType != PeriodType.CYCLE) return schedule
		val perDay = schedule.dosage.multiply(BigDecimal(schedule.times.distinct().size))
		if (perDay.signum() <= 0) return schedule
		val horizon = today.plusDays(COURSE_HORIZON_DAYS)
		val phases = ArrayList<ClosedRange<LocalDate>>()
		var start = schedule.startDate
		while (!start.isAfter(horizon)) {
			var day = start
			var sum = BigDecimal.ZERO
			while (true) {
				val taken = takenByDay[day] ?: BigDecimal.ZERO
				sum = sum.add(if (day.isBefore(today)) taken else maxOf(taken, perDay))
				if (sum >= amount || !day.isBefore(horizon)) break
				day = day.plusDays(1)
			}
			phases += start..day
			start = day.plusDays(1 + (schedule.pauseDays ?: 0).toLong())
		}
		return schedule.copy(takePhases = phases)
	}

	private const val COURSE_HORIZON_DAYS = 730L

	/** Времена приёма в [date] по возрастанию; пусто, если в этот день приёмов нет. Только в пределах [Schedule.startFrom]..[Schedule.finishedAt] и вне [Schedule.pauses]. */
	fun timesOn(schedule: Schedule, date: LocalDate): List<LocalTime> {
		if (!occursOn(schedule, date)) return emptyList()
		val times = if (schedule.periodType == PeriodType.ROTATION) {
			schedule.rotation[(ChronoUnit.DAYS.between(schedule.startDate, date) % schedule.rotation.size).toInt()]
		} else {
			schedule.times
		}
		val finishedAt = schedule.finishedAt
		val startFrom = schedule.startFrom
		return times.distinct().sorted().filter { time ->
			val moment = date.atTime(time)
			(finishedAt == null || moment.isBefore(finishedAt)) && (startFrom == null || !moment.isBefore(startFrom)) &&
				schedule.pauses.none { moment in it }
		}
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
