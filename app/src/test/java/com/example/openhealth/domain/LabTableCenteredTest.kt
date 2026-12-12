package com.example.openhealth.domain

import org.junit.Assert.assertEquals
import org.junit.Test

/** Ячейки по центру строки: первая строка длинной нормы или названия набрана выше результата. */
class LabTableCenteredTest {
	private fun f(x: Float, y: Float, text: String, size: Float = 12f, bold: Boolean = false) = PdfFragment(0, x, x + 50f, y, size, text, bold)
	private val header = listOf(
		f(80f, 100f, "Исследование", bold = true), f(220f, 100f, "Результат", bold = true),
		f(320f, 100f, "Единицы", bold = true), f(400f, 100f, "Референсные значения", bold = true),
	)

	@Test
	fun upperLineOfCenteredReferenceStaysWithItsRow() {
		val rows = LabTableReader.read(header + listOf(
			f(80f, 130f, "Глюкоза"), f(220f, 130f, "5,4"), f(320f, 130f, "ммоль/л"), f(400f, 130f, "3,9 - 6,1"),
			// Шаг строк 40, строка текста 22: норма в две строки по центру — первая выше результата, вторая ниже
			f(400f, 159f, "Мужчины: 62 - 106; Женщины:"),
			f(80f, 170f, "Креатинин"), f(220f, 170f, "88"), f(320f, 170f, "мкмоль/л"),
			f(400f, 181f, "44 - 80; Дети: 27 - 62"),
			f(80f, 210f, "Мочевина"), f(220f, 210f, "5"), f(320f, 210f, "ммоль/л"), f(400f, 210f, "2,8 - 7,2"),
		))!!
		assertEquals(listOf("Глюкоза", "Креатинин", "Мочевина"), rows.map { it.name })
		assertEquals(listOf("3,9 - 6,1"), rows[0].reference)
		assertEquals(listOf("Мужчины: 62 - 106; Женщины:", "44 - 80; Дети: 27 - 62"), rows[1].reference)
	}

	@Test
	fun upperLineOfCenteredNameIsNotSection() {
		val rows = LabTableReader.read(header + listOf(
			f(80f, 130f, "Гемоглобин"), f(220f, 130f, "141"), f(320f, 130f, "г/л"), f(400f, 130f, "130 - 160"),
			f(80f, 159f, "Среднее содержание гемоглобина"),
			f(80f, 181f, "в эритроците (MCH)"), f(220f, 170f, "29"), f(320f, 170f, "пг"), f(400f, 170f, "27 - 31"),
		))!!
		assertEquals(listOf("Гемоглобин", "Среднее содержание гемоглобина в эритроците (MCH)"), rows.map { it.name })
		assertEquals(listOf("", ""), rows.map { it.section })
	}

	@Test
	fun sectionHeaderStaysSection() {
		val rows = LabTableReader.read(header + listOf(
			f(80f, 130f, "Гемоглобин"), f(220f, 130f, "141"), f(320f, 130f, "г/л"), f(400f, 130f, "130 - 160"),
			f(80f, 160f, "Общий анализ мочи"),
			f(80f, 176f, "Белок"), f(220f, 176f, "0"), f(320f, 176f, "г/л"), f(400f, 176f, "0 - 0,14"),
		))!!
		assertEquals(listOf("Гемоглобин", "Белок"), rows.map { it.name })
		assertEquals("Общий анализ мочи", rows[1].section)
	}

	@Test
	fun centeredTopGluedToRowAboveMovesDown() {
		// Норма строки выше — в две строки по центру; верх нормы следующей строки вплотную под ней
		val rows = LabTableReader.read(header + listOf(
			f(400f, 122f, "<2,59 оптимальный; 2,59-3,34"),
			f(80f, 130f, "Тест-показатель"), f(220f, 130f, "3,22"), f(320f, 130f, "ммоль/л"),
			f(400f, 138f, "выше оптимального"),
			f(400f, 154f, "Мужчины: 62 - 106; Женщины:"),
			f(80f, 165f, "Креатинин"), f(220f, 165f, "88"), f(320f, 165f, "мкмоль/л"),
			f(400f, 172f, "44 - 80"),
		))!!
		assertEquals(listOf("<2,59 оптимальный; 2,59-3,34", "выше оптимального"), rows[0].reference)
		assertEquals(listOf("Мужчины: 62 - 106; Женщины:", "44 - 80"), rows[1].reference)
	}

	@Test
	fun hyphenAfterAbbreviationStays() {
		val rows = LabTableReader.read(header + listOf(
			f(80f, 130f, "ЛПНП-"), f(220f, 130f, "3,22"), f(320f, 130f, "ммоль/л"), f(400f, 130f, "до 3"),
			f(80f, 144f, "холестерин"),
			f(80f, 170f, "Гемо-"), f(220f, 170f, "141"), f(320f, 170f, "г/л"), f(400f, 170f, "130 - 160"),
			f(80f, 184f, "глобин"),
		))!!
		assertEquals(listOf("ЛПНП-холестерин", "Гемоглобин"), rows.map { it.name })
	}
}
