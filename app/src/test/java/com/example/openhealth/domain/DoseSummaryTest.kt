package com.example.openhealth.domain

import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DoseSummaryTest {
	private fun dose(date: LocalDate, hour: Int, status: DoseStatus?) = PlannedDose("s1", "m1", date.atTime(hour, 0), status)

	@Test
	fun weekRangeIsMondayToSunday() {
		// 2026-03-11 — среда; понедельник 2026-03-09
		val (from, to) = DoseSummary.range(SummaryPeriod.WEEK, LocalDate.of(2026, 3, 11))
		assertEquals(LocalDate.of(2026, 3, 9), from)
		assertEquals(LocalDate.of(2026, 3, 15), to)
	}

	@Test
	fun monthRangeCoversFebruaryOfLeapYear() {
		val (from, to) = DoseSummary.range(SummaryPeriod.MONTH, LocalDate.of(2028, 2, 14))
		assertEquals(LocalDate.of(2028, 2, 1), from)
		assertEquals(LocalDate.of(2028, 2, 29), to)
	}

	@Test
	fun percentIsTakenOverPlannedAndCountsStatuses() {
		val d = LocalDate.of(2026, 3, 9)
		val doses = listOf(
			dose(d, 8, DoseStatus.TAKEN),
			dose(d, 20, DoseStatus.SKIPPED),
			dose(d.plusDays(1), 8, DoseStatus.TAKEN),
			dose(d.plusDays(1), 20, DoseStatus.MISSED),
			dose(d.plusDays(2), 8, DoseStatus.PLANNED),
			dose(d.plusDays(2), 20, null),
			dose(d.plusDays(20), 8, DoseStatus.TAKEN), // вне периода
		)
		val summary = DoseSummary.summarize(doses, d, d.plusDays(6))
		assertEquals(6, summary.planned)
		assertEquals(2, summary.taken)
		assertEquals(1, summary.skipped)
		assertEquals(1, summary.missed)
		assertEquals(2, summary.pending)
		assertEquals(33, summary.percent)
		assertEquals(listOf(2, 2, 2), summary.days.map { it.planned })
		assertEquals(1, summary.days[1].missed)
	}

	@Test
	fun noPlannedDosesGiveNullPercent() {
		val summary = DoseSummary.summarize(emptyList(), LocalDate.of(2026, 3, 9), LocalDate.of(2026, 3, 15))
		assertNull(summary.percent)
		assertEquals(emptyList(), summary.days)
	}

	@Test
	fun streakCountsDaysWithoutMissesAndSkipsEmptyDays() {
		val today = LocalDate.of(2026, 3, 12)
		val doses = listOf(
			dose(LocalDate.of(2026, 3, 9), 8, DoseStatus.MISSED), // обрывает серию
			dose(LocalDate.of(2026, 3, 10), 8, DoseStatus.TAKEN),
			// 11 марта приёмов нет — пропускаем
			dose(LocalDate.of(2026, 3, 12), 8, DoseStatus.TAKEN),
			dose(LocalDate.of(2026, 3, 12), 20, null), // ожидает — не обрывает
		)
		assertEquals(2, DoseSummary.streak(doses, today))
	}

	@Test
	fun streakStopsAtSkippedDay() {
		val doses = listOf(
			dose(LocalDate.of(2026, 3, 10), 8, DoseStatus.SKIPPED),
			dose(LocalDate.of(2026, 3, 11), 8, DoseStatus.TAKEN),
		)
		assertEquals(1, DoseSummary.streak(doses, LocalDate.of(2026, 3, 11)))
		assertEquals(0, DoseSummary.streak(emptyList(), LocalDate.of(2026, 3, 11)))
	}

	@Test
	fun streakIgnoresFutureMoments() {
		val future = PlannedDose("s1", "m1", LocalDateTime.of(2026, 3, 20, 8, 0), DoseStatus.MISSED)
		assertEquals(0, DoseSummary.streak(listOf(future), LocalDate.of(2026, 3, 12)))
	}
}
