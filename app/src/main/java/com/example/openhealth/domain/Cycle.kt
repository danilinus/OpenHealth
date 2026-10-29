package com.example.openhealth.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Фаза цикла (приблизительная, по среднему циклу). */
enum class CyclePhase { MENSTRUATION, FOLLICULAR, FERTILE, LUTEAL }

/**
 * Состояние цикла на день: [day] — номер дня с начала последних месячных, [daysUntilNext] — сколько дней до ожидаемых
 * следующих (отрицательное — задержка).
 */
data class CycleInfo(
	val lastStart: LocalDate,
	val day: Int,
	val cycleLength: Int,
	val periodLength: Int,
	val nextStart: LocalDate,
	val daysUntilNext: Int,
	val phase: CyclePhase,
)

/** Расчёт цикла по дням месячных (симптомы «скудные/умеренные/обильные»). Чистые функции без Android. */
object Cycle {
	const val DEFAULT_CYCLE_DAYS = 28
	const val DEFAULT_PERIOD_DAYS = 5
	private const val MIN_CYCLE = 15
	private const val MAX_CYCLE = 60
	private const val AVERAGED_CYCLES = 6

	/** Перерыв между днями выделений дольше стольки дней начинает новые месячные. */
	private const val NEW_PERIOD_GAP_DAYS = 3L

	/** Периоды месячных: списки подряд идущих дней (с допустимым перерывом), по порядку. */
	fun periods(flowDays: Set<LocalDate>): List<List<LocalDate>> {
		val result = ArrayList<MutableList<LocalDate>>()
		for (day in flowDays.sorted()) {
			val last = result.lastOrNull()
			if (last != null && ChronoUnit.DAYS.between(last.last(), day) <= NEW_PERIOD_GAP_DAYS) last += day else result += mutableListOf(day)
		}
		return result
	}

	/** Дни начала месячных по порядку. */
	fun starts(flowDays: Set<LocalDate>): List<LocalDate> = periods(flowDays).map { it.first() }

	/**
	 * Номер дня цикла для [date] по началам месячных [starts]; `null`, если отметок до этой даты нет или цикл давно
	 * закончился. Для дат после последнего начала счёт идёт по средней длине цикла [cycleLength] и начинается заново
	 * в ожидаемый день следующих месячных.
	 */
	fun dayOf(date: LocalDate, starts: List<LocalDate>, cycleLength: Int): Int? {
		val start = starts.lastOrNull { !it.isAfter(date) } ?: return null
		val days = ChronoUnit.DAYS.between(start, date).toInt()
		if (start == starts.last()) return days % cycleLength + 1
		return (days + 1).takeIf { it <= MAX_CYCLE }
	}

	/** Состояние цикла на [today]; `null`, если месячных ещё не отмечали. */
	fun info(flowDays: Set<LocalDate>, today: LocalDate): CycleInfo? {
		val periods = periods(flowDays.filter { !it.isAfter(today) }.toSet())
		val last = periods.lastOrNull() ?: return null
		val starts = periods.map { it.first() }
		val gaps = starts.zipWithNext { a, b -> ChronoUnit.DAYS.between(a, b).toInt() }.filter { it in MIN_CYCLE..MAX_CYCLE }.takeLast(AVERAGED_CYCLES)
		val cycleLength = if (gaps.isEmpty()) DEFAULT_CYCLE_DAYS else Math.round(gaps.average()).toInt()
		val lengths = periods.map { ChronoUnit.DAYS.between(it.first(), it.last()).toInt() + 1 }.takeLast(AVERAGED_CYCLES)
		val periodLength = Math.round(lengths.average()).toInt().coerceAtLeast(1)
		val lastStart = last.first()
		val day = ChronoUnit.DAYS.between(lastStart, today).toInt() + 1
		val nextStart = lastStart.plusDays(cycleLength.toLong())
		val ovulationDay = cycleLength - 14
		val phase = when {
			day <= periodLength -> CyclePhase.MENSTRUATION
			day in (ovulationDay - 5)..(ovulationDay + 1) -> CyclePhase.FERTILE
			day > ovulationDay + 1 -> CyclePhase.LUTEAL
			else -> CyclePhase.FOLLICULAR
		}
		return CycleInfo(lastStart, day, cycleLength, periodLength, nextStart, ChronoUnit.DAYS.between(today, nextStart).toInt(), phase)
	}
}
