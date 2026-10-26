package com.example.openhealth.domain

import com.example.openhealth.ui.profile.DoseLogic
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DoseUnitOptionsTest {
	@Test
	fun tabletsCapsulesAndLozengesHaveNoChoice() {
		assertEquals(listOf(DoseUnit.TABLET), DoseUnitOptions.options(MedicationForm.TABLET, DoseUnit.TABLET))
		assertEquals(listOf(DoseUnit.CAPSULE), DoseUnitOptions.options(MedicationForm.CAPSULE, DoseUnit.CAPSULE))
		assertEquals(listOf(DoseUnit.PIECE), DoseUnitOptions.options(MedicationForm.LOZENGE, DoseUnit.PIECE))
	}

	@Test
	fun serumOffersDropsAndApplication() {
		assertEquals(listOf(DoseUnit.DROP, DoseUnit.APPLICATION), DoseUnitOptions.options(MedicationForm.SERUM, DoseUnit.DROP))
	}

	@Test
	fun ointmentHasOnlyApplication() {
		assertEquals(listOf(DoseUnit.APPLICATION), DoseUnitOptions.options(MedicationForm.OINTMENT, DoseUnit.APPLICATION))
	}

	@Test
	fun applicationDoseDoesNotSpendDropStock() {
		val medication = Medication(
			id = "m1", name = "[test] Сыворотка", form = MedicationForm.SERUM, unit = DoseUnit.DROP,
			stockAmount = BigDecimal("10"), stockUnit = DoseUnit.DROP,
		)
		val schedule = Schedule(
			id = "s1", medicationId = "m1", dosage = BigDecimal("1"), dosageUnit = DoseUnit.APPLICATION,
			times = listOf(LocalTime.of(9, 0)), periodType = PeriodType.DAILY, startDate = LocalDate.of(2026, 1, 1),
		)
		val taken = DoseEvent(id = "e1", medicationId = "m1", scheduleId = "s1", plannedAt = 0, takenAt = 0, dosage = BigDecimal("1"))
		assertEquals(BigDecimal("10"), DoseLogic.stockAfter(medication, null, taken, listOf(schedule)).stockAmount)
		assertEquals(BigDecimal("9"), DoseLogic.stockAfter(medication, null, taken, listOf(schedule.copy(dosageUnit = DoseUnit.DROP))).stockAmount)
		assertTrue(StockCalculator.dailyUsage(listOf(schedule), DoseUnit.DROP).signum() == 0)
	}
}
