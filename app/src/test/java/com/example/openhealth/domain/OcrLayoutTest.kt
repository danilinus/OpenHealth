package com.example.openhealth.domain

import kotlin.test.Test
import kotlin.test.assertEquals

/** Слова картинки — в строки и ячейки, как у PDF с текстом. Выдуманная строка бланка. */
class OcrLayoutTest {
	private fun w(text: String, left: Float, right: Float, top: Float) = OcrWord(text, left, right, top, top + 20f)

	@Test
	fun wordsOfOneRowSplitIntoCellsByWideGaps() {
		val words = listOf(
			w("Гемоглобин", 10f, 130f, 100f), w("(HGB)", 136f, 190f, 101f),
			w("141", 400f, 430f, 99f),
			w("г/л", 520f, 550f, 102f),
			w("130", 650f, 680f, 100f), w("-", 686f, 692f, 100f), w("160", 698f, 728f, 100f),
			// Следующая строка ниже
			w("Эритроциты", 10f, 130f, 140f), w("4,72", 400f, 440f, 140f),
		)
		val (lines, fragments) = OcrLayout.cells(words)
		assertEquals(listOf(listOf("Гемоглобин (HGB)", "141", "г/л", "130 - 160"), listOf("Эритроциты", "4,72")), lines)
		assertEquals(6, fragments.size)
		assertEquals(10f, fragments.first().x)
	}

	@Test
	fun outOfOrderWordsAreSortedIntoLines() {
		val words = listOf(w("4,72", 400f, 440f, 140f), w("141", 400f, 430f, 100f), w("Эритроциты", 10f, 130f, 141f), w("Гемоглобин", 10f, 130f, 99f))
		assertEquals(listOf(listOf("Гемоглобин", "141"), listOf("Эритроциты", "4,72")), OcrLayout.cells(words).first)
	}

	@Test
	fun latinLookalikesInUnits() {
		assertEquals("г/л", OcrLayout.cyrillicUnit("r/n"))
		assertEquals("ммоль/л", OcrLayout.cyrillicUnit("MMonb/n")?.let { LabUnits.find(it)?.symbol })
		// Настоящая латинская единица не трогается
		assertEquals(null, OcrLayout.cyrillicUnit("mmol/l"))
	}

	@Test
	fun arrowAfterResultIsNotADigit() {
		val words = listOf(w("Лейкоциты", 10f, 130f, 100f), w("10,4", 400f, 440f, 100f), w("1", 446f, 452f, 100f))
		assertEquals(listOf(listOf("Лейкоциты", "10,4")), OcrLayout.cells(words).first)
	}

	@Test
	fun twoLineCellBetweenRowsIsNotGluedToRowAbove() {
		// Строка с нормой в две строки, выровненной по центру: первая строка нормы на 10 точек выше названия
		val words = listOf(
			w("Холестерин", 10f, 130f, 100f), w("5,9", 400f, 430f, 100f),
			w("ЛПНП", 10f, 70f, 150f), w("3,22", 400f, 440f, 150f),
			w("<2,59", 600f, 660f, 138f), w("оптимальный", 666f, 800f, 138f),
			w("4,89", 600f, 640f, 162f), w("высокий", 646f, 730f, 162f),
		)
		assertEquals(
			listOf(listOf("Холестерин", "5,9"), listOf("<2,59 оптимальный"), listOf("ЛПНП", "3,22"), listOf("4,89 высокий")),
			OcrLayout.cells(words).first,
		)
	}
}
