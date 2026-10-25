package com.example.openhealth.domain

import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RecordValidationTest {
	private val fields = listOf(
		RecordField("weight", "Вес", FieldKind.NUMBER, "кг", BigDecimal("1"), BigDecimal("500"), required = true),
		RecordField("score", "Оценка", FieldKind.SCALE, null, BigDecimal("1"), BigDecimal("5")),
		RecordField("done", "Сделано", FieldKind.BOOLEAN),
		RecordField("note", "Заметка", FieldKind.TEXT),
	)

	private fun errors(vararg pairs: Pair<String, String>) = RecordValidation.validate(fields, pairs.toMap())

	@Test
	fun validRecordHasNoErrors() {
		assertTrue(errors("weight" to "72.5", "score" to "3", "done" to "true", "note" to "ок").isEmpty())
	}

	@Test
	fun requiredFieldMustBeFilled() {
		assertEquals(mapOf("weight" to RecordFieldError.REQUIRED), errors("weight" to "  "))
		assertEquals(mapOf("weight" to RecordFieldError.REQUIRED), errors())
	}

	@Test
	fun numberMustBeDecimalWithDot() {
		assertEquals(RecordFieldError.NOT_A_NUMBER, errors("weight" to "abc")["weight"])
		assertEquals(RecordFieldError.NOT_A_NUMBER, errors("weight" to "72,5")["weight"])
	}

	@Test
	fun numberOutsideRangeIsRejectedAtBothEnds() {
		assertEquals(RecordFieldError.OUT_OF_RANGE, errors("weight" to "0.5")["weight"])
		assertEquals(RecordFieldError.OUT_OF_RANGE, errors("weight" to "500.1")["weight"])
		assertTrue(errors("weight" to "500").isEmpty(), "граница max включается")
		assertTrue(errors("weight" to "1").isEmpty(), "граница min включается")
	}

	@Test
	fun scaleMustBeWholeNumberInRange() {
		assertEquals(RecordFieldError.NOT_A_NUMBER, errors("weight" to "70", "score" to "3.5")["score"])
		assertEquals(RecordFieldError.OUT_OF_RANGE, errors("weight" to "70", "score" to "6")["score"])
		assertTrue(errors("weight" to "70", "score" to "5.0").isEmpty(), "5.0 — целое")
	}

	@Test
	fun booleanAcceptsOnlyTrueOrFalse() {
		assertEquals(RecordFieldError.NOT_BOOLEAN, errors("weight" to "70", "done" to "yes")["done"])
		assertTrue(errors("weight" to "70", "done" to "false").isEmpty())
	}

	@Test
	fun unknownKeyIsReported() {
		assertEquals(RecordFieldError.UNKNOWN_FIELD, errors("weight" to "70", "pressure" to "120")["pressure"])
	}

	@Test
	fun optionalEmptyFieldIsFine() {
		assertTrue(errors("weight" to "70", "score" to "", "note" to "").isEmpty())
	}
}
