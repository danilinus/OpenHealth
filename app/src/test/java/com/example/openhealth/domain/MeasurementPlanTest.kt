package com.example.openhealth.domain

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals

class MeasurementPlanTest {
	private val day = LocalDate.of(2026, 3, 10)

	private fun schedule(id: String, typeId: String, vararg times: LocalTime, type: PeriodType = PeriodType.DAILY, n: Int? = null) = MeasurementSchedule(
		id = id, typeId = typeId, times = times.toList(), periodType = type, periodN = n, startDate = LocalDate.of(2026, 3, 1),
	)

	@Test
	fun recordsCloseFirstSlotsOfTheirType() {
		val weight = schedule("s1", "weight", LocalTime.of(8, 0), LocalTime.of(20, 0))
		val slots = MeasurementPlan.slots(day, listOf(weight), mapOf("weight" to 1))
		assertEquals(listOf(true, false), slots.map { it.done })
		assertEquals(LocalDateTime.of(day, LocalTime.of(8, 0)), slots.first().moment)
	}

	@Test
	fun otherTypeRecordsDoNotCloseSlots() {
		val slots = MeasurementPlan.slots(day, listOf(schedule("s1", "weight", LocalTime.of(8, 0))), mapOf("pulse" to 3))
		assertEquals(listOf(false), slots.map { it.done })
	}

	@Test
	fun periodsApplyLikeMedicationSchedules() {
		val every3 = schedule("s2", "bp", LocalTime.of(9, 0), type = PeriodType.EVERY_N_DAYS, n = 3)
		// старт 1 марта, каждые 3 дня: 1, 4, 7, 10 — на 10-е измерение есть, на 11-е нет
		assertEquals(1, MeasurementPlan.slots(day, listOf(every3), emptyMap()).size)
		assertEquals(0, MeasurementPlan.slots(day.plusDays(1), listOf(every3), emptyMap()).size)
	}

	@Test
	fun overviewMarksDaysByRecordsAndShowsCounts() {
		val weight = schedule("s1", "weight", LocalTime.of(8, 0), LocalTime.of(20, 0))
		val now = LocalDateTime.of(2026, 3, 12, 12, 0)
		val records = listOf(LocalDateTime.of(2026, 3, 10, 8, 5), LocalDateTime.of(2026, 3, 11, 8, 0), LocalDateTime.of(2026, 3, 11, 20, 0))
		val overview = PeriodOverview.measurement("weight", listOf(weight), records, day, LocalDate.of(2026, 3, 12), now, LocalTime.of(5, 0))
		assertEquals(listOf(DayMark.PARTIAL, DayMark.TAKEN, DayMark.PENDING), overview.days.map { it.second })
		assertEquals(DayCount(planned = 2, done = 1), overview.counts[day])
		assertEquals(3, overview.taken)
		assertEquals(1, overview.failed)
	}

	@Test
	fun recordOnDayWithoutScheduleCountsAsDone() {
		val overview = PeriodOverview.measurement(
			"weight", emptyList(), listOf(LocalDateTime.of(day, LocalTime.NOON)), day, day, LocalDateTime.of(2026, 3, 12, 0, 0), LocalTime.of(5, 0),
		)
		assertEquals(DayMark.TAKEN, overview.days.single().second)
	}
}
