package com.example.openhealth.domain

import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NextReminderTest {
	// 2026-01-30 — пятница
	private val friday = LocalDate.of(2026, 1, 30)

	private fun schedule(
		times: List<LocalTime> = listOf(LocalTime.of(8, 0), LocalTime.of(20, 0)),
		periodType: PeriodType = PeriodType.DAILY,
		start: LocalDate = friday,
		end: LocalDate? = null,
		remindersEnabled: Boolean = true,
		weekdayMask: Int? = null,
		takeDays: Int? = null,
		pauseDays: Int? = null,
	) = Schedule(
		id = "s1", medicationId = "m1", dosage = BigDecimal("1"), times = times, periodType = periodType,
		weekdayMask = weekdayMask, takeDays = takeDays, pauseDays = pauseDays,
		startDate = start, endDate = end, remindersEnabled = remindersEnabled,
	)

	@Test
	fun nextTimeSameDay() {
		val next = NextReminder.after(schedule(), LocalDateTime.of(2026, 1, 30, 9, 0))
		assertEquals(LocalDateTime.of(2026, 1, 30, 20, 0), next)
	}

	@Test
	fun momentIsExcludedWhenEqual() {
		val next = NextReminder.after(schedule(), LocalDateTime.of(2026, 1, 30, 20, 0))
		assertEquals(LocalDateTime.of(2026, 1, 31, 8, 0), next)
	}

	@Test
	fun afterLastTimeOfMonthMovesToNextMonth() {
		val next = NextReminder.after(schedule(), LocalDateTime.of(2026, 1, 31, 21, 0))
		assertEquals(LocalDateTime.of(2026, 2, 1, 8, 0), next)
	}

	@Test
	fun momentBeforeStartGivesFirstDose() {
		val next = NextReminder.after(schedule(), LocalDateTime.of(2026, 1, 1, 0, 0))
		assertEquals(LocalDateTime.of(2026, 1, 30, 8, 0), next)
	}

	@Test
	fun noReminderAfterEndDate() {
		val s = schedule(end = friday)
		assertNull(NextReminder.after(s, LocalDateTime.of(2026, 1, 30, 21, 0)))
		assertEquals(LocalDateTime.of(2026, 1, 30, 20, 0), NextReminder.after(s, LocalDateTime.of(2026, 1, 30, 9, 0)))
	}

	@Test
	fun disabledRemindersGiveNothing() {
		assertNull(NextReminder.after(schedule(remindersEnabled = false), LocalDateTime.of(2026, 1, 30, 9, 0)))
	}

	@Test
	fun emptyTimesGiveNothing() {
		assertNull(NextReminder.after(schedule(times = emptyList()), LocalDateTime.of(2026, 1, 30, 9, 0)))
	}

	@Test
	fun weekdaysSkipUnselectedDays() {
		// только понедельник; 2026-02-02 — понедельник
		val s = schedule(periodType = PeriodType.WEEKDAYS, weekdayMask = 1, times = listOf(LocalTime.of(8, 0)))
		assertEquals(LocalDateTime.of(2026, 2, 9, 8, 0), NextReminder.after(s, LocalDateTime.of(2026, 2, 2, 9, 0)))
	}

	@Test
	fun cycleSkipsPauseDays() {
		// приём 1 день, пауза 2 дня: 30 января, затем 2 февраля
		val s = schedule(periodType = PeriodType.CYCLE, takeDays = 1, pauseDays = 2, times = listOf(LocalTime.of(8, 0)))
		assertEquals(LocalDateTime.of(2026, 2, 2, 8, 0), NextReminder.after(s, LocalDateTime.of(2026, 1, 30, 8, 0)))
	}
}
