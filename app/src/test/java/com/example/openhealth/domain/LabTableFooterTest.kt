package com.example.openhealth.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class LabTableFooterTest {
	private fun f(x: Float, y: Float, size: Float, text: String, bold: Boolean = false) = PdfFragment(0, x, x + 50f, y, size, text, bold)

	@Test
	fun smallerFooterRightUnderTableIsNotPartOfLastName() {
		val fragments = listOf(
			f(87f, 195f, 12f, "Исследование", true), f(213f, 195f, 12f, "Результат", true),
			f(326f, 195f, 12f, "Единицы", true), f(390f, 195f, 12f, "Референсные значения", true),
			f(87f, 252f, 14f, "Тест-показатель"), f(213f, 252f, 14f, "5"), f(390f, 252f, 14f, "1 - 9"),
			f(87f, 276f, 14f, "Прозрачность"), f(213f, 276f, 14f, "мутная"), f(390f, 276f, 14f, "прозрачная"),
			f(79f, 302f, 12f, "Результаты не являются диагнозом. Стр. 1 из 1"),
		)
		val rows = LabTableReader.read(fragments)!!
		assertEquals(listOf("Тест-показатель", "Прозрачность"), rows.map { it.name })
	}
}
