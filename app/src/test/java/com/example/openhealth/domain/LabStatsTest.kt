package com.example.openhealth.domain

import com.example.openhealth.data.CatalogCodec
import java.io.File
import java.math.BigDecimal
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LabStatsTest {
	private val catalog = CatalogCodec.decode(File("../catalog/references.json").readText())!!
	private fun d(v: String) = BigDecimal(v)
	private fun r(min: String?, max: String?) = ReferenceRange(min?.let(::BigDecimal), max?.let(::BigDecimal))

	private val panels = listOf(
		LabPanel("p1", LocalDate.of(2026, 1, 10), "Январь"),
		LabPanel("p2", LocalDate.of(2026, 6, 10), "Июнь"),
		LabPanel("p3", LocalDate.of(2026, 3, 10), "Март", deleted = true),
	)

	@Test
	fun spellingsMergeAndPointsFollowLatestUnit() {
		val values = listOf(
			LabValue("a", "p1", "HGB", d("13.5"), "г/дл", d("12"), d("15")),
			LabValue("b", "p2", "Гемоглобин", d("128"), "г/л"),
			LabValue("c", "p3", "Hb", d("100"), "г/л"),
			LabValue("d", "p2", "Мой показатель", d("3"), "попугаи"),
			LabValue("e", "p1", "Мой показатель", d("2"), "удавы"),
		)
		val references = ReferenceBook(labs = listOf(LabReference("Гемоглобин", "г/л", ReferenceZones(r("120", "150"), yellow = r("110", null)))))
		val params = LabStats.parameters(panels, values, catalog) { CatalogRules.findLab(references, it, catalog) }
		assertEquals(listOf("Гемоглобин", "Мой показатель"), params.map { it.name })

		val hb = params.first()
		assertEquals("hemoglobin", hb.key)
		assertEquals("г/л", hb.unit)
		// Удалённый набор не входит; январское значение и его норма — в г/л
		assertEquals(listOf(d("135"), d("128")), hb.points.map { it.value })
		assertEquals(r("120", "150"), hb.points.first().zones?.green)
		assertEquals(Zone.GREEN, hb.zone)
		assertEquals(d("135"), hb.previous?.value)

		// Своя единица без перевода: в ряд входит только последнее
		val own = params[1]
		assertEquals(1, own.points.size)
		assertEquals(1, own.skipped)
		assertNull(own.zone)
	}

	@Test
	fun outsideListsWorstFirst() {
		val values = listOf(
			LabValue("a", "p2", "Глюкоза", d("6.2"), "ммоль/л"),
			LabValue("b", "p2", "АЛТ", d("200"), "Ед/л", null, d("33")),
			LabValue("c", "p2", "Ферритин", d("50"), "мкг/л", d("15"), d("150")),
			LabValue("d", "p1", "Глюкоза", d("9"), "ммоль/л"),
		)
		val references = ReferenceBook(labs = listOf(LabReference("Глюкоза", "ммоль/л", ReferenceZones(r("3.9", "5.5"), yellow = r(null, "6.9")))))
		val params = LabStats.parameters(panels, values, catalog) { CatalogRules.findLab(references, it, catalog) }
		val outside = LabStats.outside(params)
		// По последнему значению: глюкоза сейчас в жёлтой зоне (январская красная не считается), ферритин в норме
		assertEquals(listOf("АЛТ", "Глюкоза"), outside.map { it.name })
		assertEquals(listOf(Zone.RED, Zone(1, 1)), outside.map { it.zone })
		assertTrue(params.first { it.name == "Глюкоза" }.points.first().zone!!.isRed)
	}

	@Test
	fun staleSplitsByLatestDate() {
		val values = listOf(
			LabValue("a", "p1", "Ферритин", d("50"), "мкг/л"),
			LabValue("b", "p1", "Глюкоза", d("5"), "ммоль/л"),
			LabValue("c", "p2", "Глюкоза", d("5.1"), "ммоль/л"),
		)
		val params = LabStats.parameters(panels, values, catalog) { null }
		// Июньский набор — свежий, январский — ровно 6 месяцев назад и уже устарел
		val (fresh, stale) = LabStats.splitStale(params, LocalDate.of(2026, 7, 10), 6)
		assertEquals(listOf("Глюкоза"), fresh.map { it.name })
		assertEquals(listOf("Ферритин"), stale.map { it.name })
		assertEquals(params, LabStats.splitStale(params, LocalDate.of(2026, 7, 9), 6).first)
		assertEquals(params, LabStats.splitStale(params, LocalDate.of(2030, 1, 1), 0).first)
	}

	@Test
	fun searchByNameAndCatalogTerms() {
		val values = listOf(
			LabValue("a", "p2", "Глюкоза", d("5.1"), "ммоль/л"),
			LabValue("b", "p2", "Мой показатель", d("3"), "ед"),
		)
		val params = LabStats.parameters(panels, values, catalog) { null }
		assertEquals(listOf("Глюкоза"), LabStats.search(params, "  ГЛЮ ").map { it.name })
		assertEquals(listOf("Мой показатель"), LabStats.search(params, "показ").map { it.name })
		val glucose = params.first { it.name == "Глюкоза" }
		// Код справочника тоже ищется
		assertEquals(listOf("Глюкоза"), LabStats.search(params, glucose.lab!!.code).map { it.name })
		assertEquals(params, LabStats.search(params, " "))
		assertTrue(LabStats.search(params, "нет такого").isEmpty())
	}

	@Test
	fun specimenShownWhenNamesCanBeConfused() {
		val values = listOf(
			LabValue("a", "p2", "Эритроциты", d("4.5"), "×10¹²/л"),
			LabValue("b", "p2", "Эритроциты в моче", d("2"), "в п/зр", specimen = "urine"),
			LabValue("c", "p2", "Лейкоциты", d("6"), "×10⁹/л"),
			LabValue("d", "p2", "Мой показатель", d("3"), "ед", specimen = "urine"),
		)
		val params = LabStats.parameters(panels, values, catalog) { null }
		val labels = LabStats.specimenLabels(params).mapKeys { (key, _) -> params.first { it.key == key }.name }
		// «Эритроциты» крови рядом с мочой — подписаны; в названии уже есть «моче» — не подписаны; лейкоциты не путаются
		assertEquals(mapOf("Эритроциты" to LabSpecimen.BLOOD, "Мой показатель" to LabSpecimen.URINE), labels)
	}
}
