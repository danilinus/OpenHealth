package com.example.openhealth.domain

import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Бланк — выдуманный, в духе общего анализа мочи: тест-полоска и микроскопия осадка. */
class LabQualitativeTest {
	private val catalog = ReferenceCatalog(
		labs = listOf(
			CatalogLab("urine_rbc", mapOf("ru" to "Эритроциты в моче"), aliases = listOf("Эритроциты (моча)"), unit = "/мкл", specimen = LabSpecimen.URINE),
			CatalogLab("urine_rbc_strip", mapOf("ru" to "Эритроциты в моче (тест-полоска)"), aliases = listOf("Эритроциты (тест-полоска)"), unit = "/мкл", specimen = LabSpecimen.URINE),
			CatalogLab("urine_wbc", mapOf("ru" to "Лейкоциты в моче"), aliases = listOf("Лейкоциты (моча)"), unit = "/мкл", specimen = LabSpecimen.URINE),
			CatalogLab("urine_le", mapOf("ru" to "Лейкоцитарная эстераза"), aliases = listOf("Лейкоциты в моче (тест-полоска)"), unit = "/мкл", specimen = LabSpecimen.URINE),
		),
	)
	private val chemistry = "Общий анализ мочи (физико-химические свойства)"
	private val sediment = "Общий анализ мочи (микроскопия осадка)"

	private fun row(name: String, result: String, unit: String, ref: String, section: String) =
		LabReportParser.fromRow(LabTableRow(name, result, unit, listOf(ref).filter { it.isNotEmpty() }, section), catalog)!!

	@Test
	fun phrasesMeanZeroTraceOrPositive() {
		assertEquals(LabQualitative.Kind.NEGATIVE, LabQualitative.of("не обнаружены"))
		assertEquals(LabQualitative.Kind.NEGATIVE, LabQualitative.of("Отрицательно."))
		assertEquals(LabQualitative.Kind.NEGATIVE, LabQualitative.of("отсутствуют"))
		assertEquals(LabQualitative.Kind.TRACE, LabQualitative.of("следы"))
		assertEquals(LabQualitative.Kind.TRACE, LabQualitative.of("+-"))
		assertEquals(LabQualitative.Kind.POSITIVE, LabQualitative.of("2+"))
		assertEquals(LabQualitative.Kind.POSITIVE, LabQualitative.of("обнаружено"))
		assertNull(LabQualitative.of("соломенный"))
	}

	@Test
	fun zoneValueOfWords() {
		assertEquals(BigDecimal.ZERO, LabQualitative.zoneValue(null, "не обнаружено", BigDecimal.ZERO))
		assertEquals(BigDecimal.ONE, LabQualitative.zoneValue(null, "обнаружено", BigDecimal.ZERO))
		assertNull(LabQualitative.zoneValue(null, "обнаружено", BigDecimal("23")))
		assertEquals(BigDecimal("0.03"), LabQualitative.zoneValue(null, "0,03/+-", BigDecimal.ZERO))
		assertEquals(LabFlag.ABOVE, LabTrends.flag(LabQualitative.zoneValue(null, "следы", BigDecimal.ZERO)!!, null, BigDecimal.ZERO))
		assertEquals(LabFlag.NORMAL, LabTrends.flag(LabQualitative.zoneValue(null, "не обнаружено", BigDecimal.ZERO)!!, null, BigDecimal.ZERO))
	}

	@Test
	fun negativeNormIsUpToZero() {
		assertEquals(LabRange(null, BigDecimal.ZERO), LabReferenceText.range("не обнаружены"))
		assertEquals(LabRange(null, BigDecimal.ZERO), LabReferenceText.choose(listOf("отрицательно")))
	}

	@Test
	fun traceSignAfterNumber() {
		val v = row("Гемоглобин в моче", "0,05/+-", "мг/дл", "не обнаружен", chemistry)
		assertEquals(BigDecimal("0.05"), v.value)
		assertEquals(LabComparator.TRACE, v.comparator)
		assertEquals(BigDecimal.ZERO, v.refMax)
		assertEquals(LabComparator.TRACE, LabComparator.of("+-"))
	}

	@Test
	fun traceSignInParentheses() {
		val v = row("Эритроциты", "20(+-)", "Ед/мкл", "не обнаружены", chemistry)
		assertEquals(BigDecimal("20"), v.value)
		assertEquals(LabComparator.TRACE, v.comparator)
		// Сохранённое раньше текстом — тоже число со знаком «±»
		assertEquals(BigDecimal("20"), LabQualitative.traceNumber("20 (±)"))
		assertEquals(BigDecimal("20"), LabQualitative.traceNumber("20(+-)"))
	}

	@Test
	fun wordResultGetsNormUpToZero() {
		val v = row("Белок мочи", "не обнаружен", "мг/дл", "не обнаружен", chemistry)
		assertNull(v.value)
		assertEquals("не обнаружен", v.text)
		assertEquals(BigDecimal.ZERO, v.refMax)
	}

	@Test
	fun normWrittenIntoUnitCell() {
		val v = row("Бактерии", "120", "Ед/мкл <400", "", sediment)
		assertEquals("Ед/мкл", v.unit)
		assertEquals(BigDecimal("400"), v.refMax)
		assertEquals("Ед/мкл", LabUnits.find("ед/мкл")!!.symbol)
		assertEquals(BigDecimal("5"), LabUnits.convert(BigDecimal("5"), "Ед/мкл", "/мкл"))
	}

	@Test
	fun stripAndSedimentAreDifferentParameters() {
		val strip = row("Эритроциты в моче", "10/+-", "мг/дл", "не обнаружены", chemistry)
		val counted = row("Эритроциты", "30.1", "ед/мкл", "< 25", sediment)
		assertEquals("urine_rbc_strip", strip.catalogCode)
		assertEquals("urine_rbc", counted.catalogCode)
		assertEquals(BigDecimal("25"), counted.refMax)
		assertEquals("urine_le", row("Лейкоциты в моче", "не обнаружены", "мг/дл", "не обнаружены", chemistry).catalogCode)
		assertEquals("urine_wbc", row("Лейкоциты", "2", "ед/мкл", "<25", sediment).catalogCode)
		val report = LabAiReports.toReport(
			AiLabReport(rows = listOf(
				LabTableRow("Эритроциты в моче", "10/+-", "мг/дл", listOf("не обнаружены"), chemistry),
				LabTableRow("Эритроциты", "30.1", "ед/мкл", listOf("< 25"), sediment),
			)),
			catalog,
		)
		assertEquals(2, report.values.size)
	}
}
