package com.example.openhealth.domain

import java.math.BigDecimal
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Данные выдуманы. */
class LabHintsTest {
	private val catalog = ReferenceCatalog(labs = listOf(CatalogLab("alb", mapOf("ru" to "Альбумин"), aliases = listOf("ALB"), unit = "г/л")))
	private val dates = mapOf("old" to LocalDate.of(2026, 1, 1), "mid" to LocalDate.of(2026, 3, 1), "now" to LocalDate.of(2026, 5, 1), "later" to LocalDate.of(2026, 7, 1))

	private fun value(panel: String, min: String?, max: String?, unit: String = "г/л", specimen: String = "", noNorm: Boolean = false) =
		LabValue(panel, panel, "Альбумин", BigDecimal("40"), unit, min?.let(::BigDecimal), max?.let(::BigDecimal), specimen = specimen, noNorm = noNorm)

	private fun hint(values: List<LabValue>, unit: String = "г/л", reference: LabReference? = null) =
		LabHints.norm("ALB", unit, LabSpecimen.UNKNOWN, "now", values, dates, catalog, reference, catalog.lab("alb"), null)

	@Test
	fun latestEarlierAnalysisWithNormWins() {
		val hint = hint(listOf(value("old", "30", "50"), value("mid", null, null), value("later", "1", "2")))!!
		assertEquals(LocalDate.of(2026, 1, 1), hint.date)
		assertEquals(BigDecimal("30") to BigDecimal("50"), hint.range.min to hint.range.max)
	}

	@Test
	fun normIsConvertedToUnit() {
		assertEquals(0, hint(listOf(value("old", "30", "50")), unit = "г/дл")!!.range.max!!.compareTo(BigDecimal("5")))
	}

	@Test
	fun profileNormWhenNoPrevious() {
		val reference = LabReference("Альбумин", "г/л", ReferenceZones(ReferenceRange(BigDecimal("35"), BigDecimal("52"))), "alb", custom = true)
		val hint = hint(listOf(value("later", "1", "2")), reference = reference)!!
		assertNull(hint.date)
		assertEquals(BigDecimal("35"), hint.range.min)
		assertNull(hint(emptyList()))
	}

	@Test
	fun noNormValueIsNotJudged() {
		val reference = LabReference("Альбумин", "г/л", ReferenceZones(ReferenceRange(BigDecimal("50"), BigDecimal("52"))), "alb", custom = true)
		assertEquals(LabFlag.NO_REFERENCE, LabZones.of(value("old", null, null, noNorm = true), reference).let { LabZones.verdict(BigDecimal("40"), "", it, emptyList()) }.flag)
	}

	@Test
	fun laboratoriesMatchTypedText() {
		fun panel(id: String, lab: String, day: Int) = LabPanel(id, LocalDate.of(2026, 1, day), "", lab)
		val panels = listOf(panel("1", "Тест-лаб", 1), panel("2", "Новый Тест", 3), panel("3", "тест-лаб ", 2), panel("4", "Другая", 4))
		assertEquals(listOf("тест-лаб", "Новый Тест"), LabHints.laboratories("тес", panels))
		assertEquals(emptyList(), LabHints.laboratories("", panels))
		assertEquals(emptyList(), LabHints.laboratories("Другая", panels))
	}
}
