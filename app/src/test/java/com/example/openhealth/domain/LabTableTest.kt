package com.example.openhealth.domain

import java.math.BigDecimal
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Таблица бланка по положению текста. Бланк выдуманный, в духе распространённых: подписи колонок по центру, значения по
 * левому краю, единица и норма мельче и чуть выше результата, ячейки в несколько строк, разделы жирным, подвал.
 */
class LabTableTest {
	private fun f(x: Float, right: Float, y: Float, text: String, size: Float = 9f, bold: Boolean = false, page: Int = 1) =
		PdfFragment(page, x, right, y, size, text, bold)

	private fun page(page: Int = 1) = listOf(
		f(20f, 300f, 40f, "ООО «Лаборатория Пример»", page = page),
		f(20f, 60f, 60f, "Женский", page = page),
		f(80f, 130f, 60f, "01.02.1950", page = page),
		f(20f, 90f, 100f, "Показатель", bold = true, page = page),
		f(200f, 240f, 100f, "Результат", bold = true, page = page),
		f(280f, 292f, 100f, "Ед.", bold = true, page = page),
		f(330f, 360f, 100f, "Норма", bold = true, page = page),
	)

	private val rows = page() + listOf(
		f(15f, 70f, 120f, "Биохимия", bold = true),
		f(20f, 60f, 140f, "Глюкоза"),
		f(210f, 225f, 140f, "5,1", bold = true),
		f(275f, 305f, 138.5f, "ммоль/л", size = 8f),
		f(320f, 390f, 138.5f, "Взрослые: 3,9 - 6,1", size = 8f),
		f(320f, 380f, 150.5f, "Дети: 3,3 - 5,5", size = 8f),
		f(20f, 170f, 170f, "Среднее содержание гемоглобина в"),
		f(210f, 220f, 170f, "29", bold = true),
		f(282f, 292f, 168.5f, "пг", size = 8f),
		f(320f, 345f, 168.5f, "27 - 31", size = 8f),
		f(20f, 100f, 183f, "эритроците (MCH)"),
		f(15f, 110f, 210f, "Общий анализ мочи", bold = true),
		f(20f, 50f, 230f, "Белок"),
		f(195f, 250f, 230f, "не обнаружен", bold = true),
		f(320f, 370f, 228.5f, "не обнаружен", size = 8f),
		f(20f, 70f, 250f, "Эритроциты"),
		f(212f, 218f, 250f, "2", bold = true),
		f(270f, 300f, 248.5f, "ед/мкл", size = 8f),
		f(320f, 332f, 248.5f, "< 3", size = 8f),
		f(20f, 300f, 400f, "Результаты исследований не являются диагнозом", size = 6f),
		f(330f, 370f, 400f, "01.02.2025", size = 6f),
	)

	@Test
	fun rowsCollectMultiLineCellsAndSections() {
		val table = LabTableReader.read(rows)!!
		assertEquals(listOf("Глюкоза", "Среднее содержание гемоглобина в эритроците (MCH)", "Белок", "Эритроциты"), table.map { it.name })
		assertEquals(listOf("Взрослые: 3,9 - 6,1", "Дети: 3,3 - 5,5"), table[0].reference)
		assertEquals("ммоль/л", table[0].unit)
		assertEquals("Биохимия", table[1].section)
		assertEquals("Общий анализ мочи", table[2].section)
		assertEquals("не обнаружен", table[2].result)
		// Подвал под таблицей не продолжает норму последней строки
		assertEquals(listOf("< 3"), table[3].reference)
	}

	@Test
	fun withoutHeaderThereIsNoTable() {
		assertNull(LabTableReader.read(rows.filterNot { it.text == "Результат" }))
	}

	@Test
	fun reportFromTableUsesPatientAgeSpecimenAndTextResults() {
		val lines = listOf(listOf("ООО «Лаборатория Пример»"), listOf("Женский", "01.02.1950"), listOf("Дата взятия: 01.02.2025"))
		val report = LabReportParser.parse(lines, fragments = rows)
		assertEquals(LocalDate.of(2025, 2, 1), report.date)
		assertEquals("Лаборатория Пример", report.laboratory)
		val (glucose, mch, protein, rbc) = report.values
		assertEquals(BigDecimal("3.9") to BigDecimal("6.1"), glucose.refMin to glucose.refMax)
		assertEquals(BigDecimal("29"), mch.value)
		assertEquals("пг", mch.unit)
		assertEquals("Белок (моча)", protein.name)
		assertEquals("не обнаружен", protein.text)
		assertNull(protein.value)
		assertEquals(LabSpecimen.URINE, protein.specimen)
		assertEquals("Эритроциты (моча)", rbc.name)
		assertEquals("Ед/мкл", rbc.unit)
		assertEquals(null to BigDecimal("3"), rbc.refMin to rbc.refMax)
	}

	@Test
	fun nextPageWithHeaderContinuesTable() {
		val second = page(2) + listOf(
			f(20f, 60f, 140f, "Цилиндры", page = 2),
			f(210f, 225f, 140f, "0,5", page = 2),
			f(270f, 300f, 138.5f, "ед/мкл", size = 8f, page = 2),
			f(320f, 332f, 138.5f, "< 1", size = 8f, page = 2),
		)
		val table = LabTableReader.read(rows + second)!!
		assertEquals("Цилиндры", table.last().name)
		// Раздел с прошлой страницы действует, пока не начнётся новый
		assertEquals("Общий анализ мочи", table.last().section)
	}
}
