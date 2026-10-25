package com.example.openhealth.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BuiltinRecordTypesTest {
	private val types = run {
		var n = 0
		BuiltinRecordTypes.create(newId = { "id${++n}" }, now = 42L)
	}

	@Test
	fun createsAllBuiltinKindsInOrder() {
		assertEquals(BuiltinRecordType.entries, types.map { it.builtinKey })
		assertEquals(listOf(0, 1, 2, 3, 4), types.map { it.sortOrder })
		assertEquals(listOf("id1", "id2", "id3", "id4", "id5"), types.map { it.id })
		assertTrue(types.all { it.createdAt == 42L && it.updatedAt == 42L && !it.deleted })
	}

	@Test
	fun weightIsRequiredAndBloodPressureHasOptionalPulse() {
		val weight = types.first { it.builtinKey == BuiltinRecordType.WEIGHT }
		assertTrue(weight.fields.single().required)
		val pressure = types.first { it.builtinKey == BuiltinRecordType.BLOOD_PRESSURE }
		assertEquals(listOf("systolic", "diastolic", "pulse"), pressure.fields.map { it.key })
		assertEquals(listOf(true, true, false), pressure.fields.map { it.required })
	}
}
