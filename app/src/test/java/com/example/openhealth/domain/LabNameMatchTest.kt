package com.example.openhealth.domain

import com.example.openhealth.data.CatalogCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LabNameMatchTest {
	private val catalog = CatalogCodec.decode(File("../catalog/references.json").readText())!!

	private fun pick(name: String, unit: String, specimen: LabSpecimen = LabSpecimen.BLOOD, text: Boolean = false) =
		LabNameMatch.pick(listOf(name), catalog, specimen, unit, text)?.code

	@Test
	fun abbreviationInParensWinsByUnit() {
		assertEquals("lymph_abs", pick("Лимфоциты (LYMPH)", "×10⁹/л"))
		assertEquals("mono_abs", pick("Моноциты (MONO)", "×10⁹/л"))
		assertEquals("eos_abs", pick("Эозинофилы (EO)", "×10⁹/л"))
		assertEquals("baso_abs", pick("Базофилы (BASO)", "×10⁹/л"))
		assertEquals("lymph_pct", pick("Лимфоциты (LYMPH%)", "%"))
	}

	@Test
	fun spaceBeforePercentIsIgnored() {
		assertEquals("neut_pct", pick("Нейтрофильные гранулоциты (NEUT %)", "%"))
		assertEquals("neut_abs", pick("Нейтрофильные гранулоциты (NEUT)", "×10⁹/л"))
	}

	@Test
	fun bareNameFindsVariantByUnit() {
		assertEquals("lymph_abs", pick("Лимфоциты", "×10⁹/л"))
		assertEquals("lymph_pct", pick("Лимфоциты", "%"))
	}

	@Test
	fun textResultIgnoresUnit() {
		assertEquals("urine_glucose", pick("Глюкоза мочи", "мг/дл", LabSpecimen.URINE, text = true))
		assertEquals("urine_ketones", LabNameMatch.pick(listOf("Кетоновые тела (моча)", "Кетоновые тела"), catalog, LabSpecimen.URINE, "мг/дл", true)?.code)
	}

	@Test
	fun bloodNameDoesNotTakeUrineParameter() {
		assertEquals("glucose", pick("Глюкоза", "ммоль/л"))
	}

	@Test
	fun unknownNameSuggestsClosest() {
		assertNull(pick("Лимфоцитики крови", "×10⁹/л"))
		val similar = LabNameMatch.suggest("Лимфоцитики крови", "×10⁹/л", LabSpecimen.BLOOD, catalog).map { it.code }
		assertTrue(similar.toString(), "lymph_abs" in similar.take(2))
	}
}
