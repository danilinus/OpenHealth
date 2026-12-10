package com.example.openhealth.ui.labs

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.openhealth.domain.LabFlag
import com.example.openhealth.domain.LabPoint

/**
 * Тренд параметра: плавная линия по датам, точки окрашены по положению относительно референса,
 * коридор нормы — плоской заливкой. Значения BigDecimal переводятся во Float только для отрисовки.
 */
@Composable
fun LabTrendChart(points: List<LabPoint>, modifier: Modifier = Modifier) {
	val line = MaterialTheme.colorScheme.primary
	// Коридор нормы — тем же зелёным, что зоны нормы на графиках сводки
	val corridor = com.example.openhealth.ui.theme.SuccessGreen.copy(alpha = 0.16f)
	val background = MaterialTheme.colorScheme.surfaceContainer
	val high = MaterialTheme.colorScheme.error
	val low = MaterialTheme.colorScheme.tertiary
	val normal = MaterialTheme.colorScheme.primary
	val yRange = remember(points) { trendYRange(points) }

	Canvas(modifier.height(180.dp)) {
		if (points.isEmpty()) return@Canvas
		val padX = 16.dp.toPx()
		val padY = 20.dp.toPx()
		val (lo, hi) = yRange
		val first = points.first().date.toEpochDay()
		val last = points.last().date.toEpochDay()

		fun x(day: Long): Float =
			if (last == first) size.width / 2 else padX + (day - first).toFloat() / (last - first) * (size.width - 2 * padX)

		fun y(value: Float): Float = padY + (hi - value) / (hi - lo) * (size.height - 2 * padY)

		// Коридор нормы: по точкам, где заданы обе границы.
		val bands = points.mapNotNull { p ->
			val min = p.refMin ?: return@mapNotNull null
			val max = p.refMax ?: return@mapNotNull null
			Triple(p.date.toEpochDay(), min.toFloat(), max.toFloat())
		}
		if (bands.size == 1) {
			val (_, min, max) = bands.single()
			drawRect(
				color = corridor,
				topLeft = Offset(padX, y(max)),
				size = Size(size.width - 2 * padX, y(min) - y(max)),
			)
		} else if (bands.size > 1) {
			val band = Path().apply {
				bands.forEachIndexed { i, (day, _, max) ->
					if (i == 0) moveTo(x(day), y(max)) else lineTo(x(day), y(max))
				}
				bands.asReversed().forEach { (day, min, _) -> lineTo(x(day), y(min)) }
				close()
			}
			drawPath(band, corridor)
		}

		val offsets = points.map { Offset(x(it.date.toEpochDay()), y(it.value.toFloat())) }
		if (offsets.size > 1) {
			drawPath(smoothPath(offsets), line, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
		}
		points.forEachIndexed { i, p ->
			val center = offsets[i]
			val color = when (p.flag) {
				LabFlag.ABOVE -> high
				LabFlag.BELOW -> low
				LabFlag.NORMAL, LabFlag.NO_REFERENCE -> normal
			}
			drawCircle(color = color, radius = 6.dp.toPx(), center = center)
			drawCircle(color = background, radius = 2.5.dp.toPx(), center = center)
		}
	}
}

/** Диапазон оси Y: значения и границы норм плюс запас 15 %; почти плоская серия раздвигается на единицу. */
internal fun trendYRange(points: List<LabPoint>): Pair<Float, Float> {
	val all = points.flatMap { listOfNotNull(it.value, it.refMin, it.refMax) }.map { it.toFloat() }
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
