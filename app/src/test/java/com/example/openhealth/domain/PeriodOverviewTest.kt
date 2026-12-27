package com.example.openhealth.domain

import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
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
	fun partialDaysKeepTheirOwnShare() {
		val before = day.minusDays(1)
		fun doses(date: LocalDate, taken: Int) = List(5) { dose(date, 8 + it * 2, if (it < taken) DoseStatus.TAKEN else null) }
		val overview = PeriodOverview.medications(doses(before, 1) + doses(day, 3), before, day, day.plusDays(2).atTime(12, 0), cutoff).single()
		assertEquals(listOf(DayMark.PARTIAL, DayMark.PARTIAL), overview.days.map { it.second })
		assertEquals(listOf(DayCount(5, 1), DayCount(5, 3)), overview.days.map { overview.counts[it.first] })
		assertEquals(listOf(0.2f, 0.6f), overview.days.map { overview.counts.getValue(it.first).share })
		assertEquals(0f, DayCount(0, 0, extra = 2).share)
	}

	@Test
	fun dayWithOnlyDeliberatelySkippedDosesIsSkippedNotUnknown() {
		val later = day.plusDays(2).atTime(12, 0)
		fun mark(vararg statuses: DoseStatus?) =
			PeriodOverview.medications(statuses.mapIndexed { i, st -> dose(day, 8 + i * 4, st) }, day, day, later, cutoff).single().days.single().second

		// пользователь сам нажал «Пропустить» — приёма точно не было
		assertEquals(DayMark.SKIPPED, mark(DoseStatus.SKIPPED))
		assertEquals(DayMark.SKIPPED, mark(DoseStatus.SKIPPED, DoseStatus.SKIPPED))
		// ничего не нажато (или система сама пометила пропущенным) — неизвестно, принято ли
		assertEquals(DayMark.MISSED, mark(null))
		assertEquals(DayMark.MISSED, mark(DoseStatus.MISSED))
		assertEquals(DayMark.MISSED, mark(DoseStatus.SKIPPED, null))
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
		assertEquals(listOf("a" to DayMark.TAKEN, "b" to DayMark.SKIPPED), result.map { it.medicationId to it.days.single().second })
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

	@Test
	fun manualDosesFillDaysWithoutPlanAndCount() {
		val from = LocalDate.of(2026, 3, 1)
		val to = LocalDate.of(2026, 3, 3)
		val manual = listOf(LocalDateTime.of(2026, 3, 1, 12, 0), LocalDateTime.of(2026, 3, 1, 18, 0), LocalDateTime.of(2026, 3, 9, 12, 0))
		val overview = PeriodOverview.withManual(null, "m", from, to, manual)!!
		assertEquals(listOf(DayMark.TAKEN, DayMark.NONE, DayMark.NONE), overview.days.map { it.second })
		assertEquals(2, overview.taken)
		assertEquals(2, overview.planned)
		assertEquals(DayCount(0, 0, extra = 2), overview.counts[from])
		assertEquals(2, overview.counts[from]?.repeats)
		// ни плана, ни разовых приёмов в периоде — препарата в сводке нет
		assertEquals(null, PeriodOverview.withManual(null, "m", from, to, listOf(LocalDateTime.of(2026, 4, 1, 9, 0))))
	}

	@Test
	fun streakCountsLastTakenDaysAndStopsAtMissed() {
		val d = LocalDate.of(2026, 3, 1)
		fun days(vararg marks: DayMark) = marks.mapIndexed { i, m -> d.plusDays(i.toLong()) to m }
		assertEquals(3, PeriodOverview.streak(days(DayMark.MISSED, DayMark.TAKEN, DayMark.NONE, DayMark.TAKEN, DayMark.TAKEN, DayMark.PENDING)))
		assertEquals(0, PeriodOverview.streak(days(DayMark.TAKEN, DayMark.PARTIAL)))
		assertEquals(0, PeriodOverview.streak(emptyList()))
	}
}
