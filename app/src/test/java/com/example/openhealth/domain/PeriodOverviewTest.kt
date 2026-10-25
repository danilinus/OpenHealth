package com.example.openhealth.domain

import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals

class PeriodOverviewTest {
	private val day = LocalDate.of(2026, 3, 10)
	private val cutoff = LocalTime.of(5, 0)

	private fun dose(date: LocalDate, hour: Int, status: DoseStatus?, med: String = "m1") =
		PlannedDose("s-$med", med, date.atTime(hour, 0), status)

	@Test
	fun rangeEndsOnGivenDay() {
		assertEquals(day.minusDays(6) to day, PeriodOverview.range(day, 7))
	}

	@Test
	fun marksEachDayOfMedication() {
		val yesterday = day.minusDays(1)
		val before = day.minusDays(2)
		val doses = listOf(
			dose(before, 8, DoseStatus.TAKEN), dose(before, 20, DoseStatus.TAKEN),
			dose(yesterday, 8, DoseStatus.TAKEN), dose(yesterday, 20, null),
			dose(day, 8, DoseStatus.TAKEN), dose(day, 20, null),
		)
		val overview = PeriodOverview.medications(doses, before, day.plusDays(1), day.atTime(12, 0), cutoff).single()
		assertEquals(
			listOf(DayMark.TAKEN, DayMark.PARTIAL, DayMark.PENDING, DayMark.NONE),
			overview.days.map { it.second },
		)
		assertEquals(6, overview.planned)
		assertEquals(4, overview.taken)
		assertEquals(1, overview.failed)
	}

	@Test
	fun unmarkedDoseWaitsUntilNightCutoff() {
		val doses = listOf(dose(day, 20, null))
		val beforeCutoff = PeriodOverview.medications(doses, day, day, day.plusDays(1).atTime(4, 0), cutoff).single()
		assertEquals(DayMark.PENDING, beforeCutoff.days.single().second)
		val afterCutoff = PeriodOverview.medications(doses, day, day, day.plusDays(1).atTime(5, 0), cutoff).single()
		assertEquals(DayMark.MISSED, afterCutoff.days.single().second)
	}

	@Test
	fun separatesMedications() {
		val doses = listOf(dose(day, 8, DoseStatus.TAKEN, "a"), dose(day, 8, DoseStatus.SKIPPED, "b"))
		val result = PeriodOverview.medications(doses, day, day, day.atTime(12, 0), cutoff)
		assertEquals(listOf("a" to DayMark.TAKEN, "b" to DayMark.MISSED), result.map { it.medicationId to it.days.single().second })
	}

	@Test
	fun numericSeriesPerField() {
		val type = BuiltinRecordTypes.instantiate(BuiltinRecordTypes.template(BuiltinRecordType.BLOOD_PRESSURE), "t", 0)
		val records = listOf(
			RecordEntry("r2", "t", 200, mapOf("systolic" to "130", "diastolic" to "85")),
			RecordEntry("r1", "t", 100, mapOf("systolic" to "120", "diastolic" to "80", "pulse" to "70")),
			RecordEntry("x", "other", 150, mapOf("systolic" to "999")),
		)
		val series = PeriodOverview.series(type, records)
		assertEquals(listOf("systolic", "diastolic", "pulse"), series.map { it.field.key })
		assertEquals(listOf(BigDecimal("120"), BigDecimal("130")), series.first().points.map { it.value })
		assertEquals(1, series.last().points.size)
	}
}
