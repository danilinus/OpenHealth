package com.example.openhealth.domain

import java.math.BigDecimal
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Строки — выдуманные, в духе типичных бланков: ячейки таблицы или сплошной текст. */
class LabReportParserTest {
	private val catalog = ReferenceCatalog(
		labs = listOf(
			CatalogLab("HGB", mapOf("ru" to "Гемоглобин", "en" to "Hemoglobin"), aliases = listOf("HGB"), unit = "г/л"),
			CatalogLab("WBC", mapOf("ru" to "Лейкоциты"), aliases = listOf("WBC"), unit = "×10⁹/л"),
			CatalogLab("ESR", mapOf("ru" to "СОЭ"), aliases = listOf("ESR"), unit = "мм/ч"),
		),
	)

	private fun line(vararg cells: String) = LabReportParser.parseLine(cells.toList(), catalog)

	@Test
	fun tableCellsGiveNameValueUnitAndRange() {
		val v = line("Гемоглобин (HGB)", "128", "г/л", "130 - 160")!!
		assertEquals("Гемоглобин", v.name)
		assertEquals("HGB", v.catalogCode)
		assertEquals(BigDecimal("128"), v.value)
		assertEquals("г/л", v.unit)
		assertEquals(BigDecimal("130"), v.refMin)
		assertEquals(BigDecimal("160"), v.refMax)
	}

	@Test
	fun commaDecimalsDashesFlagsAndUnitSpellings() {
		val esr = line("СОЭ", "18 ↑", "мм/ч", "2–15")!!
		assertEquals(BigDecimal("18"), esr.value)
		assertEquals(BigDecimal("2") to BigDecimal("15"), esr.refMin to esr.refMax)
		val glucose = line("Глюкоза", "5,2", "ммоль/л", "3,9 – 6,1")!!
		assertEquals(BigDecimal("5.2"), glucose.value)
		assertEquals(BigDecimal("3.9"), glucose.refMin)
		val wbc = line("Лейкоциты", "6.1", "10*9/л", "4.0 - 9.0")!!
		assertEquals("×10⁹/л", wbc.unit)
		assertEquals("Лейкоциты", wbc.name)
	}

	@Test
	fun oneSidedRanges() {
		val chol = line("Холестерин общий", "5.6", "ммоль/л", "< 5,2")!!
		assertNull(chol.refMin)
		assertEquals(BigDecimal("5.2"), chol.refMax)
		val gfr = line("СКФ", "95", "мл/мин/1,73м²", "> 90")!!
		assertEquals(BigDecimal("90"), gfr.refMin)
		assertNull(gfr.refMax)
		val crp = line("С-реактивный белок", "<0,5", "мг/л", "до 5")!!
		assertEquals(BigDecimal("0.5"), crp.value)
		assertTrue(crp.approximate)
		assertEquals(LabComparator.LESS, crp.comparator)
		assertEquals(BigDecimal("5"), crp.refMax)
		// Норма с пояснением в той же ячейке
		val creat = line("Креатинин", "88", "мкмоль/л", "Мужчины: 62 - 106")!!
		assertEquals(BigDecimal("62") to BigDecimal("106"), creat.refMin to creat.refMax)
		assertEquals("мкмоль/л", creat.unit)
	}

	@Test
	fun plainTextLineWithoutCells() {
		val v = line("Лейкоциты (WBC) 6.1 10^9/л 4.0 - 9.0")!!
		assertEquals("Лейкоциты", v.name)
		assertEquals(BigDecimal("6.1"), v.value)
		assertEquals("×10⁹/л", v.unit)
		// Число в названии не принимается за результат
		val ca = line("CA 19-9 12,5 Ед/мл 0-37")!!
		assertEquals("CA 19-9", ca.name)
		assertEquals(BigDecimal("12.5"), ca.value)
		assertEquals("Ед/мл", ca.unit)
		assertEquals(BigDecimal("37"), ca.refMax)
		val b12 = line("Витамин B12 350 пг/мл 187 - 883")!!
		assertEquals("Витамин B12", b12.name)
		assertEquals(BigDecimal("350"), b12.value)
	}

	@Test
	fun skipsHeadersFootersDatesAndQualitativeResults() {
		assertNull(line("Дата рождения: 01.01.1980"))
		assertNull(line("Стр. 1 из 2"))
		assertNull(line("Женщины:", "120 - 150"))
		assertNull(line("Тел. 8 800 000 00 00"))
		// Результат словом — значение с текстом, а не число
		val hbs = line("HBsAg", "отрицательно")!!
		assertNull(hbs.value)
		assertEquals("отрицательно", hbs.text)
		assertEquals("1+", line("Кетоны", "1+")!!.text)
		// Слово дальше в строке — норма, не результат
		assertEquals(BigDecimal("5.4"), line("Глюкоза", "5,4", "ммоль/л", "отрицательно")?.value)
		assertNull(line("Пол", "1"))
		assertNull(line("Исследование", "Результат", "Единицы", "Референсные значения"))
		// «пол» внутри слова — не шапка
		val apo = LabReportParser.parseLine(listOf("Аполипопротеин A1", "1,45", "г/л", "1,08 - 2,25"))!!
		assertEquals(BigDecimal("1.45"), apo.value)
	}

	@Test
	fun reportFindsSamplingDateLaboratoryAndDropsRepeats() {
		val report = LabReportParser.parse(
			listOf(
				listOf("Тест-лаборатория «Пример»", "ООО Инвитро"),
				listOf("Дата рождения: 01.01.1980"),
				listOf("Дата взятия биоматериала: 04.12.2026 08:15"),
				listOf("Гемоглобин", "128", "г/л", "130 - 160"),
				listOf("СОЭ", "18", "мм/ч", "2 - 15"),
				listOf("Гемоглобин", "128", "г/л", "130 - 160"),
			),
			catalog,
		)
		assertEquals(LocalDate.of(2026, 12, 4), report.date)
		assertEquals("Инвитро", report.laboratory)
		assertEquals(listOf("Гемоглобин", "СОЭ"), report.values.map { it.name })
	}

	@Test
	fun unparsedValueLikeLinesAreKept() {
		val report = LabReportParser.parse(
			listOf(
				listOf("Дата взятия биоматериала: 04.12.2026"),
				listOf("Гемоглобин", "128", "г/л", "130 - 160"),
				listOf("Фиктивный показатель 12 штук на поле зрения много"),
				listOf("Без чисел вовсе"),
			),
			catalog,
		)
		assertEquals(listOf("Гемоглобин"), report.values.map { it.name })
		assertEquals(listOf("Фиктивный показатель 12 штук на поле зрения много"), report.skipped.map { it.text })
		assertEquals("Фиктивный показатель", report.skipped.single().name)
	}

	@Test
	fun noDateWithoutSamplingKeyword() {
		assertNull(LabReportParser.findDate(listOf("Дата рождения: 01.01.1980", "Распечатано 05.12.2026")))
		assertEquals(LocalDate.of(2026, 12, 3), LabReportParser.findDate(listOf("Дата регистрации заказа 03.12.2026")))
	}

	@Test
	fun patientSexAndAgeFromHeader() {
		val labeled = LabReportParser.findPatient(listOf(listOf("Пол:", "Жен"), listOf("Возраст:", "41 год")), null)
		assertEquals(LabPatient(Sex.FEMALE, BigDecimal("41.00")), labeled)
		val cells = LabReportParser.findPatient(listOf(listOf("Мужской", "02.03.1990", "34 года 5 месяцев")), null)
		assertEquals(Sex.MALE, cells.sex)
		assertEquals(BigDecimal("34.41"), cells.ageYears)
		// Без возраста — по дате рождения рядом с полом на дату бланка
		val birth = LabReportParser.findPatient(listOf(listOf("Мужской", "02.03.1990")), LocalDate.of(2025, 3, 1))
		assertEquals(BigDecimal(34), birth.ageYears)
	}

	@Test
	fun cultureWithoutGrowthIsTextResult() {
		val v = LabReportParser.parseLine(listOf("1 Посев мочи роста не дал"))!!
		assertEquals("Посев мочи", v.name)
		assertEquals("роста не дал", v.text)
		assertEquals(LabSpecimen.URINE, v.specimen)
	}

	@Test
	fun laboratoryFromQuotedNameWhenNotKnownChain() {
		assertEquals("Лаборатория Пример", LabReportParser.findLaboratory(listOf("ООО «Лаборатория Пример»", "г. Город")))
	}

	@Test
	fun catalogLinkNeedsCompatibleUnit() {
		val percent = ReferenceCatalog(labs = listOf(CatalogLab("lymph_pct", mapOf("ru" to "Лимфоциты, %"), aliases = listOf("LYMPH"), unit = "%")))
		assertEquals("lymph_pct", LabReportParser.parseLine(listOf("Лимфоциты (LYMPH)", "35", "%", "20 - 40"), percent)!!.catalogCode)
		assertNull(LabReportParser.parseLine(listOf("Лимфоциты (LYMPH)", "2,1", "10^9/л", "1,2 - 3"), percent)!!.catalogCode)
	}
}
