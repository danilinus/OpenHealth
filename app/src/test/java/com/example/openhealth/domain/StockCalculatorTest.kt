package com.example.openhealth.domain

import java.math.BigDecimal
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StockCalculatorTest {
	private fun num(s: String) = BigDecimal(s)

	private fun schedule(
		dosage: String = "1",
		times: Int = 1,
		periodType: PeriodType = PeriodType.DAILY,
		periodN: Int? = null,
		weekdayMask: Int? = null,
		takeDays: Int? = null,
		pauseDays: Int? = null,
	) = Schedule(
		id = "s1", medicationId = "m1", dosage = num(dosage),
		times = List(times) { LocalTime.of(8 + it, 0) }, periodType = periodType,
		periodN = periodN, weekdayMask = weekdayMask, takeDays = takeDays, pauseDays = pauseDays,
		startDate = LocalDate.of(2026, 1, 1),
	)

	private fun medication(stock: String?, threshold: String?, notify: Boolean) = Medication(
		id = "m1", name = "Тест", stockAmount = stock?.let(::num), lowStockThreshold = threshold?.let(::num),
		lowStockNotify = notify,
	)

	@Test
	fun dosageIsSubtracted() {
		assertEquals(num("8.0"), StockCalculator.afterDose(num("10.5"), num("2.5")))
	}

	@Test
	fun stockDoesNotGoBelowZero() {
		assertEquals(0, StockCalculator.afterDose(num("1"), num("3"))!!.compareTo(BigDecimal.ZERO))
	}

	@Test
	fun untrackedStockStaysUntracked() {
		assertNull(StockCalculator.afterDose(null, num("1")))
	}

	@Test
	fun dailyUsageMultipliesDoseByTimes() {
		assertEquals(0, num("1.0").compareTo(StockCalculator.dailyUsage(schedule(dosage = "0.5", times = 2))))
	}

	@Test
	fun everyTwoDaysHalvesUsage() {
		val usage = StockCalculator.dailyUsage(schedule(periodType = PeriodType.EVERY_N_DAYS, periodN = 2))
		assertEquals(0, num("0.5").compareTo(usage))
	}

	@Test
	fun weekdaysUsageIsShareOfSevenDays() {
		val mask = ScheduleCalculator.weekdayMask(listOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY))
		val usage = StockCalculator.dailyUsage(schedule(periodType = PeriodType.WEEKDAYS, weekdayMask = mask))
		assertEquals(num("0.2857"), usage.setScale(4, java.math.RoundingMode.HALF_UP))
	}

	@Test
	fun cycleUsageIsTakeShareOfCycle() {
		val usage = StockCalculator.dailyUsage(schedule(periodType = PeriodType.CYCLE, takeDays = 2, pauseDays = 2))
		assertEquals(0, num("0.5").compareTo(usage))
	}

	@Test
	fun usageOfSeveralSchedulesIsSummed() {
		val usage = StockCalculator.dailyUsage(listOf(schedule(dosage = "1"), schedule(dosage = "2")))
		assertEquals(0, num("3").compareTo(usage))
	}

	@Test
	fun daysLeftRoundsDownToWholeDays() {
		assertEquals(15, StockCalculator.daysLeft(num("30"), num("2")))
		assertEquals(14, StockCalculator.daysLeft(num("29"), num("2")))
	}

	@Test
	fun daysLeftWithoutUsageIsUnlimitedAndEmptyStockIsZero() {
		assertNull(StockCalculator.daysLeft(num("30"), BigDecimal.ZERO))
		assertEquals(0, StockCalculator.daysLeft(BigDecimal.ZERO, num("2")))
	}

	@Test
	fun lowStockNoticeNeedsThresholdAndFlag() {
		assertTrue(StockCalculator.needsLowStockNotice(medication("5", "5", notify = true)), "остаток равен порогу")
		assertTrue(StockCalculator.needsLowStockNotice(medication("4.5", "5", notify = true)))
		assertFalse(StockCalculator.needsLowStockNotice(medication("6", "5", notify = true)))
		assertFalse(StockCalculator.needsLowStockNotice(medication("1", "5", notify = false)))
		assertFalse(StockCalculator.needsLowStockNotice(medication(null, "5", notify = true)))
		assertFalse(StockCalculator.needsLowStockNotice(medication("1", null, notify = true)))
	}

	@Test
	fun daysLeftFollowsRealScheduleNotAverage() {
		// Курс 30 дней приёма и 60 паузы: одна таблетка — это один день приёма, а не три «средних»
		val cycle = schedule(periodType = PeriodType.CYCLE, takeDays = 30, pauseDays = 60)
		val now = java.time.LocalDateTime.of(2026, 1, 5, 7, 0)
		assertEquals(1, StockCalculator.daysLeft(num("1"), listOf(cycle), null, now))
		assertEquals(5, StockCalculator.daysLeft(num("5"), listOf(cycle), null, now))
	}

	@Test
	fun daysLeftEqualsTabletsWhetherTodayIsTakenOrNot() {
		val daily = Schedule(
			"d", "m", num("1"), times = listOf(java.time.LocalTime.of(11, 0)), periodType = PeriodType.DAILY,
			startDate = java.time.LocalDate.of(2026, 1, 1),
		)
		val day = java.time.LocalDate.of(2026, 1, 5)
		// До приёма и после него: 25 таблеток по одной в день — 25 дней
		assertEquals(25, StockCalculator.daysLeft(num("25"), listOf(daily), null, day.atTime(9, 0)))
		assertEquals(25, StockCalculator.daysLeft(num("25"), listOf(daily), null, day.atTime(21, 0)))
		assertEquals(0, StockCalculator.daysLeft(num("0"), listOf(daily), null, day.atTime(21, 0)))
	}

	@Test
	fun refillAddsToStock() {
		assertEquals(0, num("34.5").compareTo(StockCalculator.afterRefill(num("4.5"), num("30"))))
		assertEquals(0, num("30").compareTo(StockCalculator.afterRefill(null, num("30"))))
	}

	@Test
	fun daysLeftIsNullWithoutUsage() {
		assertNull(StockCalculator.daysLeft(num("5"), emptyList(), null, java.time.LocalDateTime.of(2026, 1, 5, 7, 0)))
	}
}
