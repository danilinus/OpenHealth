package com.example.openhealth.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SnoozePolicyTest {
	@Test
	fun unknownOrMissingMinutesFallBackToDefault() {
		assertEquals(30, SnoozePolicy.normalize(null))
		assertEquals(30, SnoozePolicy.normalize(7))
		assertEquals(30, SnoozePolicy.normalize(0))
	}

	@Test
	fun allowedOptionsAreKept() {
		SnoozePolicy.MINUTES.forEach { assertEquals(it, SnoozePolicy.normalize(it)) }
		assertEquals(listOf(5, 10, 15, 30, 60), SnoozePolicy.MINUTES)
	}

	@Test
	fun fireTimeIsNowPlusDuration() {
		assertEquals(1_000L + 5 * 60_000L, SnoozePolicy.fireAt(1_000L, 5))
		assertEquals(1_000L + 60 * 60_000L, SnoozePolicy.fireAt(1_000L, 60))
	}

	@Test
	fun snoozeNeedsLiveUnmarkedSchedule() {
		assertTrue(SnoozePolicy.allowed(scheduleFound = true, remindersEnabled = true, alreadyMarked = false))
		assertFalse(SnoozePolicy.allowed(scheduleFound = false, remindersEnabled = true, alreadyMarked = false))
		assertFalse(SnoozePolicy.allowed(scheduleFound = true, remindersEnabled = false, alreadyMarked = false))
		assertFalse(SnoozePolicy.allowed(scheduleFound = true, remindersEnabled = true, alreadyMarked = true))
	}

	@Test
	fun repeatsUntilDeadline() {
		val now = 1_000_000L
		assertEquals(now + 30 * 60_000L, SnoozePolicy.repeatAt(now, 30, deadlineMillis = now + 31 * 60_000L))
		assertEquals(null, SnoozePolicy.repeatAt(now, 30, deadlineMillis = now + 30 * 60_000L))
	}
}
