package com.example.openhealth.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BuiltinRecordTypesTest {
	@Test
	fun templatesCoverAllBuiltinKindsInOrder() {
		assertEquals(BuiltinRecordType.entries, BuiltinRecordTypes.templates.map { it.key })
		assertEquals(listOf(0, 1, 2, 3, 4, 5, 6, 7, 8), BuiltinRecordTypes.templates.map { it.sortOrder })
	}

	@Test
	fun weightIsRequiredAndBloodPressureHasOptionalPulse() {
		val weight = BuiltinRecordTypes.template(BuiltinRecordType.WEIGHT)
		assertTrue(weight.fields.single().required)
		val pressure = BuiltinRecordTypes.template(BuiltinRecordType.BLOOD_PRESSURE)
		assertEquals(listOf("systolic", "diastolic", "pulse"), pressure.fields.map { it.key })
		assertEquals(listOf(true, true, false), pressure.fields.map { it.required })
	}

	@Test
	fun instantiatedTypeIsActiveWithActivationTime() {
		val type = BuiltinRecordTypes.instantiate(BuiltinRecordTypes.template(BuiltinRecordType.PULSE), "id1", now = 42L)
		assertEquals("id1", type.id)
		assertEquals(BuiltinRecordType.PULSE, type.builtinKey)
		assertTrue(type.active)
		assertEquals(42L, type.activatedAt)
		assertEquals(42L, type.createdAt)
		assertFalse(type.reminder.enabled)
	}

	@Test
	fun medicationIntakeTemplateExists() {
		val template = BuiltinRecordTypes.template(BuiltinRecordType.MEDICATION_INTAKE)
		assertEquals("medication", template.iconKey)
		assertTrue(template.fields.first { it.key == "medication" }.required)
	}

	@Test
	fun defaultsAreTheFiveCoreTypes() {
		val keys = BuiltinRecordTypes.defaults.map { it.key }
		assertEquals(
			listOf(BuiltinRecordType.WEIGHT, BuiltinRecordType.BLOOD_PRESSURE, BuiltinRecordType.PULSE, BuiltinRecordType.MOOD, BuiltinRecordType.EXERCISE),
			keys,
		)
	}

	@Test
	fun optionalMeasurementsHaveRequiredNumericField() {
		for (key in listOf(BuiltinRecordType.TEMPERATURE, BuiltinRecordType.GLUCOSE, BuiltinRecordType.SATURATION)) {
			val field = BuiltinRecordTypes.template(key).fields.single()
			assertEquals(FieldKind.NUMBER, field.kind)
			assertTrue(field.required)
		}
	}
}
