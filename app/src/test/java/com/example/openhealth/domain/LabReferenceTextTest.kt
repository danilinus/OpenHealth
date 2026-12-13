package com.example.openhealth.domain

import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Нормы бланка с условиями — выдуманные строки в духе распространённых бланков. */
class LabReferenceTextTest {
	private fun range(min: String?, max: String?) = LabRange(min?.let(::BigDecimal), max?.let(::BigDecimal))

	private val glucose = listOf(
		"Сыворотка: взрослые",
		"< 60 лет 4.1-5.9;",
		"60-90 лет 4.6-6.4;",
		"> 90 лет 4.2-6.7.",
		"Дети:  3.3-5.6;",
		"Новорожденные  (1 день):  2.2-3.3;",
		"Новорожденные  (> 1 дня):  2.8-4.4.",
	)

	@Test
	fun notDetectedOrSmallNumber() {
		assertEquals(range(null, "0.1"), LabReferenceText.range("не обнаруж.|0.1"))
		assertEquals(range(null, "0"), LabReferenceText.range("не обнаружено"))
	}

	@Test
	fun ageLinesPickByPatientAge() {
		assertEquals(range("4.1", "5.9"), LabReferenceText.choose(glucose, LabPatient(ageYears = BigDecimal(30))))
		assertEquals(range("4.6", "6.4"), LabReferenceText.choose(glucose, LabPatient(ageYears = BigDecimal(70))))
		assertEquals(range("3.3", "5.6"), LabReferenceText.choose(glucose, LabPatient(ageYears = BigDecimal(9))))
		// Возраст неизвестен — взрослый
		assertEquals(range("4.1", "5.9"), LabReferenceText.choose(glucose))
	}

	@Test
	fun monthsAndYearsInOneCondition() {
		val tsh = listOf(
			"Метод: иммунохимический, анализатор 6000",
			"Дети: до 12 месяцев - 0,7 - 8,4;",
			"с 12 месяцев до 6 лет - 0,7 - 6,0;",
			"с 6 до 11 лет - 0,6 - 4,8;",
			"Взрослые с 17 лет: 0,3 - 4,2.",
		)
		assertEquals(range("0.6", "4.8"), LabReferenceText.choose(tsh, LabPatient(ageYears = BigDecimal(8))))
		assertEquals(range("0.7", "6.0"), LabReferenceText.choose(tsh, LabPatient(ageYears = BigDecimal(2))))
		assertEquals(range("0.3", "4.2"), LabReferenceText.choose(tsh, LabPatient(ageYears = BigDecimal(40))))
	}

	@Test
	fun desirableLevelWinsOverBorderlineAndHigh() {
		val lines = listOf("<5,2 желательный уровень", "5,2-6,2 пограничный уровень", ">6.2 высокий уровень")
		assertEquals(range(null, "5.2"), LabReferenceText.choose(lines))
	}

	@Test
	fun sexLinesNeedKnownSex() {
		val lines = listOf("Мужчины: 62 - 106; Женщины: 44 - 80")
		assertEquals(range("62", "106"), LabReferenceText.choose(lines, LabPatient(Sex.MALE)))
		assertEquals(range("44", "80"), LabReferenceText.choose(lines, LabPatient(Sex.FEMALE)))
		assertNull(LabReferenceText.choose(lines))
	}

	@Test
	fun pregnancyLinesAreNotTheNorm() {
		val lines = listOf("Женщины: 0,5 - 4,5", "Беременные, I триместр: 0,1 - 2,5")
		assertEquals(range("0.5", "4.5"), LabReferenceText.choose(lines, LabPatient(Sex.FEMALE)))
	}

	@Test
	fun simpleFormsAndLists() {
		assertEquals(range("1.010", "1.025"), LabReferenceText.choose(listOf("1,010-1,025")))
		assertEquals(range(null, "0.1"), LabReferenceText.choose(listOf("≤ 0.1")))
		assertEquals(range("5.0", "7.0"), LabReferenceText.choose(listOf("5.0|5.5|6.0|6.5|7.0")))
		assertNull(LabReferenceText.choose(listOf("светло-желтый|соломенный|желтый")))
		// Норма словами «не обнаружено» — до 0 включительно
		assertEquals(LabRange(null, BigDecimal.ZERO), LabReferenceText.choose(listOf("не обнаружено")))
	}
}
