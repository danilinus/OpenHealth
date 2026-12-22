package com.example.openhealth.ui.profile

import com.example.openhealth.domain.PeriodType
import java.time.LocalDate
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SchedulePatternLengthTest {
	private val start = LocalDate.of(2026, 1, 1)
	private fun state() = PatternState(
		times = listOf(LocalTime.NOON), periodType = PeriodType.DAILY, every = 2, weekdays = 0, take = 1, pause = 1,
		start = start, end = start.plusDays(9), reminders = false,
	)

	@Test
	fun lengthAndEndFollowEachOther() {
		val s = state()
		assertEquals(10, s.lengthDays)
		s.setLength(30)
		assertEquals(LocalDate.of(2026, 1, 30), s.endDate)
		s.endDate = start
		assertEquals(1, s.lengthDays)
	}

	@Test
	fun movingStartKeepsLength() {
		val s = state()
		s.moveStart(start.plusDays(5))
		assertEquals(10, s.lengthDays)
		assertEquals(start.plusDays(14), s.endDate)
		// Окончание раньше начала: сдвиг начала его не «чинит» молча
		s.endDate = start
		s.moveStart(start.plusDays(3))
		assertTrue(s.endError)
	}
}
