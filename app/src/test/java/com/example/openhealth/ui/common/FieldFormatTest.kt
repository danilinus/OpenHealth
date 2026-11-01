package com.example.openhealth.ui.common

import com.example.openhealth.domain.FieldKind
import com.example.openhealth.domain.RecordField
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FieldFormatTest {
	@Test
	fun durationShowsHoursAndMinutes() {
		assertEquals("7 ч. 40 м.", formatDuration(460))
		assertEquals("8 ч.", formatDuration(480))
		assertEquals("40 м.", formatDuration(40))
		assertEquals("0 м.", formatDuration(0))
		assertEquals("0 м.", formatDuration(-5))
	}

	@Test
	fun sleepAndOtherFields() {
		val sleep = RecordField("sleepMin", "Сон", FieldKind.NUMBER, "мин")
		val weight = RecordField("weight", "Вес", FieldKind.NUMBER, "кг")
		assertEquals("7 ч. 5 м.", formatFieldValue(sleep, "425"))
		assertEquals("70.5 кг", formatFieldValue(weight, "70.50").replace(',', '.'))
		assertTrue(sleep.isDailyTotal())
		assertFalse(weight.isDailyTotal())
	}
}
