package com.example.openhealth.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal

/** Шкала уровней в норме бланка: первый уровень — норма, следующие — зоны от жёлтой к красной. */
class LabLevelsTest {
	private fun r(min: String?, max: String?) = ReferenceRange(min?.let(::BigDecimal), max?.let(::BigDecimal))

	@Test
	fun riskLevelsBecomeZones() {
		val zones = LabReferenceText.levels(
			listOf(
				"Уровни с учетом риска развития коронарной болезни сердца: <2.59 - оптимальный",
				"2.59-3.34 - выше оптимального",
				"3.37-4.12 - пограничный средний",
				"4.14-4.89 - высокий",
				"≥4.92 - очень высокий",
			),
		)!!
		assertEquals(r(null, "2.59"), zones.green)
		assertEquals(listOf(r(null, "3.34"), r(null, "4.12"), r(null, "4.89")), zones.outer)
		assertEquals(Zone(1, 3), zones.zone(BigDecimal("3.2")))
		assertEquals(Zone(4, 3), zones.zone(BigDecimal("5.1")))
	}

	@Test
	fun labelsAfterNumbersAndCommas() {
		val zones = LabReferenceText.levels(listOf("<5,17 желательный уровень", "5,17-6,18 пограничный уровень", ">6,2 высокий"))!!
		assertEquals(r(null, "5.17"), zones.green)
		assertEquals(listOf(r(null, "6.18")), zones.outer)
	}

	@Test
	fun downwardScale() {
		val zones = LabReferenceText.levels(listOf(">1.55 низкий риск; 1.0-1.55 средний; <1.0 высокий риск"))!!
		assertEquals(r("1.55", null), zones.green)
		assertEquals(listOf(r("1.0", null)), zones.outer)
		assertEquals(Zone(2, 1), zones.zone(BigDecimal("0.8")))
	}

	@Test
	fun groupsAndSingleNormsAreNotScales() {
		assertNull(LabReferenceText.levels(listOf("Мужчины: 62 - 106; Женщины: 44 - 80; Дети: 27 - 62")))
		assertNull(LabReferenceText.levels(listOf("взрослые < 60 лет 4.11-5.89; 60-90 лет 4.56-6.38; > 90 лет 4.16-6.72")))
		assertNull(LabReferenceText.levels(listOf("3,9 - 6,1")))
		assertNull(LabReferenceText.levels(listOf("<5,2", "5,2-6,2")))
		// Разрывы между уровнями — не шкала
		assertNull(LabReferenceText.levels(listOf("<2", "4-5", ">7")))
	}
}
