package com.example.openhealth.ui.profile

import com.example.openhealth.domain.DoseEvent
import com.example.openhealth.domain.DoseStatus
import com.example.openhealth.domain.Medication
import com.example.openhealth.domain.PeriodType
import com.example.openhealth.domain.Schedule
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DoseLogicTest {
	private val zone = ZoneId.of("UTC")
	private val day = LocalDate.of(2026, 3, 10)
	private val medication = Medication(id = "m1", name = "Тестин", stockAmount = BigDecimal("10"))
	private val schedule = Schedule(
		id = "s1",
		medicationId = "m1",
		dosage = BigDecimal("2"),
		times = listOf(LocalTime.of(8, 0), LocalTime.of(20, 0)),
		periodType = PeriodType.DAILY,
		startDate = LocalDate.of(2026, 1, 1),
	)

	private fun taken(dosage: String?) = DoseEvent(
		id = "e1",
		medicationId = "m1",
		takenAt = 0,
		status = DoseStatus.TAKEN,
		dosage = dosage?.let { BigDecimal(it) },
	)

	@Test
	fun plansEveryTimeOfDayAndMatchesMarks() {
		val at8 = day.atTime(8, 0).atZone(zone).toInstant().toEpochMilli()
		val mark = DoseEvent(
			id = "e1",
			medicationId = "m1",
			scheduleId = "s1",
			plannedAt = at8,
			takenAt = at8,
			status = DoseStatus.TAKEN,
			dosage = BigDecimal("2"),
		)
		val plan = DoseLogic.plan(day, listOf(schedule), mapOf("m1" to medication), listOf(mark), zone)
		assertEquals(2, plan.size)
		assertEquals(mark, plan[0].event)
		assertNull(plan[1].event)
	}

	@Test
	fun skipsSchedulesOfDeletedMedication() {
		val plan = DoseLogic.plan(day, listOf(schedule), mapOf("m1" to medication.copy(deleted = true)), emptyList(), zone)
		assertTrue(plan.isEmpty())
	}

	@Test
	fun takenDecreasesStockAndUndoRestoresIt() {
		val afterTaken = DoseLogic.stockAfter(medication, null, taken("2"))
		assertEquals(0, BigDecimal("8").compareTo(afterTaken.stockAmount))

		val restored = DoseLogic.stockAfter(afterTaken, taken("2"), null)
		assertEquals(0, BigDecimal("10").compareTo(restored.stockAmount))
	}

	@Test
	fun skippedDoesNotTouchStock() {
		val skipped = DoseEvent(id = "e2", medicationId = "m1", takenAt = 0, status = DoseStatus.SKIPPED, dosage = BigDecimal("2"))
		val result = DoseLogic.stockAfter(medication, null, skipped)
		assertEquals(0, BigDecimal("10").compareTo(result.stockAmount))
	}

	@Test
	fun stockNeverGoesBelowZero() {
		val low = medication.copy(stockAmount = BigDecimal("1"))
		val result = DoseLogic.stockAfter(low, null, taken("2"))
		assertEquals(0, BigDecimal.ZERO.compareTo(result.stockAmount))
	}

	@Test
	fun unknownStockStaysUnknown() {
		val untracked = medication.copy(stockAmount = null)
		assertNull(DoseLogic.stockAfter(untracked, null, taken("2")).stockAmount)
	}

	@Test
	fun changingDosageOfTakenDoseReplacesTheDeduction() {
		val withOld = DoseLogic.stockAfter(medication, null, taken("2"))
		val withNew = DoseLogic.stockAfter(withOld, taken("2"), taken("3"))
		assertEquals(0, BigDecimal("7").compareTo(withNew.stockAmount))
	}

	@Test
	fun sameAmountIgnoresScale() {
		assertTrue(DoseLogic.sameAmount(BigDecimal("1.0"), BigDecimal("1.00")))
		assertTrue(DoseLogic.sameAmount(null, null))
		assertFalse(DoseLogic.sameAmount(null, BigDecimal.ONE))
	}
}
