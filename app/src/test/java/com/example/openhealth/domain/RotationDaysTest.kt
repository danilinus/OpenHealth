package com.example.openhealth.domain

import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals

class RotationDaysTest {
	private val morning = LocalTime.of(10, 0)
	private val evening = LocalTime.of(22, 0)

	@Test
	fun equalNeighbourDaysAreMergedIntoOneRun() {
		val runs = RotationDays.runs(listOf(listOf(morning), listOf(morning, evening), listOf(evening, morning)))

		assertEquals(
			listOf(RotationRun(1, 1, listOf(morning)), RotationRun(2, 3, listOf(morning, evening))),
			runs,
		)
	}

	@Test
	fun pauseDaysAreRunsWithoutTimes() {
		val runs = RotationDays.runs(listOf(listOf(morning), emptyList(), emptyList(), listOf(morning)))

		assertEquals(
			listOf(RotationRun(1, 1, listOf(morning)), RotationRun(2, 3, emptyList()), RotationRun(4, 4, listOf(morning))),
			runs,
		)
	}
}
