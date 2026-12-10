package com.example.openhealth.domain

import com.example.openhealth.data.ReferenceCodec
import java.math.BigDecimal
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReferencesTest {
	private fun r(min: String?, max: String?) = ReferenceRange(min?.let(::BigDecimal), max?.let(::BigDecimal))
	private fun d(v: String) = BigDecimal(v)

	private val weight = ReferenceKeys.builtin(BuiltinRecordType.WEIGHT, "weight")
	private val systolic = ReferenceKeys.builtin(BuiltinRecordType.BLOOD_PRESSURE, "systolic")

	/** Выдуманная шкала «давления»: норма 90–119, жёлтая до 129, оранжевая 80–139. */
	private val pressure = ReferenceZones(green = r("90", "119"), yellow = r(null, "129"), orange = r("80", "139"))

	@Test
	fun zonesClassifyValues() {
		assertEquals(Zone.GREEN, pressure.zone(d("90")))
		assertEquals(Zone.GREEN, pressure.zone(d("119")))
		assertEquals(Zone.YELLOW, pressure.zone(d("125")))
		// Жёлтая снизу не задана — совпадает с нормой, поэтому 85 уже оранжевая
		assertEquals(Zone.ORANGE, pressure.zone(d("85")))
		assertEquals(Zone.ORANGE, pressure.zone(d("139")))
		assertEquals(Zone.RED, pressure.zone(d("140")))
		assertEquals(Zone.RED, pressure.zone(d("79")))
		assertNull(ReferenceZones().zone(d("1")))
	}

	@Test
	fun onlyGreenMeansRedOutside() {
		val target = ReferenceZones(r("65", "68"))
		assertEquals(Zone.GREEN, target.zone(d("66.5")))
		assertEquals(Zone.RED, target.zone(d("70")))
		assertEquals(Zone.RED, target.zone(d("64.9")))
	}

	@Test
	fun bandsAreOrderedAndDisjoint() {
		val bands = pressure.bands()
		assertEquals(
			listOf(
				ZoneBand(null, d("80"), Zone.RED),
				ZoneBand(d("80"), d("90"), Zone.ORANGE),
				ZoneBand(d("90"), d("119"), Zone.GREEN),
				ZoneBand(d("119"), d("129"), Zone.YELLOW),
				ZoneBand(d("129"), d("139"), Zone.ORANGE),
				ZoneBand(d("139"), null, Zone.RED),
			),
			bands,
		)
		// Одна нижняя граница: красная снизу, норма до бесконечности
		assertEquals(listOf(ZoneBand(null, d("8000"), Zone.RED), ZoneBand(d("8000"), null, Zone.GREEN)), ReferenceZones(r("8000", null)).bands())
	}

	@Test
	fun zonesMustNest() {
		assertTrue(pressure.isValid)
		// Жёлтая уже нормы
		assertFalse(ReferenceZones(r("90", "119"), yellow = r(null, "110")).isValid)
		// Оранжевая уже жёлтой
		assertFalse(ReferenceZones(r("90", "119"), yellow = r(null, "129"), orange = r(null, "125")).isValid)
		// Внешняя граница там, где у нормы границы нет
		assertFalse(ReferenceZones(r("8000", null), yellow = r(null, "20000")).isValid)
		// Внешние зоны без нормы
		assertFalse(ReferenceZones(yellow = r("1", "2")).isValid)
	}

	@Test
	fun labZonesPreferOwnNormAndKeepOuterZones() {
		val reference = LabReference("Глюкоза", "ммоль/л", ReferenceZones(r("3.9", "5.5"), yellow = r(null, "6.9"), orange = r(null, "11")))
		val own = LabValue("v", "p", "глюкоза", d("6.2"), "ммоль/л", refMin = d("4.1"), refMax = d("5.9"))
		val zones = LabZones.of(own, reference)!!
		assertEquals(r("4.1", "5.9"), zones.green)
		assertEquals(Zone.YELLOW, zones.zone(d("6.2")))
		// Без нормы из бланка — зоны профиля
		assertEquals(reference.zones, LabZones.of(own.copy(refMin = null, refMax = null), reference))
		// Другая единица — референс профиля не годится
		assertNull(LabZones.of(own.copy(refMin = null, refMax = null, unit = "мг/дл"), reference))
		// Внешние зоны, не охватывающие норму бланка, отбрасываются
		val wide = own.copy(refMin = d("3"), refMax = d("8"))
		assertEquals(ReferenceZones(r("3", "8")), LabZones.of(wide, reference))
	}

	@Test
	fun seriesUsesZones() {
		val panels = listOf(LabPanel("p", LocalDate.of(2026, 1, 1), "Чекап"))
		val values = listOf(LabValue("v", "p", "Глюкоза", d("7.5"), "ммоль/л"))
		val reference = LabReference("глюкоза", "ммоль/л", ReferenceZones(r("3.9", "5.5"), yellow = r(null, "6.9"), orange = r(null, "11")))
		val point = LabStats.parameters(panels, values, null) { reference }.single().points.single()
		assertEquals(Zone.ORANGE, point.zone)
		assertEquals(LabFlag.ABOVE, point.flag)
	}

	@Test
	fun withHelpersReplaceKeepOrderAndRemove() {
		var book = ReferenceRules.withMeasurement(ReferenceBook(), weight, MeasurementReference(ReferenceZones(r("65", "68"))))
		assertEquals(ReferenceZones(r("65", "68")), book.measurement(weight))
		book = ReferenceRules.withMeasurement(book, weight, null)
		assertTrue(book.measurements.isEmpty())
		book = ReferenceRules.withLab(book, "АЛТ", LabReference("АЛТ", "Ед/л", ReferenceZones(r(null, "40"))))
		book = ReferenceRules.withLab(book, "АСТ", LabReference("АСТ", "Ед/л", ReferenceZones(r(null, "40"))))
		book = ReferenceRules.withLab(book, "алт", LabReference("АЛТ", "Ед/л", ReferenceZones(r(null, "35"))))
		assertEquals(listOf("АЛТ", "АСТ"), book.labs.map { it.name })
		assertEquals(r(null, "35"), book.lab("алт")?.zones?.green)
		book = ReferenceRules.withLab(book, "АЛТ", null)
		assertEquals(listOf("АСТ"), book.labs.map { it.name })
	}

	@Test
	fun codecRoundTripKeepsDecimalsZonesAndSource() {
		val book = ReferenceBook(
			measurements = mapOf(
				weight to MeasurementReference(ReferenceZones(r("65.50", "68"))),
				systolic to MeasurementReference(pressure, custom = false),
			),
			labs = listOf(LabReference("ТТГ", "мЕд/л", ReferenceZones(r("0.4", "4"), orange = r(null, "10")), code = "tsh", custom = false)),
		)
		val back = ReferenceCodec.decode(ReferenceCodec.encode(book))
		assertEquals(book, back)
		assertEquals(BigDecimal("65.50"), back.measurements.getValue(weight).zones.green.min)
	}

	@Test
	fun codecReadsOldFormatAsUserNorm() {
		val old = """{"measurements":{"WEIGHT/weight":{"min":"65","max":"68"}},"labs":[{"name":"АЛТ","unit":"Ед/л","max":"41"}]}"""
		val book = ReferenceCodec.decode(old)
		assertEquals(MeasurementReference(ReferenceZones(r("65", "68")), custom = true), book.measurements[weight])
		assertEquals(LabReference("АЛТ", "Ед/л", ReferenceZones(r(null, "41"))), book.lab("алт"))
	}

	@Test
	fun codecSurvivesGarbage() {
		assertEquals(ReferenceBook(), ReferenceCodec.decode(null))
		assertEquals(ReferenceBook(), ReferenceCodec.decode("{не json"))
		// Перепутанные границы и невложенные зоны отбрасываются, а не роняют чтение
		assertTrue(ReferenceCodec.decode("""{"measurements":{"a":{"min":"5","max":"1"}}}""").measurements.isEmpty())
		assertTrue(ReferenceCodec.decode("""{"measurements":{"a":{"min":"5","max":"10","yellowMax":"7"}}}""").measurements.isEmpty())
	}
}
