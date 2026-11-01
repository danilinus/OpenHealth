package com.example.openhealth.domain

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SymptomsTest {
	@Test
	fun keysAreUnique() {
		assertEquals(Symptoms.all.size, Symptoms.all.map { it.key }.toSet().size)
	}

	@Test
	fun womenSymptomsAreOnlyForFemaleProfiles() {
		assertFalse(Symptoms.availableFor(Sex.MALE).any { it.category.femaleOnly })
		assertFalse(Symptoms.availableFor(Sex.UNSPECIFIED).any { it.key == "flow_heavy" })
		assertTrue(Symptoms.availableFor(Sex.FEMALE).any { it.key == "flow_heavy" })
	}

	@Test
	fun frequentSymptomsStartWithMostUsedThenDefaults() {
		val available = Symptoms.availableFor(Sex.MALE)
		val favorites = Symptoms.favorites(mapOf("cough" to 5, "rash" to 9, "flow_light" to 50), available, limit = 4)
		assertEquals(listOf("rash", "cough", "headache", "nausea"), favorites.map { it.key })
	}

	@Test
	fun flowDaysIgnoreDeletedAndNonFlowSymptoms() {
		val day = LocalDate.of(2026, 5, 1)
		val entries = listOf(
			SymptomEntry("1", day, "flow_medium"),
			SymptomEntry("4", day.plusDays(3), "period"),
			SymptomEntry("2", day.plusDays(1), "flow_heavy", deleted = true),
			SymptomEntry("3", day.plusDays(2), "headache"),
		)
		assertEquals(setOf(day, day.plusDays(3)), Symptoms.flowDays(entries))
	}

	@Test
	fun flowIntensityIsOneChoice() {
		assertTrue(SymptomCategory.CYCLE.exclusive)
		assertEquals(Symptoms.flowKeys, Symptoms.all.filter { it.category == SymptomCategory.CYCLE }.map { it.key }.toSet())
	}

	@Test
	fun intimacyAndLifestyleMarksAreForEveryoneAndCountable() {
		assertTrue(Symptoms.availableFor(Sex.MALE).any { it.key == "sex_protected" && it.countable })
		assertTrue(Symptoms.availableFor(Sex.UNSPECIFIED).any { it.key == "coffee" && it.countable })
		assertFalse(Symptoms.find("workout")!!.countable)
	}
}
