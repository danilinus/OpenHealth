package com.example.openhealth.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class LabWordNormTest {
	@Test
	fun wordsFromBlankNorm() {
		assertEquals(listOf("соломенно-жёлтый", "жёлтый"), LabQualitative.words("соломенно-жёлтый, жёлтый"))
		assertEquals(listOf("прозрачная", "слабо мутная"), LabQualitative.words("прозрачная или слабо мутная"))
		assertEquals(listOf("светло-желтый", "соломенный", "желтый"), LabQualitative.words("светло-желтый|соломенный|желтый"))
		assertEquals(listOf("прозрачная"), LabQualitative.words("прозрачная/-"))
		assertEquals(com.example.openhealth.domain.Zone.GREEN, LabZones.verdict(null, "соломенный", null, LabQualitative.words("светло-желтый|соломенный|желтый")!!).zone)
		assertNull(LabQualitative.words("4.11-5.89"))
		// «не обнаружено» — это норма «до 0», а не перечень
		assertNull(LabQualitative.words("не обнаружено"))
	}

	@Test
	fun matchingIgnoresCaseYoHyphenAndEndings() {
		val norm = listOf("соломенно-жёлтый", "жёлтый")
		assertTrue(LabQualitative.matches("Соломенно-желтая", norm))
		assertTrue(LabQualitative.matches("жёлтая", norm))
		assertFalse(LabQualitative.matches("красная", norm))
		assertFalse(LabQualitative.matches("тёмно-жёлтая", norm))
		// Слова одного вида: «отрицательно» = «не обнаружено»
		assertTrue(LabQualitative.matches("отрицательно", listOf("не обнаружено")))
		assertFalse(LabQualitative.matches("обнаружено", listOf("не обнаружено")))
	}

	@Test
	fun verdictByWordsAndNumbers() {
		val words = listOf("прозрачная")
		assertEquals(LabVerdict(Zone.GREEN, LabFlag.NORMAL), LabZones.verdict(null, "Прозрачная", null, words))
		assertEquals(LabVerdict(Zone.RED, LabFlag.OUTSIDE), LabZones.verdict(null, "мутная", null, words))
		assertEquals(LabVerdict(null, LabFlag.NO_REFERENCE), LabZones.verdict(null, "мутная", null, emptyList()))
		val zones = ReferenceZones(ReferenceRange(BigDecimal("3"), BigDecimal("6")))
		assertEquals(LabFlag.ABOVE, LabZones.verdict(BigDecimal("7"), "", zones, emptyList()).flag)
		assertEquals(LabVerdict(Zone.GREEN, LabFlag.NORMAL), LabZones.verdict(BigDecimal("4"), "", zones, emptyList()))
	}

	@Test
	fun normVariantsOnePerLine() {
		assertEquals(
			listOf("Взрослые: до 21", "Дети: >1месяца: до 17"),
			LabReferenceText.variants("Взрослые: до 21 Дети: >1месяца: до 17"),
		)
		assertEquals(
			listOf("взрослые < 60 лет 4.1-5.9", "60-90 лет 4.5-6.4"),
			LabReferenceText.variants("взрослые < 60 лет 4.1-5.9; 60-90 лет 4.5-6.4"),
		)
		assertEquals(
			listOf("<5,2", "желательный уровень 5,2-6,2", "пограничный уровень >6,2"),
			LabReferenceText.variants("<5,2 желательный уровень 5,2-6,2 пограничный уровень >6,2"),
		)
		// Подпись строкой выше остаётся с числами
		assertEquals(
			listOf("<5,17", "желательный уровень 5,17-6,18"),
			LabReferenceText.variants("<5,17\nжелательный уровень\n5,17-6,18"),
		)
		// При «;» перевод строки — перенос в ячейке, подпись остаётся при своём числе
		assertEquals(
			listOf("<2,59 оптимальный", "2,59-3,34 выше оптимального", "3,37-4,12 пограничный", "≥4,92 очень высокий"),
			LabReferenceText.variants("<2,59 оптимальный; 2,59-3,34\nвыше оптимального; 3,37-4,12\nпограничный; ≥4,92\nочень высокий"),
		)
	}
}
