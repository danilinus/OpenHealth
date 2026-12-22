package com.example.openhealth.data.report

import com.example.openhealth.domain.FieldSeries
import com.example.openhealth.domain.SeriesPoint
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

/** Приём одного препарата за период: сколько запланировано, принято и пропущено. */
data class MedicationLine(val name: String, val planned: Int, val taken: Int, val failed: Int) {
	/** Доля принятых приёмов, процентов; `null`, если приёмов по графику не было. */
	val percent: Int? get() = if (planned == 0) null else (taken * 100.0 / planned).toInt().coerceIn(0, 100)
}

/** Итоги одного числового поля измерения за период. */
data class FieldStats(
	val label: String,
	val unit: String?,
	val count: Int,
	val min: BigDecimal,
	val max: BigDecimal,
	val average: BigDecimal,
	val last: BigDecimal,
	val points: List<SeriesPoint>,
)

/** Измерение за период: итоги по каждому числовому полю (у давления — верхнее, нижнее и пульс). */
data class MeasurementBlock(val name: String, val records: Int, val fields: List<FieldStats>)

/** Всё, что попадает в отчёт для врача. */
data class ReportData(
	/** Пусто — имя в отчёт не выводится. */
	val profileName: String,
	val from: LocalDate,
	val to: LocalDate,
	val medications: List<MedicationLine>,
	val measurements: List<MeasurementBlock>,
	val tables: List<ReportTable> = emptyList(),
	/** Показывать итоги (мин., макс., среднее) и графики измерений. */
	val totals: Boolean = true,
	val charts: Boolean = true,
	/** Крупный шрифт таблиц. */
	val large: Boolean = false,
	val title: Boolean = true,
	val footer: Boolean = true,
)

/** Чистые вычисления отчёта: без Android, покрыты юнит-тестами. */
object ReportMath {
	/** Итоги ряда [series]; `null`, если в нём нет точек. Среднее — с одним знаком после запятой. */
	fun stats(series: FieldSeries): FieldStats? {
		val points = series.points.sortedBy { it.at }
		if (points.isEmpty()) return null
		val values = points.map { it.value }
		val average = values.fold(BigDecimal.ZERO, BigDecimal::add).divide(BigDecimal(values.size), 1, RoundingMode.HALF_UP)
		return FieldStats(series.field.label, series.field.unit, values.size, values.min(), values.max(), average, values.last(), points)
	}
}
