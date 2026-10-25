package com.example.openhealth.domain

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.assertFalse

class DoseAttributionTest {
	private val threshold = DoseAttribution.DEFAULT_THRESHOLD
	private val day = LocalDate.of(2026, 3, 10)
	private val nextDay = LocalDate.of(2026, 3, 11)

	@Test
	fun exactlyAtThresholdBelongsToNewDay() {
		assertEquals(nextDay, DoseAttribution.plannedDay(nextDay.atTime(5, 0), threshold))
	}

	@Test
	fun oneMinuteBeforeThresholdBelongsToPreviousDay() {
		assertEquals(day, DoseAttribution.plannedDay(nextDay.atTime(4, 59), threshold))
	}

	@Test
	fun midnightBelongsToPreviousDay() {
		assertEquals(day, DoseAttribution.plannedDay(nextDay.atTime(0, 0), threshold))
	}

	@Test
	fun lateEveningBelongsToItsOwnDay() {
		assertEquals(day, DoseAttribution.plannedDay(day.atTime(23, 59), threshold))
	}

	@Test
	fun customThresholdIsRespected() {
		assertEquals(day, DoseAttribution.plannedDay(nextDay.atTime(6, 30), LocalTime.of(7, 0)))
	}

	@Test
	fun nightDoseIsMatchedToEveningPlan() {
		// план 18:00 вчера, отметка в 02:00 сегодня
		val planned = listOf(day.atTime(8, 0), day.atTime(18, 0))
		assertEquals(day.atTime(18, 0), DoseAttribution.plannedFor(nextDay.atTime(2, 0), planned, threshold))
	}

	@Test
	fun dayTimeDoseIsMatchedToNearestPlanOfThatDay() {
		val planned = listOf(day.atTime(8, 0), day.atTime(20, 0))
		assertEquals(day.atTime(8, 0), DoseAttribution.plannedFor(day.atTime(9, 0), planned, threshold))
	}

	@Test
	fun noPlanForThatDayGivesNull() {
		assertNull(DoseAttribution.plannedFor(nextDay.atTime(2, 0), listOf(nextDay.atTime(18, 0)), threshold))
	}

	@Test
	fun deadlineIsNextDayThresholdForEveningAndSameDayForEarlyMorning() {
		assertEquals(nextDay.atTime(5, 0), DoseAttribution.deadline(day.atTime(18, 0), threshold))
		assertEquals(day.atTime(5, 0), DoseAttribution.deadline(day.atTime(3, 0), threshold))
	}

	@Test
	fun overdueOnlyAfterDeadlineAndWithoutFinalStatus() {
		val evening = day.atTime(18, 0)
		val statusNone: (LocalDateTime) -> DoseStatus? = { null }
		val statusTaken: (LocalDateTime) -> DoseStatus? = { DoseStatus.TAKEN }
		val statusPending: (LocalDateTime) -> DoseStatus? = { DoseStatus.PLANNED }

		// за минуту до порога — ещё не просрочен
		assertTrue(DoseAttribution.overdue(listOf(evening), statusNone, nextDay.atTime(4, 59), threshold).isEmpty())
		// ровно в порог — просрочен
		assertEquals(listOf(evening), DoseAttribution.overdue(listOf(evening), statusNone, nextDay.atTime(5, 0), threshold))
		// отмеченный приём не трогаем
		assertFalse(DoseAttribution.overdue(listOf(evening), statusTaken, nextDay.atTime(6, 0), threshold).contains(evening))
		// отредактированный, но не отмеченный — просрочивается
		assertEquals(listOf(evening), DoseAttribution.overdue(listOf(evening), statusPending, nextDay.atTime(6, 0), threshold))
	}
}
