package com.example.openhealth.domain

import java.math.BigDecimal
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Бланк — выдуманный. */
class LabAiReportsTest {
	private val catalog = ReferenceCatalog(
		labs = listOf(
			CatalogLab("HGB", mapOf("ru" to "Гемоглобин"), aliases = listOf("HGB"), unit = "г/л"),
			CatalogLab("CRP", mapOf("ru" to "С-реактивный белок"), aliases = listOf("СРБ", "CRP"), unit = "мг/л"),
		),
	)

	private val rows = listOf(
		LabTableRow("Гемоглобин (HGB)", "128", "г/л", listOf("Мужчины: 130 - 170", "Женщины: 120 - 150"), ""),
		LabTableRow("СРБ", "< 0,5", "мг/л", listOf("0 - 5"), ""),
		LabTableRow("Гемоглобин (HGB)", "129", "г/л", listOf("120 - 150"), ""),
		LabTableRow("Подпись врача", "", "", emptyList(), ""),
	)

	@Test
	fun rowsBecomeValuesLinkedToCatalog() {
		val report = LabAiReports.toReport(AiLabReport(LocalDate.of(2026, 1, 5), "  Лаборатория  ", Sex.FEMALE, BigDecimal("30"), rows), catalog)
		assertEquals(LocalDate.of(2026, 1, 5), report.date)
		assertEquals("Лаборатория", report.laboratory)
		assertEquals(2, report.values.size)
		val hgb = report.values[0]
		assertEquals("HGB", hgb.catalogCode)
		assertEquals(BigDecimal("128"), hgb.value)
		assertEquals(BigDecimal("120") to BigDecimal("150"), hgb.refMin to hgb.refMax)
		val crp = report.values[1]
		assertEquals("CRP", crp.catalogCode)
		assertEquals(LabComparator.LESS, crp.comparator)
		assertEquals(BigDecimal("0.5"), crp.value)
	}

	@Test
	fun profileSexUsedWhenReportHasNone() {
		val male = LabAiReports.toReport(AiLabReport(rows = rows.take(1)), catalog, profileSex = Sex.MALE)
		assertEquals(BigDecimal("130"), male.values.single().refMin)
		val fromReport = LabAiReports.toReport(AiLabReport(sex = Sex.FEMALE, rows = rows.take(1)), catalog, profileSex = Sex.MALE)
		assertEquals(BigDecimal("120"), fromReport.values.single().refMin)
	}

	/** Бланк с парами «%» и абсолютных чисел: единица — в колонке нормы или её нет вовсе. Числа выдуманы. */
	private val full = com.example.openhealth.data.CatalogCodec.decode(java.io.File("../catalog/references.json").readText())!!

	private fun codes(vararg rows: LabTableRow) = LabAiReports.toReport(AiLabReport(rows = rows.toList()), full)

	@Test
	fun percentAndAbsoluteBothKeptWhenUnitIsInReference() {
		fun row(name: String, result: String, ref: String, unit: String = "") = LabTableRow(name, result, unit, listOf(ref), "Лейкоцитарная формула")
		val report = codes(
			row("PCT", "0,2", "0,1-0,4 %"),
			row("Базофилы%", "0,5", "0-1 %"), row("Базофилы", "0,03", "0-0,1 10^9 л"),
			row("Лимфоциты%", "30", "20-40 %"), row("Лимфоциты", "2,1", "1-4 10^9\nл"),
			// Опечатка бланка: знак «%» и единица переставлены — верить единице
			row("Моноциты%", "0,45", "0,1-0,8 10^9 л"), row("Моноциты", "7", "2-10 %"),
			row("Незрелые гранулоциты%", "0,1", "0-0,5 %"), row("Незрелые гранулоциты", "0,02", "0-0,05 10^9 л"),
			row("Лейкоциты", "7", "4-10", unit = "10^9 л"), row("СОЭ (по Вестергрену)", "5", "1-20 мм/ч"),
			row("Тромбоциты (импеданс.)", "222", "150-400 10^9 л"), row("Эритроциты", "4,7", "4-5 10^12 л"),
		)
		assertEquals(
			listOf("pct", "baso_pct", "baso_abs", "lymph_pct", "lymph_abs", "mono_abs", "mono_pct", "ig_pct", "ig_abs", "wbc", "esr", "plt", "rbc"),
			report.values.map { it.catalogCode },
		)
		assertEquals(emptyList(), report.skipped)
		val lymph = report.values[4]
		assertEquals("×10⁹/л", lymph.unit)
		assertEquals(BigDecimal("1") to BigDecimal("4"), lymph.refMin to lymph.refMax)
	}

	@Test
	fun pairWithoutUnitsIsSplitByPercentSign() {
		val report = codes(
			LabTableRow("Лимфоциты", "2,1", "", emptyList(), ""), LabTableRow("Лимфоциты, %", "30", "", emptyList(), ""),
		)
		assertEquals(listOf("lymph_abs", "lymph_pct"), report.values.map { it.catalogCode })
	}

	@Test
	fun conflictingRepeatIsShownNotLost() {
		val report = LabAiReports.toReport(AiLabReport(rows = rows + rows[0]), catalog)
		assertEquals(2, report.values.size)
		assertEquals(1, report.skipped.size)
		assertEquals(true, report.skipped.single().text.contains("129"))
	}

	@Test
	fun blankLaboratoryIsNull() {
		assertNull(LabAiReports.toReport(AiLabReport(laboratory = " "), catalog).laboratory)
	}
}
