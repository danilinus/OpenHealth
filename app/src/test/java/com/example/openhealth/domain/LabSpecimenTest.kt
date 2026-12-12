package com.example.openhealth.domain

import kotlin.test.Test
import kotlin.test.assertEquals

class LabSpecimenTest {
	@Test
	fun nameWinsOverSection() {
		assertEquals(LabSpecimen.URINE, LabSpecimen.detect("Глюкоза мочи", "Биохимия крови"))
		assertEquals(LabSpecimen.SERUM, LabSpecimen.detect("Глюкоза (сыворотка)"))
		assertEquals(LabSpecimen.BLOOD, LabSpecimen.detect("Лейкоциты (WBC)", "Общий анализ крови (ОАК)"))
		assertEquals(LabSpecimen.URINE, LabSpecimen.detect("Эритроциты", "Общий анализ мочи (микроскопия осадка)"))
	}

	@Test
	fun similarWordsAreNotSpecimens() {
		assertEquals(LabSpecimen.UNKNOWN, LabSpecimen.detect("Мочевина"))
		assertEquals(LabSpecimen.UNKNOWN, LabSpecimen.detect("Кальций общий"))
		assertEquals(LabSpecimen.UNKNOWN, LabSpecimen.detect("Калий"))
	}

	@Test
	fun codeRoundTrip() {
		LabSpecimen.entries.forEach { assertEquals(it, LabSpecimen.of(it.code)) }
		assertEquals(LabSpecimen.UNKNOWN, LabSpecimen.of("что-то"))
	}
}
