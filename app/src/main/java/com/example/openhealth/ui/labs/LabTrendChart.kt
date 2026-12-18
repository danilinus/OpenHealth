package com.example.openhealth.ui.labs

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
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
import kotlin.math.abs

/** Цвет точки анализа: цвет её зоны, без нормы — [neutral]. */
private fun LabPoint.color(palette: ZonePalette, neutral: Color): Color = zone?.let(palette::of) ?: neutral

/** Мини-график показателя: линия цветами зон и полоса нормы — по нормам самих значений, как в [LabTrendChart]. */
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
			pointNorms = p.points.map { pt -> pt.zones?.green?.takeUnless { it.isEmpty }?.let { it.min?.toFloat() to it.max?.toFloat() } },
			// Зоны на мини-графике — одной полосой, поэтому только если зоны у всех значений одни и те же
			zoneBands = p.points.mapNotNull { it.zones }.distinct().singleOrNull()?.let { zoneStrips(it, palette) }.orEmpty(),
		)
	}
	Sparkline(listOf(series), modifier, lineWidth, dotRadius, guide)
}

/** Полосы настораживающих зон над и под нормой [zones] (красная, внешняя, не закрашивается). */
private fun zoneStrips(zones: com.example.openhealth.domain.ReferenceZones?, palette: ZonePalette): List<com.example.openhealth.ui.common.ZoneStrip> {
	if (zones == null || zones.isEmpty) return emptyList()
	val ranges = listOf(zones.green) + zones.effective
	val n = zones.outer.size
	return (0 until n).flatMap { level ->
		val color = palette.of(com.example.openhealth.domain.Zone(level + 1, n))
		val inner = ranges[level]
		val outer = ranges[level + 1]
		listOfNotNull(
			if (inner.max != null && outer.max != null && outer.max!! > inner.max!!) com.example.openhealth.ui.common.ZoneStrip(inner.max!!.toFloat(), outer.max!!.toFloat(), color) else null,
			if (inner.min != null && outer.min != null && outer.min!! < inner.min!!) com.example.openhealth.ui.common.ZoneStrip(outer.min!!.toFloat(), inner.min!!.toFloat(), color) else null,
		)
	}
}

/**
 * Подробный тренд параметра (в окне показателя). Полоса нормы со штриховкой строится по нормам самих значений: если
 * нормы наборов разные, границы между точками идут наклонно, полоса цельная. Справа — последнее значение и границы
 * последней нормы (подписи раздвигаются, если не помещаются). Линия цветами зон, точки на каждом значении, последняя —
 * крупная; снизу даты первого и последнего значения.
 *
 * Палец, проведённый по графику (или касание), выбирает ближайшее значение: [selected] — его индекс в [points],
 * [onSelect] сообщает выбор (повторное касание той же точки снимает его). Над графиком — подсказка со значением и датой.
 * BigDecimal переводится во Float только для отрисовки.
 */
@Composable
fun LabTrendChart(
	points: List<LabPoint>,
	modifier: Modifier = Modifier,
	unit: String = "",
	selected: Int? = null,
	onSelect: ((Int?) -> Unit)? = null,
) {
	val palette = zonePalette()
	val colors = MaterialTheme.colorScheme
	val neutral = colors.primary
	val ring = colors.surfaceContainerLow
	val grid = colors.outlineVariant
	val labelStyle = MaterialTheme.typography.labelSmall.copy(color = colors.onSurfaceVariant)
	val normStyle = labelStyle.copy(color = palette.green)
	val valueStyle = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
	val tipStyle = MaterialTheme.typography.labelMedium.copy(color = colors.inverseOnSurface)
	val tipBackground = colors.inverseSurface
	val selectLine = colors.onSurfaceVariant
	val measurer = rememberTextMeasurer()
	val yRange = remember(points) { trendYRange(points) }
	val green = remember(points) { points.lastOrNull { it.zones != null }?.zones?.green }
	val sameNorm = remember(points) { points.mapNotNull { it.zones?.green }.map { it.min?.stripTrailingZeros() to it.max?.stripTrailingZeros() }.distinct().size <= 1 }
	val firstDate = points.firstOrNull()?.let { formatDate(it.date) }
	val lastDate = points.lastOrNull()?.let { formatDate(it.date) }
	// Координаты x точек с последней отрисовки — по ним палец находит ближайшее значение
	val xs = remember(points) { FloatArray(points.size) }
	val current = rememberUpdatedState(selected)
	val select = rememberUpdatedState(onSelect)
	fun nearest(x: Float): Int? = xs.indices.minByOrNull { abs(xs[it] - x) }

	val touch = if (onSelect == null) Modifier else Modifier
		.pointerInput(points) {
			detectTapGestures { pos ->
				val i = nearest(pos.x)
				select.value?.invoke(if (i == current.value) null else i)
			}
		}
		.pointerInput(points) {
			detectHorizontalDragGestures(
				onDragStart = { pos -> select.value?.invoke(nearest(pos.x)) },
			) { change, _ ->
				change.consume()
				nearest(change.position.x)?.let { if (it != current.value) select.value?.invoke(it) }
			}
		}

	Canvas(modifier.height(if (onSelect != null) 228.dp else 200.dp).then(touch)) {
		if (points.isEmpty()) return@Canvas
		val labelsHeight = 20.dp.toPx()
		val padX = 10.dp.toPx()
		val padTop = if (onSelect != null) 36.dp.toPx() else 12.dp.toPx()
		val bottom = size.height - labelsHeight
		val (lo, hi) = yRange
		val first = points.first().date.toEpochDay()
		val last = points.last().date.toEpochDay()
		val lastPoint = points.last()
		val lastColor = lastPoint.color(palette, neutral)

		// Подписи справа: последнее значение и границы последней нормы
		val valueLabel = measurer.measure(formatAmount(lastPoint.value), valueStyle.copy(color = lastColor))
		val normLabels = listOfNotNull(green?.max, green?.min).map { it to measurer.measure(formatAmount(it), normStyle) }
		val rightPad = (normLabels.map { it.second } + valueLabel).maxOf { it.size.width } + 8.dp.toPx()
		val plotRight = size.width - rightPad - padX
		fun x(day: Long): Float = if (last == first) (padX + plotRight) / 2 else padX + (day - first).toFloat() / (last - first) * (plotRight - padX)
		fun y(value: Float): Float = padTop + (hi - value) / (hi - lo) * (bottom - padTop - 6.dp.toPx())
		points.forEachIndexed { i, p -> if (i < xs.size) xs[i] = x(p.date.toEpochDay()) }

		drawLine(grid, Offset(0f, bottom), Offset(size.width, bottom), strokeWidth = 1.dp.toPx())
		// Настораживающие зоны (жёлтая, оранжевая…) — штрихованными полосами своего цвета над и под нормой; красная — всё, что за ними,
		// не закрашивается. Границы — по зонам каждой точки, как у полосы нормы
		val outerCount = points.maxOf { it.zones?.outer?.size ?: 0 }
		for (level in 0 until outerCount) {
			val color = palette.of(com.example.openhealth.domain.Zone(level + 1, outerCount))
			for (upper in listOf(true, false)) {
				// Края полосы у точки: внешняя граница зоны и граница зоны внутри неё; нет полосы — null
				fun strip(p: LabPoint): Pair<Float, Float>? {
					val z = p.zones ?: return null
					if (z.isEmpty || level >= z.outer.size) return null
					val ranges = listOf(z.green) + z.effective
					val outerBound = (if (upper) ranges[level + 1].max else ranges[level + 1].min) ?: return null
					val innerBound = (if (upper) ranges[level].max else ranges[level].min) ?: return null
					// Полоса — только снаружи зоны внутри неё: норма бланка бывает шире зон профиля, тогда полосы нет
					if (if (upper) outerBound <= innerBound else outerBound >= innerBound) return null
					return y(outerBound.toFloat()).coerceIn(0f, bottom) to y(innerBound.toFloat()).coerceIn(0f, bottom)
				}
				// У значения без этой зоны полоса сходится в ноль на границе нормы (зоны внутри): от соседнего значения
				// с зоной её край идёт наклонно к этой границе, как у полосы нормы
				fun closed(p: LabPoint): Pair<Float, Float>? {
					val z = p.zones ?: return null
					if (z.isEmpty) return null
					val ranges = listOf(z.green) + z.effective
					val bound = ranges[minOf(level, ranges.lastIndex)].let { if (upper) it.max else it.min } ?: return null
					val yb = y(bound.toFloat()).coerceIn(0f, bottom)
					return yb to yb
				}
				val own = points.map(::strip)
				val strips = own.mapIndexed { k, s ->
					s ?: if (own.getOrNull(k - 1) != null || own.getOrNull(k + 1) != null) closed(points[k]) else null
				}
				val px = points.map { x(it.date.toEpochDay()) }
				val plotEnd = size.width - rightPad
				// Полоса идёт через значения, у которых эта зона есть, и сходится к соседним без неё;
				// у крайних значений графика — до края
				var i = 0
				while (i < points.size) {
					if (strips[i] == null) { i++; continue }
					var j = i
					while (j + 1 < points.size && strips[j + 1] != null) j++
					// Внутри графика кусок кончается на своём значении; одиночное значение без соседей с нормой — узкая
					// полоса в четверть расстояния до соседей
					val single = i == j
					val from = if (i == 0) 0f else if (single) px[i] - (px[i] - px[i - 1]) / 4 else px[i]
					val to = if (j == points.lastIndex) plotEnd else if (single) px[j] + (px[j + 1] - px[j]) / 4 else px[j]
					val edges = listOf(from to strips[i]!!) + (i..j).map { k -> px[k] to strips[k]!! } + (to to strips[j]!!)
					// Та же заливка со штриховкой, что у нормы, — цветом зоны
					drawNormBand(
						edges.map { (ex, s) -> Offset(ex, minOf(s.first, s.second)) },
						edges.map { (ex, s) -> Offset(ex, maxOf(s.first, s.second)) },
						color,
					)
					i = j + 1
				}
			}
		}
		// Полоса нормы по нормам точек; без верхней границы — до верха, без нижней — до базовой линии
		val normed = points.indices.filter { points[it].zones?.green?.isEmpty == false }
		if (normed.isNotEmpty()) {
			fun top(i: Int) = points[i].zones?.green?.max?.let { y(it.toFloat()) }?.coerceIn(0f, bottom) ?: 0f
			fun low(i: Int) = points[i].zones?.green?.min?.let { y(it.toFloat()) }?.coerceIn(0f, bottom) ?: bottom
			val edgeX = listOf(0f) + normed.map { x(points[it].date.toEpochDay()) } + (size.width - rightPad)
			val idx = listOf(normed.first()) + normed + normed.last()
			drawNormBand(
				edgeX.zip(idx) { ex, i -> Offset(ex, top(i)) },
				edgeX.zip(idx) { ex, i -> Offset(ex, low(i)) },
				palette.green,
			)
		}

		val offsets = points.map { Offset(x(it.date.toEpochDay()), y(it.value.toFloat())) }
		val pointColors = points.map { it.color(palette, neutral) }
		drawZoneLine(offsets, pointColors, 3.dp.toPx(), green?.max?.takeIf { sameNorm }?.let { y(it.toFloat()) }, green?.min?.takeIf { sameNorm }?.let { y(it.toFloat()) })

		// Выбранное пальцем значение: вертикальная линия через весь график
		val sel = selected?.takeIf { it in points.indices }
		if (sel != null) drawLine(selectLine, Offset(offsets[sel].x, padTop - 4.dp.toPx()), Offset(offsets[sel].x, bottom), strokeWidth = 1.5.dp.toPx())
		offsets.forEachIndexed { i, o ->
			when {
				i == sel -> drawEndDot(o, pointColors[i], ring, 7.dp.toPx(), 2.5.dp.toPx())
				i == offsets.lastIndex -> {
					if (sel == null) drawLine(grid, o, Offset(o.x, bottom), strokeWidth = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())))
					drawEndDot(o, pointColors[i], ring, if (sel == null) 7.dp.toPx() else 5.dp.toPx(), 2.dp.toPx())
				}
				else -> drawEndDot(o, pointColors[i], ring, 4.dp.toPx(), 1.5.dp.toPx())
			}
		}

		// Подписи справа раздвигаются по вертикали, чтобы не наслаиваться при узкой норме
		val labels: List<Pair<TextLayoutResult, Float>> =
			normLabels.map { (bound, layout) -> layout to y(bound.toFloat()) } + (valueLabel to offsets.last().y)
		val tops = spreadLabels(labels.map { it.second }, labels.map { it.first.size.height.toFloat() }, 0f, bottom)
		labels.forEachIndexed { i, (layout, _) -> drawText(layout, topLeft = Offset(size.width - rightPad + 6.dp.toPx(), tops[i])) }

		// Подсказка над выбранным значением
		if (sel != null) {
			val p = points[sel]
			val text = listOf(
				listOf(formatAmount(p.value), unit).filter { it.isNotBlank() }.joinToString(" "),
				formatDate(p.date),
			).joinToString(" · ")
			val tip = measurer.measure(text, tipStyle)
			val padH = 8.dp.toPx()
			val padV = 4.dp.toPx()
			val w = tip.size.width + padH * 2
			val h = tip.size.height + padV * 2
			val left = (offsets[sel].x - w / 2).coerceIn(0f, (size.width - w).coerceAtLeast(0f))
			val top = (padTop - h - 6.dp.toPx()).coerceAtLeast(0f)
			drawRoundRect(tipBackground, Offset(left, top), Size(w, h), CornerRadius(h / 2))
			drawText(tip, topLeft = Offset(left + padH, top + padV))
		}

		// Даты первого и последнего значения
		val dateTop = bottom + 4.dp.toPx()
		firstDate?.let {
			val layout = measurer.measure(it, labelStyle)
			// Одно значение (или все в один день) — дата под точкой посередине
			val left = if (last == first) (offsets.first().x - layout.size.width / 2f).coerceIn(0f, size.width - layout.size.width) else 0f
			drawText(layout, topLeft = Offset(left, dateTop))
		}
		if (last != first) lastDate?.let {
			val layout = measurer.measure(it, labelStyle)
			drawText(layout, topLeft = Offset((offsets.last().x - layout.size.width / 2f).coerceIn(0f, size.width - layout.size.width), dateTop))
		}
	}
}

/**
 * Раскладка подписей по вертикали: каждая хочет стоять центром на [centers], высоты — [heights]. Подписи не
 * наслаиваются и остаются в [minTop]..[maxBottom] (если помещаются); порядок по высоте сохраняется. Возвращает верх
 * каждой подписи в исходном порядке.
 */
internal fun spreadLabels(centers: List<Float>, heights: List<Float>, minTop: Float, maxBottom: Float): List<Float> {
	val order = centers.indices.sortedBy { centers[it] }
	val tops = FloatArray(centers.size)
	var next = minTop
	order.forEach { i ->
		tops[i] = maxOf(centers[i] - heights[i] / 2, next)
		next = tops[i] + heights[i]
	}
	// Вылезли снизу — поднимаем с конца
	var limit = maxBottom
	order.asReversed().forEach { i ->
		if (tops[i] + heights[i] > limit) tops[i] = limit - heights[i]
		limit = tops[i]
	}
	return tops.toList()
}

/** Диапазон оси Y: значения и границы нормы плюс запас 15 %; почти плоская серия раздвигается на единицу. */
internal fun trendYRange(points: List<LabPoint>): Pair<Float, Float> {
	val all = points.flatMap { listOf(it.value) + listOfNotNull(it.zones?.green?.min, it.zones?.green?.max) }.map { it.toFloat() }
	if (all.isEmpty()) return 0f to 1f
	var lo = all.min()
	var hi = all.max()
	// Настораживающие зоны последней нормы видны хотя бы краем: ось раздвигается к ним, но не больше чем на половину
	// размаха значений и нормы с каждой стороны, чтобы сами значения не сжались
	val span = (hi - lo).coerceAtLeast(1e-3f)
	val floor = lo - span / 2
	val ceiling = hi + span / 2
	points.lastOrNull { it.zones != null }?.zones?.effective?.forEach { r ->
		r.min?.toFloat()?.let { lo = minOf(lo, maxOf(it, floor)) }
		r.max?.toFloat()?.let { hi = maxOf(hi, minOf(it, ceiling)) }
	}
	if (hi - lo < 1e-3f) {
		lo -= 1f
		hi += 1f
	}
	val pad = (hi - lo) * 0.15f
	return (lo - pad) to (hi + pad)
}
