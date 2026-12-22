package com.example.openhealth.domain

import com.example.openhealth.data.CatalogCodec
import java.io.File
import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LabUnitsTest {
	private val catalog = CatalogCodec.decode(File("../catalog/references.json").readText())!!
	private fun d(v: String) = BigDecimal(v)
	private fun r(min: String?, max: String?) = ReferenceRange(min?.let(::BigDecimal), max?.let(::BigDecimal))

	@Test
	fun spellingsOfOneUnitMatch() {
		assertTrue(LabUnits.same("×10⁹/л", "10^9/L"))
		assertTrue(LabUnits.same("×10⁹/л", "тыс/мкл"))
		assertTrue(LabUnits.same("мкмоль/л", "µmol/L"))
		assertTrue(LabUnits.same("Ед/л", "МЕ/л"))
		assertTrue(LabUnits.same("ЕД/Л", "U/l"))
		assertTrue(LabUnits.same("мкЕд/мл", "мЕд/л"))
		assertFalse(LabUnits.same("г/л", "г/дл"))
		assertNull(LabUnits.find("попугаи"))
	}

	@Test
	fun sameKindConvertsByScale() {
		assertEquals(d("135"), LabUnits.convert(d("13.5"), "г/дл", "г/л"))
		assertEquals(d("6.5"), LabUnits.convert(d("6500"), "/мкл", "×10⁹/л"))
		assertEquals(d("4.5"), LabUnits.convert(d("4500"), "мкмоль/л", "ммоль/л"))
		// Масса в моль без параметра справочника не переводится
		assertNull(LabUnits.convert(d("5.5"), "ммоль/л", "мг/дл"))
		// Своя единица — без перевода
		assertNull(LabUnits.convert(d("1"), "попугаи", "г/л"))
		assertEquals(d("7"), LabUnits.convert(d("7"), "попугаи", "попугаи"))
	}

	@Test
	fun catalogMolarMassConvertsMassAndMoles() {
		val glucose = catalog.find("Глюкоза")!!
		assertEquals(d("99.09"), LabUnits.convert(d("5.5"), "ммоль/л", "мг/дл", glucose))
		assertEquals(d("5.551"), LabUnits.convert(d("100"), "мг/дл", "ммоль/л", glucose))
		val vitaminD = catalog.find("25(OH)D")!!
		assertEquals(d("30.05"), LabUnits.convert(d("75"), "нмоль/л", "нг/мл", vitaminD))
		val creatinine = catalog.find("Креатинин")!!
		assertEquals(d("1.018"), LabUnits.convert(d("90"), "мкмоль/л", "мг/дл", creatinine))
	}

	@Test
	fun catalogSpecialUnits() {
		val insulin = catalog.find("Инсулин")!!
		assertEquals(d("14.4"), LabUnits.convert(d("100"), "пмоль/л", "мкЕд/мл", insulin))
		assertEquals(d("100"), LabUnits.convert(d("14.4"), "мкЕд/мл", "пмоль/л", insulin))
		// Внутри рода — как обычно, через основную единицу параметра
		assertEquals(d("0.0000144"), LabUnits.convert(d("100"), "пмоль/л", "Ед/мл", insulin))
	}

	@Test
	fun newUnitsOfCatalogV6() {
		// Газы крови: кПа ↔ мм рт. ст.
		assertEquals(d("39.98"), LabUnits.convert(d("5.33"), "кПа", "мм рт. ст."))
		assertTrue(LabUnits.same("mmHg", "мм рт.ст."))
		// мМЕ/мл — то же, что МЕ/л; кЕд/л (специфический IgE) — то же, что Ед/мл
		assertTrue(LabUnits.same("мМЕ/мл", "Ед/л"))
		assertTrue(LabUnits.same("kU/L", "Ед/мл"))
		assertTrue(LabUnits.same("мг/100 мл", "мг/дл"))
		// По Нечипоренко — клеток в 1 мл; в эякуляте — миллионов в 1 мл
		assertEquals(d("2"), LabUnits.convert(d("2000"), "/мл", "/мкл"))
		assertEquals(d("15"), LabUnits.convert(d("15"), "млн/мл", "×10⁹/л"))
		// Суточная моча в концентрацию не переводится
		assertNull(LabUnits.convert(d("5"), "ммоль/сут", "ммоль/л"))
		// Азот мочевины (BUN, мг/дл) → мочевина, ммоль/л: ×0,357
		val bun = catalog.lab("bun")!!
		assertEquals(d("4.998"), LabUnits.convert(d("14"), "мг/дл", "ммоль/л", bun))
	}

	@Test
	fun zonesConvertWholeAndChoicesStartWithParameterUnits() {
		val glucose = catalog.find("Глюкоза")!!
		val zones = ReferenceZones(r("3.9", "5.5"), yellow = r(null, "6.9"))
		val mg = LabUnits.convert(zones, "ммоль/л", "мг/дл", glucose)!!
		assertEquals(r("70.26", "99.09"), mg.green)
		assertEquals(r(null, "124.3"), mg.yellow)
		assertNull(LabUnits.convert(zones, "ммоль/л", "мг/дл"))
		val choices = LabUnits.choices(glucose)
		assertEquals("ммоль/л", choices.first())
		assertTrue("мг/дл" in choices.take(6))
		assertEquals(choices.size, choices.distinct().size)
	}

	@Test
	fun labZonesFollowValueUnit() {
		val glucose = catalog.find("Глюкоза")!!
		val reference = LabReference("Глюкоза", "ммоль/л", ReferenceZones(r("3.9", "5.5"), yellow = r(null, "6.9")), code = "glucose")
		val value = LabValue("v", "p", "Глюкоза", d("110"), "мг/дл")
		val zones = LabZones.of(value, reference, glucose)!!
		assertEquals(Zone(1, 1), zones.zone(value.value!!))
		// Без справочника перевода нет — нормы профиля не применяются
		assertNull(LabZones.of(value, reference, null))
	}
}
