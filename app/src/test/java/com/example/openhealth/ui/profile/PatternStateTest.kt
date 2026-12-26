package com.example.openhealth.ui.profile

import com.example.openhealth.domain.PeriodType
import java.time.LocalDate
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Дни своего цикла в форме графика: номера карточек идут вместе со своими днями. */
class PatternStateTest {
	private val nine = LocalTime.of(9, 0)
	private val ten = LocalTime.of(10, 0)
	private val start = LocalDate.of(2026, 1, 30)

	private fun state(type: PeriodType = PeriodType.ROTATION, times: List<LocalTime> = listOf(nine), end: LocalDate? = null) = PatternState(
		times = times, periodType = type, every = 2, weekdays = 1, take = 21, pause = 7, start = start, end = end, reminders = true,
		rotation = listOf(listOf(nine), emptyList(), listOf(ten)),
	)

	@Test
	fun copyGoesRightAfterTheDay() {
		val state = state()
		state.copyRotationDay(0)
		assertEquals(listOf(listOf(nine), listOf(nine), emptyList(), listOf(ten)), state.rotation)
		assertEquals(listOf(0, 3, 1, 2), state.rotationIds)
	}

	@Test
	fun movedDayKeepsItsNumberAndTimes() {
		val state = state()
		state.moveRotationDay(2, 0)
		assertEquals(listOf(listOf(ten), listOf(nine), emptyList()), state.rotation)
		assertEquals(listOf(2, 0, 1), state.rotationIds)
		state.changeRotationDay(2) { it + nine }
		assertEquals(listOf(nine, ten), state.rotation.first())
		state.moveRotationDay(2, 5)
		assertEquals(listOf(2, 0, 1), state.rotationIds)
	}

	@Test
	fun lastDayIsNotRemovedAndNumbersAreNotReused() {
		val state = state()
		state.removeRotationDay(2)
		state.addRotationDay()
		assertEquals(listOf(0, 1, 3), state.rotationIds)
		listOf(0, 1, 3).forEach(state::removeRotationDay)
		assertEquals(listOf(3), state.rotationIds)
		assertEquals(1, state.rotation.size)
	}

	@Test
	fun errorPointsToItsBlock() {
		assertNull(state().errorItem())
		assertEquals(2, state(PeriodType.DAILY, times = emptyList()).errorItem())
		assertEquals(3, state(PeriodType.DAILY, end = start.minusDays(1)).errorItem())
		// Период, настройки, три дня, «Добавить день» и пустое место времени
		assertEquals(7, state(end = start.minusDays(1)).errorItem())
	}
}
