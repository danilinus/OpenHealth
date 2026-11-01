package com.example.openhealth.data.report

import com.example.openhealth.domain.FieldKind
import com.example.openhealth.domain.FieldSeries
import com.example.openhealth.domain.RecordField
import com.example.openhealth.domain.SeriesPoint
import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ReportMathTest {
	private val field = RecordField("weight", "Вес", FieldKind.NUMBER, "кг")

	@Test
	fun statsAreComputedInTimeOrder() {
		val series = FieldSeries(
			field,
			listOf(SeriesPoint(3, BigDecimal("70.0")), SeriesPoint(1, BigDecimal("71.5")), SeriesPoint(2, BigDecimal("69.0"))),
		)
		val stats = ReportMath.stats(series)!!
		assertEquals(BigDecimal("69.0"), stats.min)
		assertEquals(BigDecimal("71.5"), stats.max)
		assertEquals(BigDecimal("70.2"), stats.average)
		assertEquals(BigDecimal("70.0"), stats.last)
		assertEquals(3, stats.count)
	}

	@Test
	fun emptySeriesHasNoStats() {
		assertNull(ReportMath.stats(FieldSeries(field, emptyList())))
	}

	@Test
	fun adherencePercent() {
		assertEquals(75, MedicationLine("Вымышленный", 4, 3, 1).percent)
		assertNull(MedicationLine("Вымышленный", 0, 0, 0).percent)
		assertEquals(0, MedicationLine("Вымышленный", 3, 0, 3).percent)
	}
}
