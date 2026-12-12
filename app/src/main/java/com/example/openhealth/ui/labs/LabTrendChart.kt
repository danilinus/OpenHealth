package com.example.openhealth.ui.labs

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.openhealth.domain.LabParameter
import com.example.openhealth.domain.LabPoint
import com.example.openhealth.ui.common.SparkPoint
import com.example.openhealth.ui.common.SparkSeries
import com.example.openhealth.ui.common.Sparkline
import com.example.openhealth.ui.common.ZonePalette
import com.example.openhealth.ui.common.drawEndDot
import com.example.openhealth.ui.common.drawNormBand
import com.example.openhealth.ui.common.drawZoneLine
import com.example.openhealth.ui.common.formatAmount
import com.example.openhealth.ui.common.formatDate
import com.example.openhealth.ui.common.zonePalette

/** Цвет точки анализа: цвет её зоны, без нормы — [neutral]. */
private fun LabPoint.color(palette: ZonePalette, neutral: Color): Color = zone?.let(palette::of) ?: neutral

/** Мини-график показателя: линия цветами зон и полоса последней нормы. */
@Composable
internal fun LabSparkline(p: LabParameter, modifier: Modifier = Modifier, lineWidth: Dp = 2.5.dp, dotRadius: Dp = 5.dp, guide: Boolean = true) {
	val palette = zonePalette()
	val neutral = MaterialTheme.colorScheme.primary
	val series = remember(p, palette, neutral) {
		val green = p.points.lastOrNull { it.zones != null }?.zones?.green
		SparkSeries(
			p.points.map { SparkPoint(it.date.toEpochDay().toFloat(), it.value.toFloat(), it.color(palette, neutral)) },
			green?.min?.toFloat(),
			green?.max?.toFloat(),
		)
	}
	Sparkline(listOf(series), modifier, lineWidth, dotRadius, guide)
}

/**
 * Подробный тренд параметра (в окне показателя): полоса нормы со штриховкой (у каждой точки — её норма, при смене нормы
 * полоса идёт ступенькой) и подписи последней нормы справа, линия
 * цветами зон, точки на каждом значении, последняя — крупная; снизу даты первого и последнего значения.
 * BigDecimal переводится во Float только для отрисовки.
 */
@Composable
fun LabTrendChart(points: List<LabPoint>, modifier: Modifier = Modifier) {
	val palette = zonePalette()
	val neutral = MaterialTheme.colorScheme.primary
	val ring = MaterialTheme.colorScheme.surfaceContainerLow
	val grid = MaterialTheme.colorScheme.outlineVariant
	val labelStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
	val normStyle = labelStyle.copy(color = palette.green)
	val measurer = rememberTextMeasurer()
	val yRange = remember(points) { trendYRange(points) }
	val green = remember(points) { points.lastOrNull { it.zones != null }?.zones?.green }
	// Одна норма у всех значений — сплошная полоса; разные — ступенькой по нормам точек
	val sameNorm = remember(points) { points.mapNotNull { it.zones?.green }.map { it.min?.stripTrailingZeros() to it.max?.stripTrailingZeros() }.distinct().size <= 1 }
	val firstDate = points.firstOrNull()?.let { formatDate(it.date) }
	val lastDate = points.lastOrNull()?.let { formatDate(it.date) }

	Canvas(modifier.height(200.dp)) {
		if (points.isEmpty()) return@Canvas
		val labelsHeight = 20.dp.toPx()
		val normLabels = listOfNotNull(green?.min, green?.max).map { measurer.measure(formatAmount(it), normStyle) }
		val rightPad = (normLabels.maxOfOrNull { it.size.width } ?: 0) + 8.dp.toPx()
		val padX = 10.dp.toPx()
		val padTop = 12.dp.toPx()
		val bottom = size.height - labelsHeight
		val (lo, hi) = yRange
		val first = points.first().date.toEpochDay()
		val last = points.last().date.toEpochDay()
		val plotRight = size.width - rightPad - padX
		fun x(day: Long): Float = if (last == first) (padX + plotRight) / 2 else padX + (day - first).toFloat() / (last - first) * (plotRight - padX)
		fun y(value: Float): Float = padTop + (hi - value) / (hi - lo) * (bottom - padTop - 6.dp.toPx())

		// Базовая линия и полоса нормы. Нормы разных наборов бывают разными (другая лаборатория, другой возраст): тогда
		// полоса идёт ступенькой — у каждой точки своя норма, смена посередине между точками
		drawLine(grid, Offset(0f, bottom), Offset(size.width, bottom), strokeWidth = 1.dp.toPx())
		fun bandTop(g: com.example.openhealth.domain.ReferenceRange) = g.max?.let { y(it.toFloat()) }?.coerceIn(0f, bottom) ?: 0f
		fun bandLow(g: com.example.openhealth.domain.ReferenceRange) = g.min?.let { y(it.toFloat()) }?.coerceIn(0f, bottom) ?: bottom
		if (!sameNorm) {
			val xs = points.map { x(it.date.toEpochDay()) }
			points.forEachIndexed { i, p ->
				val g = p.zones?.green?.takeUnless { it.isEmpty } ?: return@forEachIndexed
				val left = if (i == 0) 0f else (xs[i - 1] + xs[i]) / 2
				val right = if (i == points.lastIndex) size.width - rightPad else (xs[i] + xs[i + 1]) / 2
				if (right > left) drawNormBand(Rect(left, bandTop(g), right, bandLow(g)), palette.green)
			}
		}
		if (green != null && !green.isEmpty) {
			val top = bandTop(green)
			val low = bandLow(green)
			if (sameNorm) drawNormBand(Rect(0f, top, size.width - rightPad, low), palette.green)
			listOf(green.max to top, green.min to low).forEach { (bound, yy) ->
				val layout = bound?.let { measurer.measure(formatAmount(it), normStyle) } ?: return@forEach
				drawText(layout, topLeft = Offset(size.width - rightPad + 6.dp.toPx(), (yy - layout.size.height / 2f).coerceIn(0f, bottom - layout.size.height)))
			}
		}

		val offsets = points.map { Offset(x(it.date.toEpochDay()), y(it.value.toFloat())) }
		val colors = points.map { it.color(palette, neutral) }
		drawZoneLine(offsets, colors, 3.dp.toPx(), green?.max?.takeIf { sameNorm }?.let { y(it.toFloat()) }, green?.min?.takeIf { sameNorm }?.let { y(it.toFloat()) })
		offsets.forEachIndexed { i, o ->
			if (i == offsets.lastIndex) {
				drawLine(grid, o, Offset(o.x, bottom), strokeWidth = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())))
				drawEndDot(o, colors[i], ring, 7.dp.toPx(), 2.5.dp.toPx())
			} else {
				drawEndDot(o, colors[i], ring, 4.dp.toPx(), 1.5.dp.toPx())
			}
		}

		// Даты первого и последнего значения
		val dateTop = bottom + 4.dp.toPx()
		firstDate?.let { drawText(measurer.measure(it, labelStyle), topLeft = Offset(0f, dateTop)) }
		if (last != first) lastDate?.let {
			val layout = measurer.measure(it, labelStyle)
			drawText(layout, topLeft = Offset((offsets.last().x - layout.size.width / 2f).coerceIn(0f, size.width - layout.size.width), dateTop))
		}
	}
}

/** Диапазон оси Y: значения и границы нормы плюс запас 15 %; почти плоская серия раздвигается на единицу. */
internal fun trendYRange(points: List<LabPoint>): Pair<Float, Float> {
	val all = points.flatMap { listOf(it.value) + listOfNotNull(it.zones?.green?.min, it.zones?.green?.max) }.map { it.toFloat() }
	if (all.isEmpty()) return 0f to 1f
	var lo = all.min()
	var hi = all.max()
	if (hi - lo < 1e-3f) {
		lo -= 1f
		hi += 1f
	}
	val pad = (hi - lo) * 0.15f
	return (lo - pad) to (hi + pad)
}
