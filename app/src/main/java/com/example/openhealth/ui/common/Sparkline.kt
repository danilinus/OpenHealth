package com.example.openhealth.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Полоса настораживающей зоны на мини-графике: значения от [from] до [to], цвет зоны [color]. */
data class ZoneStrip(val from: Float, val to: Float, val color: Color)

/** Точка мини-графика: [x] — время (дни, миллисекунды — что угодно возрастающее), [y] — значение, [color] — цвет зоны. */
data class SparkPoint(val x: Float, val y: Float, val color: Color)

/**
 * Ряд мини-графика: точки по времени и необязательная норма — полоса от [normMin] до [normMax] (одна граница — до края).
 * [pointNorms] — своя норма у каждой точки (min to max, `null` — нормы нет; анализы из разных лабораторий): если нормы
 * отличаются, полоса идёт по ним с наклонными переходами вместо одной полосы [normMin]..[normMax].
 */
data class SparkSeries(
	val points: List<SparkPoint>,
	val normMin: Float? = null,
	val normMax: Float? = null,
	val normColor: Color? = null,
	val pointNorms: List<Pair<Float?, Float?>?>? = null,
	/** Настораживающие зоны вокруг нормы: полосы от/до (`null` — до края) своим цветом, рисуются под нормой. */
	val zoneBands: List<ZoneStrip> = emptyList(),
) {
	val hasNorm: Boolean get() = normMin != null || normMax != null
	/** Нормы точек различаются — полоса рисуется по ним. */
	val variableNorm: Boolean get() = pointNorms != null && pointNorms.size == points.size && pointNorms.filterNotNull().distinct().size > 1
}

/**
 * Мини-график тренда: норма — мягкая полоса со штриховкой, линия окрашена зонами точек (переход цвета — плавный),
 * последняя точка — крупная, с ободком и тонкой линией вниз. Несколько рядов (давление) — на общей шкале.
 * Рисуется от края до края: его ставят внизу карточки или слева в строке списка.
 */
@Composable
fun Sparkline(series: List<SparkSeries>, modifier: Modifier = Modifier, lineWidth: Dp = 2.5.dp, dotRadius: Dp = 5.dp, guide: Boolean = true) {
	val ring = MaterialTheme.colorScheme.surfaceContainer
	val guideColor = MaterialTheme.colorScheme.outlineVariant
	val green = zonePalette().green
	val range = remember(series) { sparkRange(series) }
	Canvas(modifier) {
		val (xs, ys) = range ?: return@Canvas
		val dot = dotRadius.toPx()
		val ringWidth = 2.dp.toPx()
		val padTop = dot + ringWidth
		val padBottom = 4.dp.toPx()
		val right = size.width - dot - ringWidth - 2.dp.toPx()
		// Одна точка (или все в один день) — посередине, среди полосы нормы
		fun x(v: Float) = if (xs.endInclusive == xs.start) size.width / 2 else (v - xs.start) / (xs.endInclusive - xs.start) * right
		fun y(v: Float) = padTop + (ys.endInclusive - v) / (ys.endInclusive - ys.start) * (size.height - padTop - padBottom)

		// Жёлтая, оранжевая… зоны — штрихованными полосами под нормой
		series.forEach { s ->
			s.zoneBands.forEach { band ->
				val top = y(maxOf(band.from, band.to)).coerceIn(0f, size.height)
				val bottom = y(minOf(band.from, band.to)).coerceIn(0f, size.height)
				drawNormBand(Rect(0f, top, size.width, bottom), band.color)
			}
		}
		series.filter { it.variableNorm }.forEach { s ->
			val norms = s.pointNorms!!
			val normed = norms.indices.filter { norms[it] != null && (norms[it]!!.first != null || norms[it]!!.second != null) }
			if (normed.isEmpty()) return@forEach
			fun top(i: Int) = norms[i]!!.second?.let(::y)?.coerceIn(0f, size.height) ?: 0f
			fun low(i: Int) = norms[i]!!.first?.let(::y)?.coerceIn(0f, size.height) ?: size.height
			val edgeX = listOf(0f) + normed.map { x(s.points[it].x) } + size.width
			val idx = listOf(normed.first()) + normed + normed.last()
			drawNormBand(edgeX.zip(idx) { ex, i -> Offset(ex, top(i)) }, edgeX.zip(idx) { ex, i -> Offset(ex, low(i)) }, s.normColor ?: green)
		}
		series.filter { it.hasNorm && !it.variableNorm }.forEach { s ->
			val top = s.normMax?.let(::y)?.coerceIn(0f, size.height) ?: 0f
			val bottom = s.normMin?.let(::y)?.coerceIn(0f, size.height) ?: size.height
			drawNormBand(Rect(0f, top, size.width, bottom), s.normColor ?: green)
		}
		series.forEach { s ->
			val offsets = s.points.map { Offset(x(it.x), y(it.y)) }
			val fixed = !s.variableNorm
			drawZoneLine(offsets, s.points.map { it.color }, lineWidth.toPx(), s.normMax?.takeIf { fixed }?.let(::y), s.normMin?.takeIf { fixed }?.let(::y))
			val last = offsets.lastOrNull() ?: return@forEach
			if (guide) {
				drawLine(guideColor, Offset(last.x, last.y), Offset(last.x, size.height), strokeWidth = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx())))
			}
			drawEndDot(last, s.points.last().color, ring, dot, ringWidth)
		}
	}
}

/** Общие диапазоны времени и значений рядов: значения и границы норм плюс запас. `null` — точек нет. */
internal fun sparkRange(series: List<SparkSeries>): Pair<ClosedFloatingPointRange<Float>, ClosedFloatingPointRange<Float>>? {
	val points = series.flatMap { it.points }
	if (points.isEmpty()) return null
	val values = points.map { it.y } + series.flatMap { s ->
		listOfNotNull(s.normMin, s.normMax) + s.pointNorms.orEmpty().filterNotNull().flatMap { listOfNotNull(it.first, it.second) }
	}
	var lo = values.min()
	var hi = values.max()
	// Зоны вокруг нормы видны хотя бы краем: ось раздвигается к ним не больше чем на половину размаха
	val span = (hi - lo).coerceAtLeast(1e-3f)
	val floor = lo - span / 2
	val ceiling = hi + span / 2
	series.flatMap { it.zoneBands }.flatMap { listOf(it.from, it.to) }.forEach { v ->
		lo = minOf(lo, maxOf(v, floor))
		hi = maxOf(hi, minOf(v, ceiling))
	}
	if (hi - lo < 1e-3f) { lo -= 1f; hi += 1f }
	val pad = (hi - lo) * 0.12f
	return points.minOf { it.x }..points.maxOf { it.x } to (lo - pad)..(hi + pad)
}

/** Полоса нормы: мягкая заливка цвета [color] и диагональная штриховка поверх, по краям — тонкие линии. */
fun DrawScope.drawNormBand(rect: Rect, color: Color) {
	if (rect.height <= 0f) return
	drawRect(color.copy(alpha = 0.14f), rect.topLeft, rect.size)
	val step = 6.dp.toPx()
	val stroke = 1.dp.toPx()
	clipRect(rect.left, rect.top, rect.right, rect.bottom) {
		var start = rect.left - rect.height
		while (start < rect.right) {
			drawLine(color.copy(alpha = 0.32f), Offset(start, rect.bottom), Offset(start + rect.height, rect.top), strokeWidth = stroke)
			start += step
		}
	}
	drawLine(color.copy(alpha = 0.45f), Offset(rect.left, rect.top), Offset(rect.right, rect.top), strokeWidth = stroke)
	drawLine(color.copy(alpha = 0.45f), Offset(rect.left, rect.bottom), Offset(rect.right, rect.bottom), strokeWidth = stroke)
}

/**
 * Полоса нормы переменной ширины: верхняя граница — ломаная [tops], нижняя — [lows] (по одной вершине на x, слева
 * направо). Между вершинами границы идут наклонно, полоса остаётся цельной. Заливка и штриховка — как у [drawNormBand].
 */
fun DrawScope.drawNormBand(tops: List<Offset>, lows: List<Offset>, color: Color) {
	if (tops.size < 2 || tops.size != lows.size) return
	val area = Path().apply {
		moveTo(tops.first().x, tops.first().y)
		tops.drop(1).forEach { lineTo(it.x, it.y) }
		lows.asReversed().forEach { lineTo(it.x, it.y) }
		close()
	}
	drawPath(area, color.copy(alpha = 0.14f))
	val left = tops.first().x
	val right = tops.last().x
	val top = tops.minOf { it.y }
	val bottom = lows.maxOf { it.y }
	val height = bottom - top
	if (height > 0f) {
		val step = 6.dp.toPx()
		clipPath(area) {
			var start = left - height
			while (start < right) {
				drawLine(color.copy(alpha = 0.32f), Offset(start, bottom), Offset(start + height, top), strokeWidth = 1.dp.toPx())
				start += step
			}
		}
	}
	listOf(tops, lows).forEach { edge ->
		val path = Path().apply {
			moveTo(edge.first().x, edge.first().y)
			edge.drop(1).forEach { lineTo(it.x, it.y) }
		}
		drawPath(path, color.copy(alpha = 0.45f), style = Stroke(1.dp.toPx()))
	}
}

/**
 * Плавная линия через [points], каждый отрезок — градиентом от цвета начала к цвету конца: из зелёной зоны в жёлтую
 * линия желтеет постепенно. Кривая с монотонными касательными не выбегает выше и ниже соседних точек.
 */
fun DrawScope.drawZoneLine(points: List<Offset>, colors: List<Color>, width: Float, bandTop: Float? = null, bandBottom: Float? = null) {
	if (points.size < 2) return
	val tangents = monotoneTangents(points)
	for (i in 1 until points.size) {
		val a = points[i - 1]
		val b = points[i]
		val dx = (b.x - a.x) / 3
		val path = Path().apply {
			moveTo(a.x, a.y)
			cubicTo(a.x + dx, a.y + tangents[i - 1] * dx, b.x - dx, b.y - tangents[i] * dx, b.x, b.y)
		}
		val brush = if (colors[i - 1] == colors[i] || b.x - a.x < 1f) Brush.linearGradient(listOf(colors[i], colors[i]))
		else {
			// Цвет меняется там, где отрезок пересекает границу нормы; без нормы — плавно по всему отрезку
			val edge = listOfNotNull(bandTop, bandBottom).firstOrNull { (a.y - it) * (b.y - it) < 0f }
			val t = edge?.let { ((it - a.y) / (b.y - a.y)).coerceIn(0f, 1f) }
			if (t == null) Brush.horizontalGradient(listOf(colors[i - 1], colors[i]), startX = a.x, endX = b.x)
			else Brush.horizontalGradient(
				0f to colors[i - 1], (t - 0.12f).coerceAtLeast(0f) to colors[i - 1], (t + 0.12f).coerceAtMost(1f) to colors[i], 1f to colors[i],
				startX = a.x, endX = b.x,
			)
		}
		drawPath(path, brush, style = Stroke(width = width, cap = StrokeCap.Round))
	}
}

/** Крупная последняя точка: заливка цветом зоны и ободок цвета фона карточки. */
fun DrawScope.drawEndDot(center: Offset, color: Color, ring: Color, radius: Float, ringWidth: Float) {
	drawCircle(ring, radius + ringWidth, center)
	drawCircle(color, radius, center)
}

/** Касательные Фрича — Карлсона: монотонная кубическая интерполяция. */
private fun monotoneTangents(p: List<Offset>): FloatArray {
	val n = p.size
	val slopes = FloatArray(n - 1) { i -> val dx = p[i + 1].x - p[i].x; if (dx == 0f) 0f else (p[i + 1].y - p[i].y) / dx }
	val m = FloatArray(n)
	m[0] = slopes[0]
	m[n - 1] = slopes[n - 2]
	for (i in 1 until n - 1) m[i] = if (slopes[i - 1] * slopes[i] <= 0f) 0f else (slopes[i - 1] + slopes[i]) / 2
	for (i in 0 until n - 1) {
		if (slopes[i] == 0f) { m[i] = 0f; m[i + 1] = 0f; continue }
		val a = m[i] / slopes[i]
		val b = m[i + 1] / slopes[i]
		val s = a * a + b * b
		if (s > 9f) {
			val t = 3f / kotlin.math.sqrt(s)
			m[i] = t * a * slopes[i]
			m[i + 1] = t * b * slopes[i]
		}
	}
	return m
}
