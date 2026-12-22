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
import kotlin.test.assertNotEquals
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
	fun editingSlotChargesStockOnceWithNewDose() {
		val at8 = day.atTime(8, 0).atZone(zone).toInstant().toEpochMilli()
		val dose = PlannedDose(schedule, medication, at8, null)
		// Отметки не было: заготовка с дозой графика, остаток она не списала
		val draft = DoseLogic.slotDraft(dose, at8 + 1000, "new")
		assertEquals(DoseStatus.PLANNED, draft.status)
		assertEquals(at8, draft.takenAt)
		assertEquals(schedule.dosage, draft.dosage)
		val four = draft.copy(status = DoseStatus.TAKEN, dosage = BigDecimal("4"))
		assertEquals(0, BigDecimal("6").compareTo(DoseLogic.stockAfter(medication, draft, four).stockAmount))
		// Уже принят на 2: доза стала 4 — списываются ещё 2
		val marked = four.copy(dosage = BigDecimal("2"))
		val again = DoseLogic.slotDraft(dose.copy(event = marked), at8 + 1000, "x")
		assertEquals(marked, again)
		assertEquals(0, BigDecimal("6").compareTo(DoseLogic.stockAfter(medication.copy(stockAmount = BigDecimal("8")), again, four).stockAmount))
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

	private val cutoff = LocalTime.of(5, 0)
	private fun at(hour: Int, minute: Int = 0, plusDays: Long = 0) = day.plusDays(plusDays).atTime(hour, minute)

	@Test
	fun futureDoseIsUpcomingNotMissed() {
		assertEquals(DoseState.UPCOMING, DoseLogic.state(null, at(20), at(10), cutoff, zone))
	}

	@Test
	fun pastDoseBeforeCutoffIsDue() {
		assertEquals(DoseState.DUE, DoseLogic.state(null, at(8), at(10), cutoff, zone))
		// после полуночи вчерашний вечерний приём ещё можно принять
		assertEquals(DoseState.DUE, DoseLogic.state(null, at(20), at(2, plusDays = 1), cutoff, zone))
	}

	@Test
	fun doseWithoutMarkAfterCutoffIsMissed() {
		assertEquals(DoseState.MISSED, DoseLogic.state(null, at(20), at(5, plusDays = 1), cutoff, zone))
		val planned = DoseEvent(id = "e", medicationId = "m1", takenAt = 0, status = DoseStatus.PLANNED)
		assertEquals(DoseState.MISSED, DoseLogic.state(planned, at(20), at(6, plusDays = 1), cutoff, zone))
	}

	@Test
	fun snoozedUntilLaterIsSnoozedThenDue() {
		val until = at(11).atZone(zone).toInstant().toEpochMilli()
		val snoozed = DoseEvent(id = "e", medicationId = "m1", takenAt = 0, status = DoseStatus.SNOOZED, snoozedUntil = until)
		assertEquals(DoseState.SNOOZED, DoseLogic.state(snoozed, at(8), at(10), cutoff, zone))
		assertEquals(DoseState.DUE, DoseLogic.state(snoozed, at(8), at(11, 1), cutoff, zone))
	}

	@Test
	fun marksWin() {
		assertEquals(DoseState.TAKEN, DoseLogic.state(taken("2"), at(20), at(10), cutoff, zone))
		val skipped = taken(null).copy(status = DoseStatus.SKIPPED)
		assertEquals(DoseState.SKIPPED, DoseLogic.state(skipped, at(8), at(10), cutoff, zone))
	}

	@Test
	fun logicalDayBeforeCutoffIsYesterday() {
		assertEquals(day, DoseLogic.logicalDay(at(2, plusDays = 1), cutoff))
		assertEquals(day.plusDays(1), DoseLogic.logicalDay(at(5, plusDays = 1), cutoff))
	}

	@Test
	fun dueDosesShareOneGroupWhileUpcomingAndSnoozedAreGroupedByTime() {
		// наступившие приёмы в разное время — одна группа
		assertEquals(DoseLogic.groupKey(DoseState.DUE, 1_000_000L, null), DoseLogic.groupKey(DoseState.DUE, 5_000_000L, null))
		// предстоящие — по минуте планового времени
		assertEquals(DoseLogic.groupKey(DoseState.UPCOMING, 120_000L, null), DoseLogic.groupKey(DoseState.UPCOMING, 150_000L, null))
		assertNotEquals(DoseLogic.groupKey(DoseState.UPCOMING, 120_000L, null), DoseLogic.groupKey(DoseState.UPCOMING, 180_000L, null))
		// отложенные — по моменту, до которого отложены
		assertEquals(DoseLogic.groupKey(DoseState.SNOOZED, 1L, 600_000L), DoseLogic.groupKey(DoseState.SNOOZED, 2L, 630_000L))
		assertNotEquals(DoseLogic.groupKey(DoseState.DUE, 1L, null), DoseLogic.groupKey(DoseState.UPCOMING, 1L, null))
	}
}
