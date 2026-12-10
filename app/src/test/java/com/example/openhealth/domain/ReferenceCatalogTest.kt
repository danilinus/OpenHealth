package com.example.openhealth.domain

import com.example.openhealth.data.CatalogCodec
import java.io.File
import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReferenceCatalogTest {
	/** Тот же файл, что встроен в приложение и отдаётся сервером. */
	private val text = File("../catalog/references.json").readText()
	private val catalog = CatalogCodec.decode(text)!!

	private fun r(min: String?, max: String?) = ReferenceRange(min?.let(::BigDecimal), max?.let(::BigDecimal))

	@Test
	fun bundledCatalogIsCompleteAndValid() {
		assertTrue(catalog.version > 0)
		// Ни одна зона не отброшена при чтении: в каждом параметре есть хотя бы одна норма
		val raw = Regex("\"code\"").findAll(text).count()
		assertEquals(raw, catalog.labs.size)
		catalog.labs.forEach { lab ->
			assertTrue(lab.zones.any != null || lab.zones.female != null || lab.zones.male != null, lab.code)
			assertTrue(lab.names.containsKey("ru") && lab.names.containsKey("en"), lab.code)
			assertTrue(lab.group == null || catalog.groups.containsKey(lab.group), lab.code)
		}
		assertEquals(catalog.labs.size, catalog.labs.map { it.code }.toSet().size)
		// Одно написание — один параметр
		val terms = catalog.labs.flatMap { lab -> lab.terms.map { ReferenceCatalog.normalize(it) to lab.code } }.distinct()
		val clashes = terms.groupBy { it.first }.filterValues { it.size > 1 }
		assertTrue(clashes.isEmpty(), clashes.keys.toString())
	}

	@Test
	fun measurementKeysExistInBuiltinTypes() {
		val keys = BuiltinRecordTypes.templates.flatMap { t -> t.fields.map { ReferenceKeys.builtin(t.key, it.key) } }.toSet()
		catalog.measurements.forEach { assertTrue(it.key in keys, it.key) }
		assertTrue(catalog.measurements.none { it.key.startsWith("WEIGHT/") })
	}

	@Test
	fun zonesDependOnSex() {
		val hb = catalog.find("HGB")!!
		assertEquals(r("120", "150"), hb.zones.forSex(Sex.FEMALE)?.green)
		assertEquals(r("130", "170"), hb.zones.forSex(Sex.MALE)?.green)
		assertNull(hb.zones.forSex(Sex.UNSPECIFIED))
		// Общая норма — для обоих полов; только мужская — женщине не подходит
		assertNotNull(catalog.find("Глюкоза")!!.zones.forSex(Sex.FEMALE))
		assertNull(catalog.find("PSA")!!.zones.forSex(Sex.FEMALE))
	}

	@Test
	fun findsByNameAliasAndTranslation() {
		assertEquals("hemoglobin", catalog.find("гемоглобин")?.code)
		assertEquals("hemoglobin", catalog.find(" Hb ")?.code)
		assertEquals("hemoglobin", catalog.find("Hemoglobin")?.code)
		assertEquals("Гемоглобин", catalog.find("hb")?.name("ru"))
		assertEquals("Hemoglobin", catalog.find("hb")?.name("en"))
		assertEquals("Гемоглобин", catalog.find("hb")?.name("de"))
		assertNull(catalog.find("гемо"))
	}

	@Test
	fun searchRanksPrefixFirstAndForgivesTypos() {
		assertEquals("hemoglobin", catalog.search("гемо", "ru").first().code)
		assertEquals("alt", catalog.search("алт", "ru").first().code)
		// Начало слова внутри названия: «свободный» — у Т4 и Т3
		assertTrue(catalog.search("свобод", "ru").map { it.code }.containsAll(listOf("ft4", "ft3")))
		// Одна опечатка в начале
		assertEquals("ferritin", catalog.search("ферретин", "ru").first().code)
		assertTrue(catalog.search("", "ru").isEmpty())
		assertTrue(catalog.search("zzzzzz", "ru").isEmpty())
	}

	@Test
	fun applyKeepsUserEditsAndFillsTheRest() {
		val weight = ReferenceKeys.builtin(BuiltinRecordType.WEIGHT, "weight")
		val systolic = ReferenceKeys.builtin(BuiltinRecordType.BLOOD_PRESSURE, "systolic")
		val own = ReferenceBook(
			measurements = mapOf(
				weight to MeasurementReference(ReferenceZones(r("65", "68"))),
				systolic to MeasurementReference(ReferenceZones(r("100", "130"))),
			),
			labs = listOf(
				LabReference("HGB", "г/л", ReferenceZones(r("125", "145"))),
				LabReference("Мой показатель", "ед", ReferenceZones(r("1", "2"))),
			),
		)
		val book = CatalogRules.apply(own, catalog, Sex.FEMALE, "ru")
		// Свои правки целы, в том числе параметр, совпавший по сокращению
		assertEquals(r("65", "68"), book.measurement(weight)?.green)
		assertEquals(r("100", "130"), book.measurement(systolic)?.green)
		assertEquals(1, book.labs.count { catalog.find(it.name)?.code == "hemoglobin" })
		assertEquals(r("125", "145"), book.lab("HGB")?.zones?.green)
		assertNotNull(book.lab("Мой показатель"))
		// Недостающее — из справочника, с отметкой источника
		val alt = book.lab("АЛТ")!!
		assertEquals(r(null, "33"), alt.zones.green)
		assertEquals("alt", alt.code)
		assertEquals(false, alt.custom)
		assertNull(book.lab("ПСА общий"))

		// Повторная загрузка для другого пола обновляет справочные значения, но не свои
		val again = CatalogRules.apply(book, catalog, Sex.MALE, "ru")
		assertEquals(r(null, "41"), again.lab("АЛТ")?.zones?.green)
		assertEquals(r("125", "145"), again.lab("HGB")?.zones?.green)
		assertNotNull(again.lab("ПСА общий"))
		// Названия справочных — на языке интерфейса, в том числе уже загруженные
		val english = CatalogRules.apply(again, catalog, Sex.MALE, "en")
		assertNotNull(english.lab("ALT"))
		assertNull(english.lab("АЛТ"))
		assertEquals(r("125", "145"), english.lab("HGB")?.zones?.green)
	}

	@Test
	fun findLabGoesThroughCatalog() {
		val book = ReferenceBook(labs = listOf(LabReference("Гемоглобин", "г/л", ReferenceZones(r("120", "150")))))
		assertEquals("Гемоглобин", CatalogRules.findLab(book, "HGB", catalog)?.name)
		assertNull(CatalogRules.findLab(book, "HGB", null))
		assertNull(CatalogRules.findLab(book, "АЛТ", catalog))
	}

	@Test
	fun rangeSyntax() {
		assertEquals(r("90", "119"), CatalogCodec.range("90..119"))
		assertEquals(r(null, "5.2"), CatalogCodec.range("..5.2"))
		assertEquals(r("8000", null), CatalogCodec.range("8000.."))
		assertEquals(ReferenceRange(), CatalogCodec.range(null))
		assertNull(CatalogCodec.range("90-119"))
		assertNull(CatalogCodec.range("a..5"))
	}
}
