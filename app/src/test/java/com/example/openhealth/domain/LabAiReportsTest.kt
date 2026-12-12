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

	@Test
	fun blankLaboratoryIsNull() {
		assertNull(LabAiReports.toReport(AiLabReport(laboratory = " "), catalog).laboratory)
	}
}
