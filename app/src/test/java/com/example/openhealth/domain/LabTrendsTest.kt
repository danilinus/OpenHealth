package com.example.openhealth.domain

import java.math.BigDecimal
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class LabTrendsTest {
	private val panels = listOf(
		LabPanel(id = "p1", date = LocalDate.of(2026, 1, 10), name = "Осенний чекап"),
		LabPanel(id = "p2", date = LocalDate.of(2026, 3, 2), name = "Контроль"),
		LabPanel(id = "p3", date = LocalDate.of(2026, 2, 1), name = "Удалённый", deleted = true),
	)
	private fun value(id: String, panel: String, name: String, v: String, min: String? = null, max: String? = null, deleted: Boolean = false) = LabValue(
		id = id, panelId = panel, parameterName = name, value = BigDecimal(v), unit = "ммоль/л",
		refMin = min?.let(::BigDecimal), refMax = max?.let(::BigDecimal), deleted = deleted,
	)

	private val values = listOf(
		value("v1", "p2", "Глюкоза", "6.2", "3.9", "5.5"),
		value("v2", "p1", "Глюкоза", "4.8", "3.9", "5.5"),
		value("v3", "p1", "Холестерин", "5.1", max = "5.0"),
		value("v4", "p3", "Глюкоза", "9.0", "3.9", "5.5"),
		value("v5", "p2", "Глюкоза", "7.0", deleted = true),
	)

	private fun series(name: String) = LabStats.parameters(panels, values, null) { null }.firstOrNull { it.key == LabStats.key(name, null) }?.points.orEmpty()

	@Test
	fun flagAgainstBounds() {
		assertEquals(LabFlag.BELOW, LabTrends.flag(BigDecimal("3.8"), BigDecimal("3.9"), BigDecimal("5.5")))
		assertEquals(LabFlag.NORMAL, LabTrends.flag(BigDecimal("3.9"), BigDecimal("3.9"), BigDecimal("5.5")), "граница входит в норму")
		assertEquals(LabFlag.NORMAL, LabTrends.flag(BigDecimal("5.5"), BigDecimal("3.9"), BigDecimal("5.5")))
		assertEquals(LabFlag.ABOVE, LabTrends.flag(BigDecimal("5.6"), BigDecimal("3.9"), BigDecimal("5.5")))
		assertEquals(LabFlag.ABOVE, LabTrends.flag(BigDecimal("5.1"), null, BigDecimal("5.0")))
		assertEquals(LabFlag.NO_REFERENCE, LabTrends.flag(BigDecimal("5.1"), null, null))
	}

	@Test
	fun seriesSortedByDateAndSkipsDeleted() {
		val points = series("глюкоза ")
		assertEquals(listOf("p1", "p2"), points.map { it.panelId })
		assertEquals(listOf(LocalDate.of(2026, 1, 10), LocalDate.of(2026, 3, 2)), points.map { it.date })
		assertEquals(listOf(LabFlag.NORMAL, LabFlag.ABOVE), points.map { it.flag })
	}

	@Test
	fun seriesIgnoresDeletedPanelsAndOtherParameters() {
		assertEquals(listOf(LocalDate.of(2026, 1, 10)), series("Холестерин").map { it.date })
		assertEquals(emptyList(), series("Гемоглобин"))
		// Без справочника названия сравниваются без регистра и пробелов по краям
		assertEquals(listOf("Глюкоза", "Холестерин"), LabStats.parameters(panels, values, null) { null }.map { it.name })
	}

	@Test
	fun parameterNamesAreDistinctAndSorted() {
		assertEquals(listOf("Глюкоза", "Холестерин"), LabTrends.parameterNames(values + value("v9", "p1", "глюкоза", "1")))
	}

	@Test
	fun labValueRejectsReversedReference() {
		assertFailsWith<IllegalArgumentException> { value("bad", "p1", "X", "1", min = "5", max = "2") }
	}
}
