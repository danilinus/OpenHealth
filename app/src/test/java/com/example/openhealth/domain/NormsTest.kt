package com.example.openhealth.domain

import com.example.openhealth.data.CatalogCodec
import java.math.BigDecimal
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NormsTest {
	private fun zones(min: String?, max: String?) = ReferenceZones(ReferenceRange(min?.let(::BigDecimal), max?.let(::BigDecimal)))

	@Test
	fun mostSpecificMatchingRuleWins() {
		val rules = listOf(
			NormRule(zones("1", "10")),
			NormRule(zones("2", "9"), Sex.FEMALE),
			NormRule(zones("3", "8"), Sex.FEMALE, ageFrom = BigDecimal(50)),
			NormRule(zones("4", "7"), Sex.FEMALE, trimester = 0),
			NormRule(zones("5", "6"), Sex.FEMALE, trimester = 2),
		)
		fun pick(sex: Sex, age: Int? = null, tri: Int? = null) = Norms.pick(rules, NormContext(sex, age?.let(::BigDecimal), tri))?.zones
		assertEquals(zones("1", "10"), pick(Sex.MALE))
		assertEquals(zones("2", "9"), pick(Sex.FEMALE, 30))
		assertEquals(zones("3", "8"), pick(Sex.FEMALE, 60))
		assertEquals(zones("4", "7"), pick(Sex.FEMALE, 30, tri = 1))
		assertEquals(zones("5", "6"), pick(Sex.FEMALE, 30, tri = 2))
		// Возраст неизвестен — взрослый: правило «с 50 лет» не подходит
		assertEquals(zones("2", "9"), pick(Sex.FEMALE))
	}

	@Test
	fun narrowerAgeRangeWins() {
		val rules = listOf(NormRule(zones("1", "2"), ageTo = BigDecimal(18)), NormRule(zones("3", "4"), ageFrom = BigDecimal(1), ageTo = BigDecimal(6)))
		assertEquals(zones("3", "4"), Norms.pick(rules, NormContext(ageYears = BigDecimal(3)))?.zones)
		assertEquals(zones("1", "2"), Norms.pick(rules, NormContext(ageYears = BigDecimal(10)))?.zones)
		assertNull(Norms.pick(rules, NormContext(ageYears = BigDecimal(30))))
	}

	@Test
	fun contextFromProfileDates() {
		val today = LocalDate.of(2026, 12, 12)
		val profile = Profile("p", "[test]", sex = Sex.FEMALE, birthDate = LocalDate.of(1996, 6, 12), pregnancyDue = today.plusWeeks(10))
		val context = NormContext.of(profile, "cis", today)
		assertEquals(BigDecimal("30.50"), context.ageYears)
		assertEquals(3, context.trimester)
		assertEquals(1, NormContext.trimester(today.plusWeeks(35), today))
		assertEquals(2, NormContext.trimester(today.plusWeeks(20), today))
		// Через две недели после даты родов беременность не учитывается
		assertNull(NormContext.trimester(today.minusWeeks(3), today))
		assertNull(NormContext.age(today.plusDays(1), today))
	}

	@Test
	fun codecReadsRulesAndOldZones() {
		val catalog = CatalogCodec.decode(
			"""{"version": 3, "regions": {"cis": {"ru": "СНГ"}}, "labs": [
				{"code": "a", "names": {"ru": "А"}, "zones": {"female": {"green": "1..2"}}, "specimen": "urine",
				 "norms": [{"green": "3..4", "sex": "male", "age": "18..60", "trimester": null, "regions": ["cis"], "note": "n"},
				           {"green": "5..6", "trimester": 2}, {"green": "x"}, {"green": "1..2", "age": "60..18"}, {"green": "1..2", "trimester": 7}]}
			]}""",
		)!!
		val lab = catalog.labs.single()
		assertEquals(LabSpecimen.URINE, lab.specimen)
		assertEquals(3, lab.norms.size)
		assertEquals(NormRule(zones("1", "2"), Sex.FEMALE), lab.norms[0])
		assertEquals(NormRule(zones("3", "4"), Sex.MALE, BigDecimal(18), BigDecimal(60), null, setOf("cis"), "n"), lab.norms[1])
		assertEquals(2, lab.norms[2].trimester)
		assertEquals("СНГ", catalog.regionName("cis", "ru"))
	}
}
