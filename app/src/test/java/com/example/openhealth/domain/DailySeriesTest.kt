package com.example.openhealth.domain

import java.math.BigDecimal
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DailySeriesTest {
	private val zone = ZoneOffset.UTC

	private fun p(day: Int, hour: Int, v: String) =
		SeriesPoint(LocalDateTime.of(2026, 1, day, hour, 0).toInstant(zone).toEpochMilli(), BigDecimal(v))

	@Test
	fun averagesEachDayAtNoon() {
		val result = DailySeries.average(listOf(p(2, 21, "130"), p(1, 8, "120"), p(1, 21, "125"), p(2, 8, "121")), zone)
		assertEquals(listOf(BigDecimal("123"), BigDecimal("126")), result.map { it.value })
		assertEquals(LocalDateTime.of(2026, 1, 1, 12, 0).toInstant(zone).toEpochMilli(), result.first().at)
	}

	@Test
	fun keepsPrecisionOfDecimals() {
		val result = DailySeries.average(listOf(p(1, 7, "72.4"), p(1, 20, "72.9")), zone)
		assertEquals(BigDecimal("72.7"), result.single().value)
	}

	@Test
	fun onlyLongPeriodsWithSeveralReadingsPerDay() {
		val twice = listOf(p(1, 8, "120"), p(1, 21, "125"), p(2, 8, "121"))
		assertTrue(DailySeries.needed(twice, 30, zone))
		assertFalse(DailySeries.needed(twice, 7, zone))
		assertFalse(DailySeries.needed(listOf(p(1, 8, "120"), p(2, 8, "121")), 30, zone))
	}
}
