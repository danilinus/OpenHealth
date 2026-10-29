package com.example.openhealth.domain

import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** Чередование: 1 приём, 2 приёма, пауза — в одном графике. */
class RotationScheduleTest {
	private val morning = LocalTime.of(9, 0)
	private val evening = LocalTime.of(21, 0)
	private val start = LocalDate.of(2026, 3, 1)

	private fun rotation(vararg days: List<LocalTime>, end: LocalDate? = null) = Schedule(
		id = "s", medicationId = "m", dosage = BigDecimal.ONE, times = days.flatMap { it }.distinct().sorted(),
		periodType = PeriodType.ROTATION, startDate = start, endDate = end, rotation = days.toList(),
	)

	@Test
	fun daysFollowTheirOwnTimesAndCycleRepeats() {
		val schedule = rotation(listOf(morning), listOf(morning, evening))
		assertEquals(listOf(morning), ScheduleCalculator.timesOn(schedule, start))
		assertEquals(listOf(morning, evening), ScheduleCalculator.timesOn(schedule, start.plusDays(1)))
		assertEquals(listOf(morning), ScheduleCalculator.timesOn(schedule, start.plusDays(2)))
		assertEquals(listOf(morning, evening), ScheduleCalculator.timesOn(schedule, start.plusDays(3)))
		assertEquals(6, ScheduleCalculator.plannedMoments(schedule, start, start.plusDays(3)).size)
	}

	@Test
	fun emptyDayIsAPause() {
		val schedule = rotation(listOf(morning), emptyList(), listOf(morning))
		assertEquals(false, ScheduleCalculator.occursOn(schedule, start.plusDays(1)))
		assertEquals(emptyList(), ScheduleCalculator.timesOn(schedule, start.plusDays(1)))
		assertEquals(LocalDateTime.of(start.plusDays(2), morning), NextReminder.after(schedule, LocalDateTime.of(start, LocalTime.NOON)))
	}

	@Test
	fun nextReminderPicksTimeOfTheRightDay() {
		val schedule = rotation(listOf(morning), listOf(morning, evening))
		// после 9:00 первого дня (там один приём) следующий — 9:00 второго, а после него — вечерний приём второго дня
		assertEquals(LocalDateTime.of(start.plusDays(1), morning), NextReminder.after(schedule, LocalDateTime.of(start, morning)))
		assertEquals(LocalDateTime.of(start.plusDays(1), evening), NextReminder.after(schedule, LocalDateTime.of(start.plusDays(1), morning)))
		assertNull(NextReminder.after(rotation(listOf(morning), end = start), LocalDateTime.of(start, evening)))
	}

	@Test
	fun dailyUsageIsAveragePerCycleDay() {
		val schedule = rotation(listOf(morning), listOf(morning, evening))
		assertEquals(0, BigDecimal("1.5").compareTo(StockCalculator.dailyUsage(schedule)))
	}

	@Test
	fun rotationNeedsAtLeastOneDoseDay() {
		assertFailsWith<IllegalArgumentException> { rotation(emptyList(), emptyList()) }
	}
}
