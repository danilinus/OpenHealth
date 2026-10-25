package com.example.openhealth.domain

import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MissedDosesTest {
	private val cutoff = LocalTime.of(5, 0)
	private val day = LocalDate.of(2026, 3, 10)
	private val nextDay = LocalDate.of(2026, 3, 11)
	private val zone = ZoneId.of("UTC")

	@Test
	fun cutoffAfterEveningIsNextDayAndAfterEarlyMorningIsSameDay() {
		assertEquals(nextDay.atTime(5, 0), MissedDoses.cutoffAfter(day.atTime(18, 0), cutoff))
		assertEquals(day.atTime(5, 0), MissedDoses.cutoffAfter(day.atTime(4, 0), cutoff))
	}

	@Test
	fun cutoffIsStrictlyAfterPlanAtExactlyCutoff() {
		assertEquals(nextDay.atTime(5, 0), MissedDoses.cutoffAfter(day.atTime(5, 0), cutoff))
	}

	@Test
	fun pendingBetweenPlanAndCutoffOnly() {
		val plan = day.atTime(18, 0)
		assertFalse(MissedDoses.isPending(plan, day.atTime(17, 59), cutoff), "до плана ещё не ожидает")
		assertTrue(MissedDoses.isPending(plan, plan, cutoff))
		assertTrue(MissedDoses.isPending(plan, nextDay.atTime(4, 59), cutoff))
		assertFalse(MissedDoses.isPending(plan, nextDay.atTime(5, 0), cutoff), "в порог уже не ожидает")
	}

	@Test
	fun overdueSlotsListsOnlyUnmarkedPastCutoff() {
		val schedule = Schedule(
			id = "s1", medicationId = "m1", dosage = BigDecimal("1"), times = listOf(LocalTime.of(8, 0), LocalTime.of(18, 0)),
			periodType = PeriodType.DAILY, startDate = day,
		)
		val morningMillis = day.atTime(8, 0).atZone(zone).toInstant().toEpochMilli()
		val eveningMillis = day.atTime(18, 0).atZone(zone).toInstant().toEpochMilli()

		// 05:00 следующего дня: порог уже прошёл для обоих, но утро отмечено
		val slots = MissedDoses.overdueSlots(schedule, day, day, nextDay.atTime(5, 0), cutoff, setOf(morningMillis), zone)
		assertEquals(listOf(eveningMillis), slots)

		// в 04:59 ничего ещё не просрочено
		assertEquals(emptyList(), MissedDoses.overdueSlots(schedule, day, day, nextDay.atTime(4, 59), cutoff, emptySet(), zone))
	}

	@Test
	fun logicalDayUsesCutoff() {
		assertEquals(day, MissedDoses.logicalDay(nextDay.atTime(2, 0), cutoff))
		assertEquals(nextDay, MissedDoses.logicalDay(nextDay.atTime(5, 0), cutoff))
	}
}
