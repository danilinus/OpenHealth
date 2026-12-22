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

	/** Бланк мочи без слова «моча» в строках: материал — от заголовка. Числа выдуманы. */
	private val urine = listOf(
		"Гиалиновые цилиндры" to ("0,5" to "менее 2 /\nмкл"), "Лейкоциты" to ("2" to "менее 9 кл/\nмкл"), "Слизь" to ("1" to "менее 7"),
		"Эпит.клетки плоские" to ("0,2" to "менее 2 кл/мкл"), "Эпителий переходный" to ("0,2" to "менее 1 кл/мкл"), "Эритроциты (кол)" to ("3" to "менее 8 кл/мкл"),
		"Мутность" to ("CLEAR" to "CLEAR"), "Относительная плотность" to ("1020" to "1010-1025"), "Реакция" to ("6" to ""), "Цвет" to ("Yellow" to ""),
		"Альбумин" to ("0,02" to "0-0,05 г/л"), "Белок" to ("отрицательный" to "0-0,1 г/л"), "Билирубин" to ("отрицательный" to "0-8 мкмоль/\nл"),
		"Глюкоза" to ("отрицательный" to "0-2 ммоль/л"), "Креатинин" to ("1" to "0-2 г/л"), "Кровь" to ("отрицательный" to ""), "Нитриты" to ("отрицательный" to ""), "Уробилиноген" to ("отрицательный" to "0-30 мкмоль/л"),
	).map { (name, r) -> LabTableRow(name, r.first, "", listOf(r.second).filter { it.isNotEmpty() }, if (name in setOf("Альбумин", "Белок")) "Химич. исслед." else "", LabSpecimen.URINE) }

	@Test
	fun urineReportDoesNotMixWithBlood() {
		val blood = LabTableRow("Альбумин, г/л", "44", "", listOf("34-50 г/л"), "", LabSpecimen.BLOOD)
		val glucose = LabTableRow("Глюкоза, моль/л", "5", "моль/л", listOf("4-6 ммоль/\nл"), "")
		val report = codes(*(urine + blood + glucose).toTypedArray())
		assertEquals(emptyList(), report.skipped)
		assertEquals(urine.size + 2, report.values.size)
		val byCode = report.values.associateBy { it.catalogCode }
		assertEquals(BigDecimal("0.02"), byCode.getValue("urine_albumin").value)
		assertEquals(BigDecimal("44"), byCode.getValue("albumin").value)
		assertEquals("ммоль/л", byCode.getValue("glucose").unit)
		listOf("urine_creatinine", "urine_rbc", "urine_hemoglobin", "urine_glucose", "urine_protein", "urine_bilirubin", "urine_color", "urine_clarity", "urine_ph", "urine_sg", "urine_epith_sq", "urine_epith_trans", "urine_casts_hyaline")
			.forEach { assertEquals(true, it in byCode, it) }
		assertEquals(true, report.values.dropLast(2).all { it.specimen == LabSpecimen.URINE })
		assertEquals(true, report.values.dropLast(2).all { v -> v.catalogCode == null || full.lab(v.catalogCode)!!.specimen == LabSpecimen.URINE })
	}

	@Test
	fun documentTitleGivesMaterial() {
		assertEquals(LabSpecimen.URINE, LabSpecimen.ofDocument(listOf("Лаборатория", "Анализ мочи общий", "Лейкоциты 5")))
		assertEquals(LabSpecimen.UNKNOWN, LabSpecimen.ofDocument(listOf("Общий анализ мочи", "Общий анализ крови")))
		assertEquals(LabSpecimen.UNKNOWN, LabSpecimen.ofDocument(listOf("Биохимическое исследование", "Мочевина 5")))
	}

	@Test
	fun blankLaboratoryIsNull() {
		assertNull(LabAiReports.toReport(AiLabReport(laboratory = " "), catalog).laboratory)
	}
}
