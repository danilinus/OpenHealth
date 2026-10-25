package com.example.openhealth.domain

import java.time.LocalTime
import java.time.ZoneId
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RecordReminderPlannerTest {
	private val zone: ZoneId = ZoneId.of("UTC")

	private fun millis(year: Int, month: Int, day: Int, hour: Int, minute: Int = 0): Long =
		LocalDateTime.of(year, month, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

	private fun type(
		enabled: Boolean = true,
		active: Boolean = true,
		activatedAt: Long? = millis(2026, 1, 1, 8),
		intervalDays: Int = 3,
	) = RecordType(
		id = "t1", name = "Вес", fields = emptyList(), active = active, activatedAt = activatedAt,
		reminder = RecordReminder(enabled = enabled, intervalDays = intervalDays, time = LocalTime.of(9, 0)),
	)

	@Test
	fun firstReminderIsIntervalAfterLastRecord() {
		// запись 10 января в 10:00, раз в 3 дня в 9:00 — следующее 13 января в 9:00
		val next = RecordReminderPlanner.nextAt(type(), lastRecordedAt = millis(2026, 1, 10, 10), nowMillis = millis(2026, 1, 11, 0), zone)
		assertEquals(millis(2026, 1, 13, 9), next)
	}

	@Test
	fun withoutRecordsCountsFromActivation() {
		// активация 1 января в 8:00 — первое напоминание 4 января в 9:00
		val next = RecordReminderPlanner.nextAt(type(), lastRecordedAt = null, nowMillis = millis(2026, 1, 2, 0), zone)
		assertEquals(millis(2026, 1, 4, 9), next)
	}

	@Test
	fun passedIntervalsAreSkipped() {
		// отсчёт давно прошёл: следующее напоминание строго позже now
		val now = millis(2026, 2, 20, 12)
		val next = RecordReminderPlanner.nextAt(type(), lastRecordedAt = millis(2026, 1, 1, 8), nowMillis = now, zone)
		// отсчёт 1 января: слоты 4, 7, … 18 февраля (до now), следующий — 21 февраля
		assertEquals(millis(2026, 2, 21, 9), next)
	}

	@Test
	fun disabledInactiveOrWithoutAnchorGivesNothing() {
		assertNull(RecordReminderPlanner.nextAt(type(enabled = false), null, millis(2026, 1, 2, 0), zone))
		assertNull(RecordReminderPlanner.nextAt(type(active = false), null, millis(2026, 1, 2, 0), zone))
		assertNull(RecordReminderPlanner.nextAt(type(activatedAt = null), null, millis(2026, 1, 2, 0), zone))
	}
}
