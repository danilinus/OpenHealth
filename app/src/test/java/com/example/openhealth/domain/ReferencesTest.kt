package com.example.openhealth.domain

import com.example.openhealth.data.ReferenceCodec
import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReferencesTest {
	private fun r(min: String?, max: String?) = ReferenceRange(min?.let(::BigDecimal), max?.let(::BigDecimal))

	private val weight = ReferenceKeys.builtin(BuiltinRecordType.WEIGHT, "weight")
	private val systolic = ReferenceKeys.builtin(BuiltinRecordType.BLOOD_PRESSURE, "systolic")

	@Test
	fun weightHasNoBuiltinNormButPressureHas() {
		assertNull(BuiltinReferences.book.measurement(weight))
		assertEquals(r("90", "129"), BuiltinReferences.book.measurement(systolic))
	}

	@Test
	fun builtinRangesAreValid() {
		assertTrue(BuiltinReferences.book.measurements.values.all { it.isValid })
		assertTrue(BuiltinReferences.book.labs.all { it.range.isValid })
	}

	@Test
	fun appOverrideReplacesWholeEntryAndCanClearBuiltin() {
		val app = ReferenceRules.app(BuiltinReferences.book, ReferenceBook(measurements = mapOf(systolic to r("100", null))))
		// Верхняя граница не подставляется из встроенной: в настройках запись правится целиком
		assertEquals(r("100", null), app.measurement(systolic))
		val cleared = ReferenceRules.app(BuiltinReferences.book, ReferenceBook(measurements = mapOf(systolic to ReferenceRange())))
		assertNull(cleared.measurement(systolic))
	}

	@Test
	fun profileFillsMissingBoundsFromApp() {
		val app = ReferenceRules.app(BuiltinReferences.book, ReferenceBook())
		val profile = ReferenceRules.profile(app, ReferenceBook(measurements = mapOf(systolic to r(null, "120"), weight to r("65", "68"))))
		assertEquals(r("90", "120"), profile.measurement(systolic))
		assertEquals(r("65", "68"), profile.measurement(weight))
		// Чего нет в профиле — как в приложении
		assertEquals(app.measurement(ReferenceKeys.builtin(BuiltinRecordType.PULSE, "pulse")), profile.measurement(ReferenceKeys.builtin(BuiltinRecordType.PULSE, "pulse")))
	}

	@Test
	fun conflictingInheritedBoundIsDropped() {
		// Своя нижняя 140 выше нижней... и выше верхней приложения 129: верхняя из приложения не берётся
		assertEquals(r("140", null), r("140", null).orElse(r("90", "129")))
		assertEquals(r(null, "50"), r(null, "50").orElse(r("90", "129")))
	}

	@Test
	fun labsMatchByNameIgnoringCaseAndAddOwn() {
		val app = ReferenceRules.app(
			BuiltinReferences.book,
			ReferenceBook(labs = listOf(LabReference("  гемоглобин ", "г/л", r("130", "170")), LabReference("Свой показатель", "ед", r("1", "2")))),
		)
		assertEquals(r("130", "170"), app.lab("Гемоглобин")?.range)
		assertEquals(1, app.labs.count { ReferenceKeys.sameLab(it.name, "гемоглобин") })
		assertEquals(r("1", "2"), app.lab("свой показатель")?.range)

		val profile = ReferenceRules.profile(app, ReferenceBook(labs = listOf(LabReference("ГЕМОГЛОБИН", "", r(null, "160")))))
		val hb = profile.lab("Гемоглобин")!!
		assertEquals(r("130", "160"), hb.range)
		assertEquals("г/л", hb.unit)
		assertEquals("Гемоглобин", hb.name)
	}

	@Test
	fun withHelpersReplaceAndRemove() {
		var book = ReferenceRules.withMeasurement(ReferenceBook(), weight, r("65", "68"))
		assertEquals(r("65", "68"), book.measurement(weight))
		book = ReferenceRules.withMeasurement(book, weight, null)
		assertTrue(book.measurements.isEmpty())
		book = ReferenceRules.withLab(book, "АЛТ", LabReference("АЛТ", "Ед/л", r(null, "40")))
		book = ReferenceRules.withLab(book, "алт", LabReference("АЛТ", "Ед/л", r(null, "35")))
		assertEquals(listOf(LabReference("АЛТ", "Ед/л", r(null, "35"))), book.labs)
	}

	@Test
	fun codecRoundTripKeepsDecimalsAndEmptyRanges() {
		val book = ReferenceBook(
			measurements = mapOf(weight to r("65.50", "68"), systolic to ReferenceRange()),
			labs = listOf(LabReference("ТТГ", "мЕд/л", r("0.4", null))),
		)
		val back = ReferenceCodec.decode(ReferenceCodec.encode(book))
		assertEquals(book, back)
		assertEquals(BigDecimal("65.50"), back.measurements.getValue(weight).min)
	}

	@Test
	fun codecSurvivesGarbage() {
		assertEquals(ReferenceBook(), ReferenceCodec.decode(null))
		assertEquals(ReferenceBook(), ReferenceCodec.decode("{не json"))
		// Перепутанные границы отбрасываются, а не роняют чтение
		assertTrue(ReferenceCodec.decode("""{"measurements":{"a":{"min":"5","max":"1"}}}""").measurements.isEmpty())
	}
}
