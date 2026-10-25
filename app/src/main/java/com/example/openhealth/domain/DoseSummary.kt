package com.example.openhealth.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.TemporalAdjusters

/** Плановый приём и его текущий статус: `null` — отметки ещё нет. */
data class PlannedDose(
	val scheduleId: String,
	val medicationId: String,
	val moment: LocalDateTime,
	val status: DoseStatus?,
)

/** Итоги за один день: сколько было запланировано и что с этим стало. */
data class DaySummary(
	val date: LocalDate,
	val planned: Int,
	val taken: Int,
	val skipped: Int,
	val missed: Int,
)

/**
 * Итоги за период. [percent] — выполнение taken / planned в процентах, `null` если приёмов не было.
 * [pending] — приёмы без отметки (ещё не наступил срок или отредактированы, но не отмечены).
 */
data class PeriodSummary(
	val from: LocalDate,
	val to: LocalDate,
	val planned: Int,
	val taken: Int,
	val skipped: Int,
	val missed: Int,
	val pending: Int,
	val percent: Int?,
	val days: List<DaySummary>,
)

enum class SummaryPeriod { WEEK, MONTH }

object DoseSummary {
	/** Диапазон периода, включая обе границы: неделя — понедельник…воскресенье, месяц — от первого до последнего числа. */
	fun range(period: SummaryPeriod, anchor: LocalDate): Pair<LocalDate, LocalDate> = when (period) {
		SummaryPeriod.WEEK -> {
			val monday = anchor.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
			monday to monday.plusDays(6)
		}
		SummaryPeriod.MONTH -> anchor.withDayOfMonth(1).let { it to it.with(TemporalAdjusters.lastDayOfMonth()) }
	}

	/**
	 * Итоги приёмов за [from]..[to] включительно. Приёмы, попавшие в будущее относительно [today], считаются как есть:
	 * вызывающий код решает, какие моменты передавать.
	 */
	fun summarize(doses: List<PlannedDose>, from: LocalDate, to: LocalDate): PeriodSummary {
		val inRange = doses.filter { !it.moment.toLocalDate().isBefore(from) && !it.moment.toLocalDate().isAfter(to) }
		val days = inRange.groupBy { it.moment.toLocalDate() }.toSortedMap().map { (date, list) -> dayOf(date, list) }
		val planned = inRange.size
		val taken = inRange.count { it.status == DoseStatus.TAKEN }
		val percent = if (planned == 0) null else BigDecimal(taken * 100).divide(BigDecimal(planned), 0, RoundingMode.HALF_UP).toInt()
		return PeriodSummary(
			from = from, to = to, planned = planned, taken = taken,
			skipped = inRange.count { it.status == DoseStatus.SKIPPED },
			missed = inRange.count { it.status == DoseStatus.MISSED },
			pending = inRange.count { it.status == null || it.status == DoseStatus.PLANNED || it.status == DoseStatus.SNOOZED },
			percent = percent, days = days,
		)
	}

	/**
	 * Текущая серия дней без пропусков: идём от [today] назад, дни без приёмов пропускаем, первый день с пропуском
	 * (SKIPPED или MISSED) обрывает серию. Сегодняшний день, где пропусков нет, входит в серию.
	 */
	fun streak(doses: List<PlannedDose>, today: LocalDate): Int {
		val byDay = doses.filter { !it.moment.toLocalDate().isAfter(today) }.groupBy { it.moment.toLocalDate() }
		var count = 0
		var day = today
		while (true) {
			val list = byDay[day]
			if (list != null) {
				if (list.any { it.status == DoseStatus.SKIPPED || it.status == DoseStatus.MISSED }) break
				count++
			}
			val earliest = byDay.keys.minOrNull() ?: break
			if (day.isBefore(earliest)) break
			day = day.minusDays(1)
		}
		return count
	}

	private fun dayOf(date: LocalDate, list: List<PlannedDose>) = DaySummary(
		date = date,
		planned = list.size,
		taken = list.count { it.status == DoseStatus.TAKEN },
		skipped = list.count { it.status == DoseStatus.SKIPPED },
		missed = list.count { it.status == DoseStatus.MISSED },
	)
}
