package com.example.openhealth.domain

import java.time.temporal.ChronoUnit
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.assertNull

class RecordRemindersTest {
	private val morning = LocalTime.of(9, 0)

	private fun type(enabled: Boolean = true, interval: Int = 3, active: Boolean = true, deleted: Boolean = false) = RecordType(
		id = "t1", name = "Вес", fields = emptyList(), active = active, deleted = deleted,
		reminder = RecordReminder(enabled = enabled, intervalDays = interval, time = morning),
	)

	@Test
	fun firstReminderIsIntervalAfterAnchor() {
		// последняя запись 2026-03-10 в 20:00, раз в 3 дня в 09:00 → 2026-03-13 в 09:00
		val next = RecordReminders.next(type(), LocalDateTime.of(2026, 3, 10, 20, 0), now = LocalDateTime.of(2026, 3, 10, 21, 0))
		assertEquals(LocalDateTime.of(2026, 3, 13, 9, 0), next)
	}

	@Test
	fun reminderAcrossMonthBoundary() {
		// anchor 2026-02-27 → первый 2026-03-02 (раз в 3 дня), следующий 2026-03-05
		val next = RecordReminders.next(type(), LocalDateTime.of(2026, 2, 27, 9, 0), now = LocalDateTime.of(2026, 3, 2, 9, 0))
		assertEquals(LocalDateTime.of(2026, 3, 5, 9, 0), next)
	}

	@Test
	fun longOverdueAnchorJumpsToFutureOccurrence() {
		// anchor год назад: следующий — ближайший будущий по сетке 3 дня
		val anchor = LocalDateTime.of(2025, 1, 1, 8, 0)
		val now = LocalDateTime.of(2026, 3, 10, 12, 0)
		val next = RecordReminders.next(type(), anchor, now)!!
		val firstDay = anchor.toLocalDate().plusDays(3)
		assertEquals(LocalTime.of(9, 0), next.toLocalTime())
		assertTrue(next.isAfter(now))
		assertFalse(next.minusDays(3).isAfter(now), "предыдущий шаг уже прошёл")
		assertEquals(0L, ChronoUnit.DAYS.between(firstDay, next.toLocalDate()) % 3, "точки лежат на сетке от anchor")
	}

	@Test
	fun todayAfterTimeGivesNextGridDay() {
		val next = RecordReminders.next(type(interval = 1), LocalDateTime.of(2026, 3, 10, 8, 0), now = LocalDateTime.of(2026, 3, 10, 10, 0))
		assertEquals(LocalDateTime.of(2026, 3, 11, 9, 0), next)
	}

	@Test
	fun disabledInactiveOrDeletedGiveNothing() {
		val anchor = LocalDateTime.of(2026, 3, 10, 8, 0)
		val now = LocalDateTime.of(2026, 3, 10, 10, 0)
		assertNull(RecordReminders.next(type(enabled = false), anchor, now))
		assertNull(RecordReminders.next(type(active = false), anchor, now))
		assertNull(RecordReminders.next(type(deleted = true), anchor, now))
	}

	@Test
	fun anchorPrefersLastRecordThenActivation() {
		assertEquals(500L, RecordReminders.anchor(lastRecordedAt = 500L, activatedAt = 100L))
		assertEquals(100L, RecordReminders.anchor(lastRecordedAt = null, activatedAt = 100L))
		assertNull(RecordReminders.anchor(lastRecordedAt = null, activatedAt = null))
	}
}
