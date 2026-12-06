package com.example.openhealth.domain

import java.math.BigDecimal
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ScheduleCalculatorTest {
	// 2026-01-30 — пятница; 2026-02-02 — понедельник
	private val friday = LocalDate.of(2026, 1, 30)
	private val morning = LocalTime.of(8, 0)
	private val evening = LocalTime.of(20, 0)

	private fun schedule(
		periodType: PeriodType = PeriodType.DAILY,
		times: List<LocalTime> = listOf(morning),
		start: LocalDate = friday,
		end: LocalDate? = null,
		periodN: Int? = null,
		weekdayMask: Int? = null,
		takeDays: Int? = null,
		pauseDays: Int? = null,
		deleted: Boolean = false,
	) = Schedule(
		id = "s1", medicationId = "m1", dosage = BigDecimal("1"), times = times, periodType = periodType,
		periodN = periodN, weekdayMask = weekdayMask, takeDays = takeDays, pauseDays = pauseDays,
		startDate = start, endDate = end, deleted = deleted,
	)

	@Test
	fun dailyCrossesMonthBoundary() {
		val s = schedule(times = listOf(morning, evening))
		val moments = ScheduleCalculator.plannedMoments(s, LocalDate.of(2026, 1, 29), LocalDate.of(2026, 2, 2))
		assertEquals(8, moments.size)
		assertEquals(LocalDateTime.of(2026, 1, 30, 8, 0), moments.first())
		assertEquals(LocalDateTime.of(2026, 2, 1, 20, 0), moments[5])
		assertEquals(LocalDateTime.of(2026, 2, 2, 20, 0), moments.last())
	}

	@Test
	fun momentsAreSortedAndDistinctTimes() {
		val s = schedule(times = listOf(evening, morning, evening))
		val moments = ScheduleCalculator.plannedMoments(s, friday, friday)
		assertEquals(listOf(LocalDateTime.of(2026, 1, 30, 8, 0), LocalDateTime.of(2026, 1, 30, 20, 0)), moments)
	}

	@Test
	fun everyNDaysCountsFromStartAcrossMonths() {
		val s = schedule(PeriodType.EVERY_N_DAYS, periodN = 3)
		assertTrue(ScheduleCalculator.occursOn(s, friday))
		assertFalse(ScheduleCalculator.occursOn(s, LocalDate.of(2026, 1, 31)))
		assertTrue(ScheduleCalculator.occursOn(s, LocalDate.of(2026, 2, 2)))
		assertTrue(ScheduleCalculator.occursOn(s, LocalDate.of(2026, 2, 5)))
		assertFalse(ScheduleCalculator.occursOn(s, LocalDate.of(2026, 1, 27)), "до старта график не действует")
	}

	@Test
	fun weekdaysMaskAcrossMonthAndYearBoundary() {
		val mask = ScheduleCalculator.weekdayMask(listOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY))
		assertEquals(17, mask)
		val s = schedule(PeriodType.WEEKDAYS, weekdayMask = mask)
		assertTrue(ScheduleCalculator.occursOn(s, friday))
		assertFalse(ScheduleCalculator.occursOn(s, LocalDate.of(2026, 2, 1)), "воскресенье не выбрано")
		assertTrue(ScheduleCalculator.occursOn(s, LocalDate.of(2026, 2, 2)))
		assertFalse(ScheduleCalculator.occursOn(s, LocalDate.of(2026, 2, 3)))
		// 2027-01-01 — пятница, через год
		assertTrue(ScheduleCalculator.occursOn(s, LocalDate.of(2027, 1, 1)))
	}

	@Test
	fun cycleTakesThenPauses() {
		// приём 2 дня, пауза 1 день: 30 и 31 января, пауза 1 февраля, снова 2 и 3 февраля, пауза 4 февраля
		val s = schedule(PeriodType.CYCLE, takeDays = 2, pauseDays = 1)
		val pattern = (0..5).map { ScheduleCalculator.occursOn(s, friday.plusDays(it.toLong())) }
		assertEquals(listOf(true, true, false, true, true, false), pattern)
	}

	@Test
	fun endDateIsInclusive() {
		val s = schedule(end = LocalDate.of(2026, 2, 1))
		val moments = ScheduleCalculator.plannedMoments(s, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 2, 28))
		assertEquals(3, moments.size)
		assertEquals(LocalDateTime.of(2026, 2, 1, 8, 0), moments.last())
		assertFalse(ScheduleCalculator.occursOn(s, LocalDate.of(2026, 2, 2)))
	}

	@Test
	fun rangeEntirelyBeforeOrAfterScheduleIsEmpty() {
		val s = schedule(end = LocalDate.of(2026, 2, 1))
		assertEquals(emptyList(), ScheduleCalculator.plannedMoments(s, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 10)))
		assertEquals(emptyList(), ScheduleCalculator.plannedMoments(s, LocalDate.of(2026, 2, 5), LocalDate.of(2026, 2, 10)))
	}

	@Test
	fun rangeClippedToStartAndEnd() {
		val s = schedule(start = LocalDate.of(2026, 1, 30), end = LocalDate.of(2026, 1, 31))
		val moments = ScheduleCalculator.plannedMoments(s, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 3, 1))
		assertEquals(listOf(LocalDate.of(2026, 1, 30), LocalDate.of(2026, 1, 31)), moments.map { it.toLocalDate() })
	}

	@Test
	fun deletedScheduleHasNoMoments() {
		val s = schedule(deleted = true)
		assertFalse(ScheduleCalculator.occursOn(s, friday))
		assertEquals(emptyList(), ScheduleCalculator.plannedMoments(s, friday, friday.plusDays(3)))
	}

	@Test
	fun invalidPeriodParametersAreRejected() {
		assertFailsWith<IllegalArgumentException> { schedule(PeriodType.EVERY_N_DAYS, periodN = 0) }
		assertFailsWith<IllegalArgumentException> { schedule(PeriodType.WEEKDAYS, weekdayMask = 0) }
		assertFailsWith<IllegalArgumentException> { schedule(PeriodType.CYCLE, takeDays = 0, pauseDays = 1) }
		assertFailsWith<IllegalArgumentException> { schedule(PeriodType.CYCLE, takeDays = 1, pauseDays = -1) }
		assertFailsWith<IllegalArgumentException> { schedule(end = friday.minusDays(1)) }
	}

	@Test
	fun finishedScheduleStopsAtFinishMomentAndHasNoReminders() {
		val finished = schedule(times = listOf(morning, evening)).copy(finishedAt = friday.plusDays(1).atTime(12, 0))

		assertEquals(
			listOf(friday.atTime(morning), friday.atTime(evening), friday.plusDays(1).atTime(morning)),
			ScheduleCalculator.plannedMoments(finished, friday, friday.plusDays(5)),
		)
		assertEquals(null, NextReminder.after(finished, friday.plusDays(1).atTime(9, 0)))
	}

	@Test
	fun scheduleCreatedInPlaceOfFinishedOneStartsFromThatMoment() {
		val cut = friday.plusDays(1).atTime(12, 0)
		val old = schedule(times = listOf(morning, evening)).copy(finishedAt = cut)
		val next = schedule(times = listOf(LocalTime.of(9, 0), LocalTime.of(21, 0))).copy(startFrom = cut)

		// Приёмы раньше момента смены остались за прежним графиком, нового графика в них нет
		assertEquals(
			listOf(friday.plusDays(1).atTime(21, 0), friday.plusDays(2).atTime(9, 0)),
			ScheduleCalculator.plannedMoments(next, friday, friday.plusDays(2)).take(2),
		)
		assertFalse(ScheduleCalculator.occursOn(next, friday))
		// Момент смены принадлежит ровно одному из двух графиков
		val both = (ScheduleCalculator.plannedMoments(old, friday, friday.plusDays(1)) + ScheduleCalculator.plannedMoments(next, friday, friday.plusDays(1)))
		assertEquals(both.distinct().size, both.size)
		assertEquals(friday.plusDays(1), next.effectiveStart)
	}

	@Test
	fun sameSettingsIgnoresScaleOfAmountsAndServiceFields() {
		val a = schedule()
		assertTrue(a.sameSettings(a.copy(dosage = BigDecimal("1.0"), updatedAt = 5, finishedAt = null)))
		assertFalse(a.sameSettings(a.copy(times = listOf(evening))))
		assertFalse(a.sameSettings(a.copy(dosage = BigDecimal("2"))))
	}

	@Test
	fun daysSpentInArchiveGiveNoDosesAfterScheduleIsResumed() {
		val finishedAt = friday.plusDays(1).atTime(12, 0)
		val resumedAt = friday.plusDays(4).atTime(9, 30)
		val resumed = schedule(times = listOf(morning, evening)).copy(finishedAt = finishedAt).resumedAt(resumedAt)

		assertEquals(null, resumed.finishedAt)
		assertEquals(listOf(SchedulePause(finishedAt, resumedAt)), resumed.pauses)
		assertEquals(
			listOf(
				friday.atTime(morning), friday.atTime(evening), friday.plusDays(1).atTime(morning),
				friday.plusDays(4).atTime(evening), friday.plusDays(5).atTime(morning),
			),
			ScheduleCalculator.plannedMoments(resumed, friday, friday.plusDays(5)).take(5),
		)
	}

	@Test
	fun resumingInTheSameMinuteLeavesNoPause() {
		val finishedAt = friday.atTime(12, 0)
		assertEquals(emptyList(), schedule().copy(finishedAt = finishedAt).resumedAt(finishedAt).pauses)
	}

	@Test
	fun pausesTextRoundTrips() {
		val pauses = listOf(SchedulePause(friday.atTime(8, 0), friday.plusDays(2).atTime(9, 30)), SchedulePause(friday.plusDays(9).atTime(0, 0), friday.plusDays(10).atTime(7, 15)))
		assertEquals(pauses, SchedulePause.parseAll(SchedulePause.joinAll(pauses)))
		assertEquals(emptyList(), SchedulePause.parseAll(""))
	}
}
