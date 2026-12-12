package com.example.openhealth.ui.labs

import com.example.openhealth.ui.common.zonePalette
import com.example.openhealth.ui.common.drawZones
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.openhealth.domain.LabPoint

/**
 * Тренд параметра: плавная линия по датам, точки окрашены цветом своей зоны, за линией — зоны последней нормы
 * (зелёная, жёлтая, оранжевая, красная). Значения BigDecimal переводятся во Float только для отрисовки.
 */
@Composable
fun LabTrendChart(points: List<LabPoint>, modifier: Modifier = Modifier, compact: Boolean = false) {
	val line = MaterialTheme.colorScheme.primary
	val palette = zonePalette()
	val background = MaterialTheme.colorScheme.surfaceContainer
	val normal = MaterialTheme.colorScheme.primary
	val yRange = remember(points) { trendYRange(points) }
	// Норма меняется от бланка к бланку; за графиком — зоны последней
	val zones = remember(points) { points.lastOrNull { it.zones != null }?.zones }

	// Компактный — низкая полоска в карточке показателя: тот же рисунок, тоньше линия и меньше точки
	Canvas(modifier.height(if (compact) 48.dp else 180.dp)) {
		if (points.isEmpty()) return@Canvas
		val padX = (if (compact) 8.dp else 16.dp).toPx()
		val padY = (if (compact) 6.dp else 20.dp).toPx()
		val (lo, hi) = yRange
		val first = points.first().date.toEpochDay()
		val last = points.last().date.toEpochDay()

		fun x(day: Long): Float =
			if (last == first) size.width / 2 else padX + (day - first).toFloat() / (last - first) * (size.width - 2 * padX)

		fun y(value: Float): Float = padY + (hi - value) / (hi - lo) * (size.height - 2 * padY)

		zones?.let { drawZones(it, palette, ::y, 0f, size.width, 0f, size.height, all = true) }

		val offsets = points.map { Offset(x(it.date.toEpochDay()), y(it.value.toFloat())) }
		if (offsets.size > 1) {
			drawPath(smoothPath(offsets), line, style = Stroke(width = (if (compact) 2.dp else 3.dp).toPx(), cap = StrokeCap.Round))
		}
		points.forEachIndexed { i, p ->
			val center = offsets[i]
			val color = p.zone?.let(palette::of) ?: normal
			drawCircle(color = color, radius = (if (compact) 4.dp else 6.dp).toPx(), center = center)
			drawCircle(color = background, radius = (if (compact) 1.5.dp else 2.5.dp).toPx(), center = center)
		}
	}
}

/** Диапазон оси Y: значения и границы норм плюс запас 15 %; почти плоская серия раздвигается на единицу. */
internal fun trendYRange(points: List<LabPoint>): Pair<Float, Float> {
	val all = points.flatMap { listOf(it.value) + it.zones?.bounds.orEmpty() }.map { it.toFloat() }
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

/** Плавная кривая через точки: горизонтальные касательные в узлах, без выбросов между датами. */
private fun smoothPath(points: List<Offset>): Path = Path().apply {
	moveTo(points[0].x, points[0].y)
	for (i in 1 until points.size) {
		val a = points[i - 1]
		val b = points[i]
		val mid = (a.x + b.x) / 2
		cubicTo(mid, a.y, mid, b.y, b.x, b.y)
	}
}
