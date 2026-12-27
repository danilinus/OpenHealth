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
		// Ни один параметр и ни одна норма не отброшены при чтении
		val raw = Regex("\"code\"").findAll(text).count()
		assertEquals(raw, catalog.labs.size)
		val rawNorms = Regex("\"green\"").findAll(text).count() - catalog.measurements.sumOf { it.norms.size }
		assertEquals(rawNorms, catalog.labs.sumOf { it.norms.size })
		assertTrue(catalog.labs.size >= 200)
		catalog.labs.forEach { lab ->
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

	private fun ctx(sex: Sex, age: Int? = null, trimester: Int? = null, region: String? = null) =
		NormContext(sex, age?.let(::BigDecimal), trimester, region)

	@Test
	fun zonesDependOnSex() {
		val hb = catalog.find("HGB")!!
		assertEquals(r("120", "150"), hb.zonesFor(ctx(Sex.FEMALE))?.green)
		assertEquals(r("130", "170"), hb.zonesFor(ctx(Sex.MALE))?.green)
		// Пол не указан — только общие нормы: у гемоглобина их нет, у глюкозы есть
		assertNull(hb.zonesFor(ctx(Sex.UNSPECIFIED)))
		assertNotNull(catalog.find("Глюкоза")!!.zonesFor(ctx(Sex.UNSPECIFIED)))
		assertNull(catalog.find("PSA")!!.zonesFor(ctx(Sex.FEMALE)))
	}

	@Test
	fun zonesDependOnAgePregnancyAndRegion() {
		val hb = catalog.find("HGB")!!
		assertEquals(r("115", "145"), hb.zonesFor(ctx(Sex.MALE, age = 8))?.green)
		assertEquals(r("105", "140"), hb.zonesFor(ctx(Sex.FEMALE, age = 30, trimester = 2))?.green)
		val tsh = catalog.find("ТТГ")!!
		assertEquals(r("0.1", "2.5"), tsh.zonesFor(ctx(Sex.FEMALE, trimester = 1))?.green)
		assertEquals(r("0.4", "4.0"), tsh.zonesFor(ctx(Sex.FEMALE))?.green)
		val psa = catalog.find("PSA")!!
		assertEquals(r(null, "2.5"), psa.zonesFor(ctx(Sex.MALE, age = 45))?.green)
		assertEquals(r(null, "6.5"), psa.zonesFor(ctx(Sex.MALE, age = 75))?.green)
		val alt = catalog.find("АЛТ")!!
		assertEquals(r(null, "41"), alt.zonesFor(ctx(Sex.MALE))?.green)
		assertEquals(r(null, "33"), alt.zonesFor(ctx(Sex.MALE, region = "intl"))?.green)
		// Регион, которого нет в правилах, — общие нормы
		assertEquals(r(null, "41"), alt.zonesFor(ctx(Sex.MALE, region = "cis"))?.green)
		assertTrue(catalog.regions.isNotEmpty())
	}

	@Test
	fun urineParametersAreSeparateFromBlood() {
		val urine = catalog.find("Эритроциты (моча)")!!
		assertEquals(LabSpecimen.URINE, urine.specimen)
		assertEquals("rbc", catalog.find("Эритроциты")?.code)
		assertEquals(LabSpecimen.UNKNOWN, catalog.find("Эритроциты")?.specimen)
	}

	@Test
	fun findsByNameAliasAndTranslation() {
		assertEquals("hemoglobin", catalog.find("гемоглобин")?.code)
		assertEquals("hemoglobin", catalog.find(" Hb ")?.code)
		assertEquals("hemoglobin", catalog.find("Hemoglobin")?.code)
		assertEquals("Гемоглобин", catalog.find("hb")?.name("ru"))
		assertEquals("Hemoglobin", catalog.find("hb")?.name("en"))
		// Языка нет в справочнике — английское название: его поймут вне русского интерфейса
		assertEquals("Hemoglobin", catalog.find("hb")?.name("de"))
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
		val book = CatalogRules.apply(own, catalog, ctx(Sex.FEMALE), "ru")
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
		val again = CatalogRules.apply(book, catalog, ctx(Sex.MALE), "ru")
		assertEquals(r(null, "41"), again.lab("АЛТ")?.zones?.green)
		assertEquals(r("125", "145"), again.lab("HGB")?.zones?.green)
		assertNotNull(again.lab("ПСА общий"))
		// Названия справочных — на языке интерфейса, в том числе уже загруженные
		val english = CatalogRules.apply(again, catalog, ctx(Sex.MALE), "en")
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
