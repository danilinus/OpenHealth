package com.example.openhealth.ui.summary

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.domain.FieldSeries
import com.example.openhealth.ui.common.formatFieldValue
import com.example.openhealth.ui.common.formatShortDate
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Столбец диаграммы: первый день отрезка, сколько дней в нём и среднее значение за день (по дням, где данные были). */
internal class Bar(val start: LocalDate, val days: Int, val value: BigDecimal)

/**
 * Значения за день для сна и шагов: записи одного дня складываются (у сна их может быть несколько за ночь). Период
 * длиннее месяца делится на отрезки в неделю, длиннее полугода — в месяц, чтобы столбцы не превращались в нити;
 * в отрезке берётся среднее за день.
 */
internal fun dailyBars(series: FieldSeries, from: LocalDate, to: LocalDate, zone: ZoneId): List<Bar> {
	val perDay = series.points.groupBy { Instant.ofEpochMilli(it.at).atZone(zone).toLocalDate() }
		.mapValues { (_, points) -> points.fold(BigDecimal.ZERO) { sum, p -> sum + p.value } }
	val length = (to.toEpochDay() - from.toEpochDay() + 1).toInt()
	val step = when {
		length <= 31 -> 1
		length <= 180 -> 7
		else -> 30
	}
	return generateSequence(from) { it.plusDays(step.toLong()) }.takeWhile { !it.isAfter(to) }.map { start ->
		val end = minOf(start.plusDays(step - 1L), to)
		val values = generateSequence(start) { it.plusDays(1) }.takeWhile { !it.isAfter(end) }.mapNotNull { perDay[it] }.toList()
		val average = if (values.isEmpty()) BigDecimal.ZERO else values.fold(BigDecimal.ZERO, BigDecimal::add).divide(BigDecimal(values.size), 0, RoundingMode.HALF_UP)
		Bar(start, (end.toEpochDay() - start.toEpochDay() + 1).toInt(), average)
	}.toList()
}

/** Среднее за день по дням, где данные были; `null` — данных нет. Для подписи под диаграммой. */
internal fun averagePerDay(bars: List<Bar>): BigDecimal? {
	val filled = bars.filter { it.value.signum() > 0 }
	if (filled.isEmpty()) return null
	return filled.fold(BigDecimal.ZERO) { sum, bar -> sum + bar.value }.divide(BigDecimal(filled.size), 0, RoundingMode.HALF_UP)
}

/**
 * Столбчатая диаграмма сна и шагов: по столбцу на день (или на неделю и месяц при длинном периоде), закруглённые сверху,
 * ровные в цвет темы. Касание или проведение пальцем выбирает столбец: его значение и дата — над диаграммой.
 */
@Composable
internal fun DailyBarChart(
	series: FieldSeries,
	from: LocalDate,
	to: LocalDate,
	modifier: Modifier = Modifier,
	/** Дневная норма (цель): зелёная зона за столбиками, например «от 8000 шагов». */
	range: com.example.openhealth.domain.ReferenceRange? = null,
) {
	val zone = remember { ZoneId.systemDefault() }
	val bars = remember(series, from, to) { dailyBars(series, from, to, zone) }
	val colors = MaterialTheme.colorScheme
	var selected by remember(series) { mutableStateOf<Int?>(null) }
	val normColor = com.example.openhealth.ui.theme.SuccessGreen
	// Граница нормы входит в масштаб, чтобы зона была видна и при малых значениях
	val top = (bars.map { it.value } + listOfNotNull(range?.min, range?.max)).maxOrNull()?.takeIf { it.signum() > 0 } ?: BigDecimal.ONE

	Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
		Box(Modifier.fillMaxWidth().heightIn(min = 40.dp), contentAlignment = Alignment.CenterStart) {
			val bar = selected?.let(bars::getOrNull)
			if (bar == null) {
				Text(stringResource(R.string.chart_hint), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
			} else {
				Column {
					val range = if (bar.days == 1) formatShortDate(bar.start) else formatShortDate(bar.start) + " — " + formatShortDate(bar.start.plusDays(bar.days - 1L))
					Text(range, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
					Text(formatFieldValue(series.field, bar.value), style = MaterialTheme.typography.titleMedium, color = colors.primary)
				}
			}
		}
		Canvas(
			Modifier
				.fillMaxWidth()
				.height(140.dp)
				.pointerInput(bars) {
					detectTapGestures {
						val hit = (it.x / size.width * bars.size).toInt().coerceIn(0, bars.size - 1)
						selected = if (selected == hit) null else hit
					}
				}
				.pointerInput(bars) {
					detectHorizontalDragGestures { change, _ ->
						change.consume()
						selected = (change.position.x / size.width * bars.size).toInt().coerceIn(0, bars.size - 1)
					}
				},
		) {
			val slot = size.width / bars.size
			val gap = (slot * 0.28f).coerceAtMost(6.dp.toPx())
			val barWidth = (slot - gap).coerceAtLeast(1f)
			val radius = CornerRadius(minOf(barWidth / 2f, 6.dp.toPx()))
			if (range != null && !range.isEmpty) {
				fun y(v: BigDecimal) = size.height * (1f - (v.toFloat() / top.toFloat()).coerceIn(0f, 1f))
				val upper = range.max?.let(::y) ?: 0f
				val lower = range.min?.let(::y) ?: size.height
				if (lower > upper) drawRect(normColor.copy(alpha = 0.14f), Offset(0f, upper), Size(size.width, lower - upper))
				listOfNotNull(range.min, range.max).forEach { drawLine(normColor.copy(alpha = 0.55f), Offset(0f, y(it)), Offset(size.width, y(it)), strokeWidth = 1.dp.toPx()) }
			}
			bars.forEachIndexed { i, bar ->
				val share = (bar.value.toFloat() / top.toFloat()).coerceIn(0f, 1f)
				// Пустой день — тонкая «капля» у основания, чтобы ряд не рвался
				val h = if (bar.value.signum() == 0) 3.dp.toPx() else (size.height * share).coerceAtLeast(6.dp.toPx())
				val color = when {
					i == selected -> colors.tertiary
					bar.value.signum() == 0 -> colors.surfaceContainerHighest
					else -> colors.primary
				}
				drawRoundRect(color, Offset(i * slot + gap / 2f, size.height - h), Size(barWidth, h), radius)
			}
		}
	}
}
