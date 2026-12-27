package com.example.openhealth.ui.summary

import com.example.openhealth.ui.common.drawEndDot
import com.example.openhealth.ui.common.drawNormBand
import com.example.openhealth.ui.common.drawZoneLine

import com.example.openhealth.ui.common.formatAmount
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.openhealth.domain.DayCount
import com.example.openhealth.domain.DayMark
import androidx.compose.ui.unit.sp
import com.example.openhealth.domain.FieldSeries
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/**
 * Сетка дней препарата: кружок на каждый день периода. Галочка — всё принято, крестик — пропуск, дуга с числом —
 * принята часть, контур — день ещё идёт (принятое тоже дугой), точка — по графику приёма не было. [columns] — дней в строке.
 */
@Composable
internal fun DayGrid(
	days: List<Pair<LocalDate, DayMark>>,
	columns: Int,
	showLabels: Boolean,
	modifier: Modifier = Modifier,
	/** Сколько приёмов в день запланировано и выполнено: при нескольких над галочкой пишется «выполнено/всего». */
	counts: Map<LocalDate, DayCount> = emptyMap(),
) {
	val rows = days.chunked(columns)
	BoxWithConstraints(modifier.fillMaxWidth()) {
		val gap = 6.dp
		val cell = ((maxWidth - gap * (columns - 1)) / columns).coerceAtMost(44.dp)
		Column(verticalArrangement = Arrangement.spacedBy(gap)) {
			rows.forEach { row ->
				Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
					row.forEach { (date, mark) ->
						Column(horizontalAlignment = Alignment.CenterHorizontally) {
							DayCell(mark, cell, counts[date])
							if (showLabels) {
								Text(
									date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
									style = MaterialTheme.typography.labelSmall,
									color = MaterialTheme.colorScheme.onSurfaceVariant,
									textAlign = TextAlign.Center,
									modifier = Modifier.width(cell),
								)
							}
						}
					}
				}
			}
		}
	}
}

/** Значок отметки; при нескольких приёмах в день он меньше, а над ним — маленькое «выполнено/всего». */
/**
 * Дни периода: до двух недель — кружки с галочками (как раньше), дольше — столбики выполнения (высота столбика — доля
 * выполненного за день) и под ними три итога: процент, серия без пропусков и число пропусков.
 */
@Composable
internal fun DaysView(overview: com.example.openhealth.domain.MedicationOverview, length: Int, modifier: Modifier = Modifier, showStats: Boolean = true) {
	if (length <= 14) {
		DayGrid(overview.days, columns = 7, showLabels = length <= 7, counts = overview.counts, modifier = modifier)
		return
	}
	val colors = MaterialTheme.colorScheme
	Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
		AdherenceBars(overview.days, overview.counts)
		Row(Modifier.fillMaxWidth()) {
			Text(com.example.openhealth.ui.common.formatShortDate(overview.days.first().first), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, modifier = Modifier.weight(1f))
			Text(com.example.openhealth.ui.common.formatShortDate(overview.days.last().first), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
		}
		if (showStats) Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
			val percent = if (overview.planned > 0) "${overview.taken * 100 / overview.planned}%" else "—"
			Stat(percent, androidx.compose.ui.res.stringResource(com.example.openhealth.R.string.summary_done), colors.primary, Modifier.weight(1f))
			Stat(
				androidx.compose.ui.res.stringResource(com.example.openhealth.R.string.summary_streak_value, com.example.openhealth.domain.PeriodOverview.streak(overview.days)),
				androidx.compose.ui.res.stringResource(com.example.openhealth.R.string.summary_streak),
				colors.onSurface,
				Modifier.weight(1f),
			)
			Stat(
				overview.failed.toString(),
				androidx.compose.ui.res.stringResource(com.example.openhealth.R.string.summary_missed_caption),
				if (overview.failed > 0) colors.error else colors.onSurface,
				Modifier.weight(1f),
			)
		}
	}
}

@Composable
private fun Stat(value: String, caption: String, color: Color, modifier: Modifier) {
	Column(modifier.fillMaxHeight().clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 12.dp, vertical = 8.dp)) {
		Text(value, style = MaterialTheme.typography.titleMediumEmphasized, color = color, maxLines = 1)
		Text(caption, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
	}
}

/**
 * Столбик на каждый день: полный — всё принято, неполный — часть, красный огрызок — пропуск, точка — день ещё идёт и
 * ничего не принято; идущий день с принятыми приёмами — доля принятого основным цветом (1 из 2 — половина).
 */
@Composable
private fun AdherenceBars(days: List<Pair<LocalDate, DayMark>>, counts: Map<LocalDate, com.example.openhealth.domain.DayCount>) {
	val colors = MaterialTheme.colorScheme
	val track = colors.surfaceContainerHigh
	Canvas(Modifier.fillMaxWidth().height(64.dp)) {
		val n = days.size.coerceAtLeast(1)
		val gap = if ((size.width / n) > 4.dp.toPx()) 2.dp.toPx() else 0f
		val barW = (size.width - gap * (n - 1)) / n
		val radius = androidx.compose.ui.geometry.CornerRadius((barW / 2).coerceAtMost(3.dp.toPx()))
		days.forEachIndexed { i, (date, mark) ->
			val x = i * (barW + gap)
			drawRoundRect(track, Offset(x, 0f), androidx.compose.ui.geometry.Size(barW, size.height), radius)
			val count = counts[date]
			val (fraction, color) = when (mark) {
				DayMark.TAKEN -> 1f to colors.primary
				DayMark.PARTIAL -> (count?.share ?: 0.5f).coerceIn(0.1f, 0.9f) to colors.tertiary
				DayMark.MISSED, DayMark.SKIPPED -> 0.22f to colors.outline
				DayMark.PENDING -> if (count != null && count.done > 0 && count.planned > 0) {
					count.share.coerceAtLeast(0.1f) to colors.primary
				} else {
					0.1f to colors.outline
				}
				DayMark.NONE -> 0f to Color.Transparent
			}
			if (fraction > 0f) {
				val h = size.height * fraction
				drawRoundRect(color, Offset(x, size.height - h), androidx.compose.ui.geometry.Size(barW, h), radius)
			}
		}
	}
}

@Composable
private fun MarkWithCount(icon: androidx.compose.ui.graphics.vector.ImageVector?, tint: Color, count: DayCount?, size: Dp, iconSize: Dp) {
	if (count != null && count.planned > 1 && size >= 28.dp) {
		Column(horizontalAlignment = Alignment.CenterHorizontally) {
			Text("${count.done}/${count.planned}", fontSize = 9.sp, lineHeight = 10.sp, color = tint, maxLines = 1)
			if (icon == null) com.example.openhealth.ui.common.MissedMark(tint, size * 0.36f) else Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.36f))
		}
	} else if (count != null && count.repeats > 1 && icon != null && size >= 28.dp) {
		// Сделано несколько раз при одном плановом (или без плана): число сбоку от галочки
		Row(verticalAlignment = Alignment.CenterVertically) {
			Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.36f))
			Text("×${count.repeats}", fontSize = 9.sp, lineHeight = 10.sp, color = tint, maxLines = 1, softWrap = false)
		}
	} else {
		if (icon == null) com.example.openhealth.ui.common.MissedMark(tint, iconSize) else Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(iconSize))
	}
}

@Composable
private fun DayCell(mark: DayMark, size: Dp, count: DayCount? = null) {
	val colors = MaterialTheme.colorScheme
	val iconSize = size * 0.6f
	Box(Modifier.size(size), contentAlignment = Alignment.Center) {
		when (mark) {
			DayMark.TAKEN -> Box(Modifier.size(size).clip(CircleShape).background(colors.primary), contentAlignment = Alignment.Center) {
				MarkWithCount(Icons.Default.Check, colors.onPrimary, count, size, iconSize)
			}
			DayMark.MISSED -> Box(Modifier.size(size).clip(CircleShape).background(colors.surfaceContainerHighest), contentAlignment = Alignment.Center) {
				MarkWithCount(null, colors.onSurfaceVariant, count, size, iconSize)
			}
			DayMark.SKIPPED -> Box(Modifier.size(size).clip(CircleShape).background(colors.surfaceContainerHighest), contentAlignment = Alignment.Center) {
				MarkWithCount(Icons.Default.Close, colors.onSurfaceVariant, count, size, iconSize)
			}
			DayMark.PARTIAL -> ShareRing(count, size, track = colors.errorContainer, fill = colors.surfaceContainerHighest)
			DayMark.PENDING -> if (count != null && count.done > 0) {
				ShareRing(count, size, track = colors.outlineVariant, fill = Color.Transparent)
			} else {
				Box(Modifier.size(size).border(2.dp, colors.outline, CircleShape))
			}
			DayMark.NONE -> Box(Modifier.size(size / 5).clip(CircleShape).background(colors.outlineVariant))
		}
	}
}

/** День, принятый частично: дуга от верха по часовой стрелке — доля принятого, внутри «принято/всего». */
@Composable
private fun ShareRing(count: DayCount?, size: Dp, track: Color, fill: Color) {
	val colors = MaterialTheme.colorScheme
	Box(Modifier.size(size), contentAlignment = Alignment.Center) {
		Canvas(Modifier.size(size)) {
			val width = 4.dp.toPx()
			val inset = width / 2
			val arc = androidx.compose.ui.geometry.Size(this.size.width - width, this.size.height - width)
			if (fill != Color.Transparent) drawCircle(fill)
			drawCircle(track, radius = this.size.minDimension / 2 - inset, style = Stroke(width))
			drawArc(colors.primary, startAngle = -90f, sweepAngle = 360f * (count?.share ?: 0.5f), useCenter = false, topLeft = Offset(inset, inset), size = arc, style = Stroke(width))
		}
		if (count != null) Text("${count.done}/${count.planned}", fontSize = 11.sp, lineHeight = 12.sp, color = colors.onSurface, maxLines = 1, softWrap = false)
	}
}

/** Цвета рядов: первый — основной, затем вторичный и третичный (давление: верхнее, нижнее, пульс). */
@Composable
internal fun seriesColors(): List<Color> = MaterialTheme.colorScheme.let { listOf(it.primary, it.tertiary, it.secondary, it.error) }

/**
 * График записей за период [fromMillis]..[toMillis]: по линии на каждое числовое поле, ось значений слева, даты снизу.
 * Касание или движение пальцем по графику показывает значения ближайшей записи: вертикальная линия, увеличенные точки и
 * карточка с датой и значениями. BigDecimal переводится во Float только для отрисовки.
 */
@Composable
internal fun RecordChart(
	series: List<FieldSeries>,
	fromMillis: Long,
	toMillis: Long,
	modifier: Modifier = Modifier,
	/**
	 * Зоны референса каждой линии по порядку [series]; `null` — нормы нет. У единственной линии с нормой за графиком все
	 * зоны (зелёная, жёлтая, оранжевая, красная), у нескольких — только нормы; точки вне нормы окрашены цветом зоны.
	 */
	zones: List<com.example.openhealth.domain.ReferenceZones?> = emptyList(),
	/** Высота рисунка графика. */
	height: Dp = 200.dp,
	/** Подпись над графиком вместо подсказки «Коснитесь графика…» (пока ничего не выбрано). */
	caption: String? = null,
) {
	val colors = seriesColors()
	val grid = MaterialTheme.colorScheme.outlineVariant
	val labelStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
	val cursor = MaterialTheme.colorScheme.outline
	val background = MaterialTheme.colorScheme.surfaceContainer
	val measurer = rememberTextMeasurer()
	val zone = remember { java.time.ZoneId.systemDefault() }
	val dayFormat = remember { com.example.openhealth.ui.common.localFormat("d MMM", "dMMM") }
	val palette = com.example.openhealth.ui.common.zonePalette()
	val range = remember(series, zones) {
		// Границы нормы входят в масштаб: зона видна, даже если значения пока далеко от неё
		val bounds = zones.filterNotNull().flatMap { it.bounds }.map { it.toFloat() }
		val all = series.flatMap { s -> s.points.map { it.value.toFloat() } } + bounds
		var lo = all.minOrNull() ?: 0f
		var hi = all.maxOrNull() ?: 1f
		if (hi - lo < 1e-3f) { lo -= 1f; hi += 1f }
		val pad = (hi - lo) * 0.12f
		(lo - pad) to (hi + pad)
	}
	val times = remember(series) { series.flatMap { s -> s.points.map { it.at } }.distinct().sorted() }
	var selected by remember(series) { mutableStateOf<Long?>(null) }
	val span = (toMillis - fromMillis).coerceAtLeast(1L).toFloat()

	fun nearest(x: Float, left: Float, right: Float): Long? {
		val t = fromMillis + ((x - left) / (right - left).coerceAtLeast(1f)).coerceIn(0f, 1f) * span
		return times.minByOrNull { kotlin.math.abs(it - t) }
	}

	Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
		// Значения выбранной записи — над графиком, а не поверх него; повторное касание той же точки снимает выбор
		Box(Modifier.fillMaxWidth().heightIn(min = 40.dp), contentAlignment = Alignment.CenterStart) {
			val at = selected
			if (at == null) {
				Text(
					caption ?: stringResource(com.example.openhealth.R.string.chart_hint),
					style = MaterialTheme.typography.labelMedium,
					color = MaterialTheme.colorScheme.onSurfaceVariant,
				)
			} else {
				val moment = java.time.Instant.ofEpochMilli(at).atZone(zone).toLocalDateTime()
				Column {
					Text(
						moment.toLocalDate().format(dayFormat) + ", " + com.example.openhealth.ui.common.formatTime(moment.toLocalTime()),
						style = MaterialTheme.typography.labelMedium,
						color = MaterialTheme.colorScheme.onSurfaceVariant,
					)
					@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
					androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
						series.forEachIndexed { i, s ->
							val point = s.points.firstOrNull { it.at == at } ?: return@forEachIndexed
							Text(
								listOfNotNull(com.example.openhealth.ui.common.formatAmount(point.value), s.field.unit).joinToString(" "),
								style = MaterialTheme.typography.titleSmall,
								color = colors[i % colors.size],
							)
						}
					}
				}
			}
		}
		Canvas(
			Modifier
				.fillMaxWidth()
				.height(height)
				.pointerInput(times, fromMillis, toMillis) {
					detectTapGestures {
						val hit = nearest(it.x, 40.dp.toPx(), size.width - 10.dp.toPx())
						selected = if (hit == selected) null else hit
					}
				}
				.pointerInput(times, fromMillis, toMillis) {
					detectHorizontalDragGestures(onDragStart = { selected = nearest(it.x, 40.dp.toPx(), size.width - 10.dp.toPx()) }) { change, _ ->
						change.consume()
						selected = nearest(change.position.x, 40.dp.toPx(), size.width - 10.dp.toPx())
					}
				},
		) {
			val (lo, hi) = range
			val left = 40.dp.toPx()
			val right = size.width - 10.dp.toPx()
			val top = 8.dp.toPx()
			val bottom = size.height - 22.dp.toPx()
			fun x(at: Long) = left + (at - fromMillis) / span * (right - left)
			fun y(v: Float) = top + (hi - v) / (hi - lo) * (bottom - top)
			val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
			// Сетка и подписи значений по высоте
			val steps = 4
			for (k in 0..steps) {
				val value = hi - (hi - lo) * k / steps
				val yy = top + (bottom - top) * k / steps
				drawLine(grid, Offset(left, yy), Offset(right, yy), strokeWidth = 1.dp.toPx(), pathEffect = dash)
				val text = measurer.measure(axisLabel(value, hi - lo), labelStyle)
				drawText(text, topLeft = Offset(left - text.size.width - 6.dp.toPx(), yy - text.size.height / 2f))
			}
			// Подписи дат под графиком
			for (k in 0..3) {
				val at = fromMillis + (span * k / 3).toLong()
				val text = measurer.measure(java.time.Instant.ofEpochMilli(at).atZone(zone).toLocalDate().format(dayFormat), labelStyle)
				val xx = (x(at) - text.size.width / 2f).coerceIn(0f, size.width - text.size.width)
				drawText(text, topLeft = Offset(xx, bottom + 4.dp.toPx()))
			}
			// Нормы — полосами со штриховкой
			zones.filterNotNull().filter { !it.isEmpty }.forEach { z -> normBand(z, ::y, left, right, top, bottom, palette.green) }
			selected?.let { drawLine(cursor, Offset(x(it), top), Offset(x(it), bottom), strokeWidth = 1.5.dp.toPx()) }
			val dense = times.size > 16
			series.forEachIndexed { i, s ->
				val color = colors[i % colors.size]
				val lineZones = zones.getOrNull(i)
				val pts = s.points.map { Offset(x(it.at), y(it.value.toFloat())) }
				val dots = s.points.map { zoneColor(lineZones, it.value, palette, color) }
				zoneLine(pts, dots, lineZones, ::y, 3.dp.toPx())
				pts.forEachIndexed { index, center ->
					val point = s.points[index]
					when {
						index == pts.lastIndex -> {
							drawLine(grid, center, Offset(center.x, bottom), strokeWidth = 1.dp.toPx(), pathEffect = dash)
							drawEndDot(center, dots[index], background, if (point.at == selected) 7.dp.toPx() else 6.dp.toPx(), 2.5.dp.toPx())
						}
						point.at == selected -> drawEndDot(center, dots[index], background, 6.dp.toPx(), 2.dp.toPx())
						!dense -> drawEndDot(center, dots[index], background, 3.5.dp.toPx(), 1.5.dp.toPx())
					}
				}
			}
		}
		// У единственной линии — начало и последнее значение периода и изменение, как «было → стало»
		val single = series.singleOrNull()?.takeIf { it.points.size > 1 }
		if (single != null) StartToNow(single, colors[0])
	}
}

/** «Начало 71,4 кг · +1,5 кг · Последнее 72,9 кг»: первое и последнее значение ряда за период. */
@Composable
private fun StartToNow(series: FieldSeries, color: Color) {
	val first = series.points.minBy { it.at }.value
	val last = series.points.maxBy { it.at }.value
	val unit = series.field.unit?.let { " $it" }.orEmpty()
	val delta = last - first
	val labelStyle = MaterialTheme.typography.labelMedium
	val muted = MaterialTheme.colorScheme.onSurfaceVariant
	Row(Modifier.fillMaxWidth().padding(start = 40.dp), verticalAlignment = Alignment.Bottom) {
		Column(Modifier.weight(1f)) {
			Text(stringResource(com.example.openhealth.R.string.chart_start), style = labelStyle, color = muted)
			Text(formatAmount(first) + unit, style = MaterialTheme.typography.titleSmall)
		}
		Text(
			(if (delta.signum() > 0) "+" else if (delta.signum() < 0) "−" else "") + formatAmount(delta.abs()) + unit,
			style = MaterialTheme.typography.labelLarge,
			color = muted,
			modifier = Modifier.padding(bottom = 2.dp),
		)
		Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
			Text(stringResource(com.example.openhealth.R.string.chart_last), style = labelStyle, color = muted)
			Text(formatAmount(last) + unit, style = MaterialTheme.typography.titleSmall, color = color)
		}
	}
}

/** Цвет точки: в норме и без нормы — цвет линии [line], вне нормы — цвет зоны. */
private fun zoneColor(zones: com.example.openhealth.domain.ReferenceZones?, value: java.math.BigDecimal, palette: com.example.openhealth.ui.common.ZonePalette, line: Color): Color =
	zones?.takeIf { !it.isEmpty }?.zone(value)?.takeIf { !it.isGreen }?.let(palette::of) ?: line

/** Полоса нормы [zones] между [left] и [right], обрезанная по высоте графика. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.normBand(
	zones: com.example.openhealth.domain.ReferenceZones, y: (Float) -> Float, left: Float, right: Float, top: Float, bottom: Float, color: Color,
) {
	val upper = zones.green.max?.let { y(it.toFloat()) }?.coerceIn(top, bottom) ?: top
	val lower = zones.green.min?.let { y(it.toFloat()) }?.coerceIn(top, bottom) ?: bottom
	drawNormBand(androidx.compose.ui.geometry.Rect(left, upper, right, lower), color)
}

/** Плавная линия цветами точек; цвет меняется там, где линия пересекает границу нормы [zones]. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.zoneLine(
	points: List<Offset>, colors: List<Color>, zones: com.example.openhealth.domain.ReferenceZones?, y: (Float) -> Float, width: Float,
) = drawZoneLine(points, colors, width, zones?.green?.max?.let { y(it.toFloat()) }, zones?.green?.min?.let { y(it.toFloat()) })

/**
 * График давления: две плавные линии — верхнее (систолическое) и нижнее (диастолическое) — и мягкая заливка между ними,
 * так одно измерение читается как «120/80». За линиями — нормы полосами, точки вне нормы — цветом своей зоны. Ось — шагом
 * 10 или 20 мм рт. ст. Пульс — отдельной полосой под давлением со своей шкалой и общим курсором: касание или движение
 * пальцем показывает дату, время, «120/80» и пульс ближайшего измерения. За длинный период при нескольких измерениях в
 * день линии строятся по средним за день ([DailySeries]): иначе они скачут «утро — вечер». При частых точках (больше 16) обычные
 * точки не рисуются, чтобы линии не превращались в бусы: зону показывает цвет линии. BigDecimal → Float только для рисования.
 */
@Composable
internal fun PressureChart(
	systolic: FieldSeries,
	diastolic: FieldSeries,
	pulse: FieldSeries?,
	fromMillis: Long,
	toMillis: Long,
	modifier: Modifier = Modifier,
	systolicZones: com.example.openhealth.domain.ReferenceZones? = null,
	diastolicZones: com.example.openhealth.domain.ReferenceZones? = null,
	pulseZones: com.example.openhealth.domain.ReferenceZones? = null,
) {
	val scheme = MaterialTheme.colorScheme
	val lineColors = seriesColors()
	val highColor = lineColors[0]
	val lowColor = lineColors[1]
	val pulseColor = lineColors[2]
	val grid = scheme.outlineVariant
	val labelStyle = MaterialTheme.typography.labelSmall.copy(color = scheme.onSurfaceVariant)
	val cursor = scheme.outline
	val background = scheme.surfaceContainer
	val measurer = rememberTextMeasurer()
	val zone = remember { java.time.ZoneId.systemDefault() }
	val dayFormat = remember { com.example.openhealth.ui.common.localFormat("d MMM", "dMMM") }
	val palette = com.example.openhealth.ui.common.zonePalette()
	val periodDays = ((toMillis - fromMillis) / 86_400_000L).toInt()
	val daily = remember(systolic, periodDays) { com.example.openhealth.domain.DailySeries.needed(systolic.points, periodDays, zone) }
	fun prepare(points: List<com.example.openhealth.domain.SeriesPoint>) =
		if (daily) com.example.openhealth.domain.DailySeries.average(points, zone) else points.sortedBy { it.at }
	val highPoints = remember(systolic, daily) { prepare(systolic.points) }
	val lowPoints = remember(diastolic, daily) { prepare(diastolic.points) }
	val pulsePoints = remember(pulse, daily) { prepare(pulse?.points.orEmpty()) }
	// Шкала давления: круглые числа с шагом 10 (или 20 при большом разбросе), нормы входят в масштаб
	val scale = remember(highPoints, lowPoints, systolicZones, diastolicZones) {
		val bounds = listOfNotNull(systolicZones, diastolicZones).flatMap { listOfNotNull(it.green.min, it.green.max) }.map { it.toFloat() }
		val all = (highPoints + lowPoints).map { it.value.toFloat() } + bounds
		val min = all.minOrNull() ?: 60f
		val max = all.maxOrNull() ?: 140f
		val step = if (max - min > 70f) 20f else 10f
		val lo = kotlin.math.floor((min - 4f) / step) * step
		val hi = kotlin.math.ceil((max + 4f) / step) * step
		Triple(lo, hi.coerceAtLeast(lo + step), step)
	}
	val pulseRange = remember(pulsePoints) {
		val values = pulsePoints.map { it.value.toFloat() }
		val lo = values.minOrNull() ?: 0f
		val hi = values.maxOrNull() ?: 1f
		if (hi - lo < 10f) (lo - 5f) to (hi + 5f) else lo to hi
	}
	val times = remember(highPoints, lowPoints, pulsePoints) { (highPoints + lowPoints + pulsePoints).map { it.at }.distinct().sorted() }
	var selected by remember(times) { mutableStateOf<Long?>(null) }
	val span = (toMillis - fromMillis).coerceAtLeast(1L).toFloat()
	val hasPulse = pulsePoints.isNotEmpty()
	val chartHeight = if (hasPulse) 260.dp else 200.dp

	fun nearest(x: Float, left: Float, right: Float): Long? {
		val t = fromMillis + ((x - left) / (right - left).coerceAtLeast(1f)).coerceIn(0f, 1f) * span
		return times.minByOrNull { kotlin.math.abs(it - t) }
	}

	Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
		Box(Modifier.fillMaxWidth().heightIn(min = 44.dp), contentAlignment = Alignment.CenterStart) {
			val at = selected
			if (at == null) {
				Text(stringResource(com.example.openhealth.R.string.chart_hint), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
			} else {
				val moment = java.time.Instant.ofEpochMilli(at).atZone(zone).toLocalDateTime()
				val high = highPoints.firstOrNull { it.at == at }?.value
				val low = lowPoints.firstOrNull { it.at == at }?.value
				val beat = pulsePoints.firstOrNull { it.at == at }?.value
				Column {
					Text(
						moment.toLocalDate().format(dayFormat) + ", " + if (daily) {
							stringResource(com.example.openhealth.R.string.chart_daily_average)
						} else {
							com.example.openhealth.ui.common.formatTime(moment.toLocalTime())
						},
						style = MaterialTheme.typography.labelMedium,
						color = scheme.onSurfaceVariant,
					)
					Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.Bottom) {
						if (high != null || low != null) Text(
							listOf(high, low).joinToString("/") { it?.let { v -> formatAmount(v) } ?: "—" } +
								systolic.field.unit?.let { " $it" }.orEmpty(),
							style = MaterialTheme.typography.titleMedium,
							color = highColor,
						)
						if (beat != null) Text(
							listOfNotNull(com.example.openhealth.ui.common.formatAmount(beat), pulse?.field?.unit).joinToString(" "),
							style = MaterialTheme.typography.titleMedium,
							color = pulseColor,
						)
					}
				}
			}
		}
		Canvas(
			Modifier
				.fillMaxWidth()
				.height(chartHeight)
				.pointerInput(times, fromMillis, toMillis) {
					detectTapGestures {
						val hit = nearest(it.x, 40.dp.toPx(), size.width - 10.dp.toPx())
						selected = if (hit == selected) null else hit
					}
				}
				.pointerInput(times, fromMillis, toMillis) {
					detectHorizontalDragGestures(onDragStart = { selected = nearest(it.x, 40.dp.toPx(), size.width - 10.dp.toPx()) }) { change, _ ->
						change.consume()
						selected = nearest(change.position.x, 40.dp.toPx(), size.width - 10.dp.toPx())
					}
				},
		) {
			val left = 40.dp.toPx()
			val right = size.width - 10.dp.toPx()
			val dates = 22.dp.toPx()
			val top = 8.dp.toPx()
			// Давление сверху, пульс — нижней полосой высотой 64 dp
			val pulseHeight = if (hasPulse) 64.dp.toPx() else 0f
			val gap = if (hasPulse) 18.dp.toPx() else 0f
			val bottom = size.height - dates - pulseHeight - gap
			val (lo, hi, step) = scale
			fun x(at: Long) = left + (at - fromMillis) / span * (right - left)
			fun y(v: Float) = top + (hi - v) / (hi - lo) * (bottom - top)
			val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 8f))

			// Сетка и подписи по круглым значениям
			var tick = lo
			while (tick <= hi + 0.01f) {
				val yy = y(tick)
				drawLine(grid, Offset(left, yy), Offset(right, yy), strokeWidth = 1.dp.toPx(), pathEffect = dash)
				val text = measurer.measure(Math.round(tick).toString(), labelStyle)
				drawText(text, topLeft = Offset(left - text.size.width - 6.dp.toPx(), yy - text.size.height / 2f))
				tick += step
			}
			// Даты под всем графиком
			val chartBottom = size.height - dates
			for (k in 0..3) {
				val at = fromMillis + (span * k / 3).toLong()
				val text = measurer.measure(java.time.Instant.ofEpochMilli(at).atZone(zone).toLocalDate().format(dayFormat), labelStyle)
				val xx = (x(at) - text.size.width / 2f).coerceIn(0f, size.width - text.size.width)
				drawText(text, topLeft = Offset(xx, chartBottom + 4.dp.toPx()))
			}
			// Нормы верхнего и нижнего — полосами
			listOfNotNull(systolicZones, diastolicZones).filter { !it.isEmpty }.forEach { z -> normBand(z, ::y, left, right, top, bottom, palette.green) }
			// Подложка полосы пульса, затем курсор через давление и пульс: линии и точки ложатся поверх него
			if (hasPulse) {
				drawRoundRect(
					scheme.surfaceContainerHigh,
					topLeft = Offset(left, bottom + gap),
					size = androidx.compose.ui.geometry.Size(right - left, chartBottom - bottom - gap),
					cornerRadius = androidx.compose.ui.geometry.CornerRadius(8.dp.toPx()),
				)
			}
			selected?.let { drawLine(cursor, Offset(x(it), top), Offset(x(it), chartBottom), strokeWidth = 1.5.dp.toPx()) }

			val high = highPoints.map { Offset(x(it.at), y(it.value.toFloat())) }
			val low = lowPoints.map { Offset(x(it.at), y(it.value.toFloat())) }
			// Заливка между верхним и нижним: «коридор» давления
			if (high.size > 1 && low.size > 1) {
				val band = Path().apply {
					moveTo(high.first().x, high.first().y)
					smoothTo(this, high)
					lineTo(low.last().x, low.last().y)
					smoothTo(this, low, reversed = true)
					close()
				}
				drawPath(band, highColor.copy(alpha = 0.10f))
			}
			val dense = times.size > 16
			fun line(points: List<Offset>, values: List<com.example.openhealth.domain.SeriesPoint>, color: Color, zones: com.example.openhealth.domain.ReferenceZones?) {
				val dots = values.map { zoneColor(zones, it.value, palette, color) }
				zoneLine(points, dots, zones, ::y, 2.5.dp.toPx())
				values.forEachIndexed { i, p ->
					val big = p.at == selected
					when {
						i == values.lastIndex -> drawEndDot(points[i], dots[i], background, if (big) 6.dp.toPx() else 5.dp.toPx(), 2.dp.toPx())
						big -> drawEndDot(points[i], dots[i], background, 5.dp.toPx(), 2.dp.toPx())
						!dense -> drawEndDot(points[i], dots[i], background, 3.dp.toPx(), 1.5.dp.toPx())
					}
				}
			}
			line(low, lowPoints, lowColor, diastolicZones)
			line(high, highPoints, highColor, systolicZones)

			// Пульс: своя шкала (минимум и максимум за период) в нижней полосе
			if (hasPulse) {
				val pTop = bottom + gap
				val pBottom = chartBottom
				val (pLo, pHi) = pulseRange
				fun py(v: Float) = pTop + 6.dp.toPx() + (pHi - v) / (pHi - pLo).coerceAtLeast(1f) * (pBottom - pTop - 12.dp.toPx())
				listOf(pHi, pLo).forEach { v ->
					val text = measurer.measure(Math.round(v).toString(), labelStyle)
					drawText(text, topLeft = Offset(left - text.size.width - 6.dp.toPx(), py(v) - text.size.height / 2f))
				}
				val beats = pulsePoints.map { Offset(x(it.at), py(it.value.toFloat())) }
				val beatColors = pulsePoints.map { zoneColor(pulseZones, it.value, palette, pulseColor) }
				drawZoneLine(beats, beatColors, 2.dp.toPx())
				pulsePoints.forEachIndexed { i, p ->
					val big = p.at == selected
					when {
						i == pulsePoints.lastIndex -> drawEndDot(beats[i], beatColors[i], scheme.surfaceContainerHigh, if (big) 5.dp.toPx() else 4.dp.toPx(), 1.5.dp.toPx())
						big -> drawEndDot(beats[i], beatColors[i], scheme.surfaceContainerHigh, 4.dp.toPx(), 1.5.dp.toPx())
						!dense -> drawCircle(beatColors[i], 2.5.dp.toPx(), beats[i])
					}
				}
			}
		}
	}
}

/**
 * Плавная линия через точки [points] (уже начатый путь стоит в первой точке, при [reversed] — в последней): кубические
 * сегменты с монотонными касательными — кривая проходит ровно через значения и не выбегает выше или ниже соседних точек.
 */
private fun smoothTo(path: Path, points: List<Offset>, reversed: Boolean = false) {
	val n = points.size
	if (n < 2) return
	val d = FloatArray(n - 1) { i ->
		val dx = points[i + 1].x - points[i].x
		if (dx == 0f) 0f else (points[i + 1].y - points[i].y) / dx
	}
	val m = FloatArray(n) { i ->
		when (i) {
			0 -> d[0]
			n - 1 -> d[n - 2]
			// разные знаки наклона — вершина: касательная горизонтальна; иначе гармоническое среднее
			else -> if (d[i - 1] * d[i] <= 0f) 0f else 2f / (1f / d[i - 1] + 1f / d[i])
		}
	}
	fun c1(i: Int): Offset { val h = (points[i + 1].x - points[i].x) / 3f; return Offset(points[i].x + h, points[i].y + m[i] * h) }
	fun c2(i: Int): Offset { val h = (points[i + 1].x - points[i].x) / 3f; return Offset(points[i + 1].x - h, points[i + 1].y - m[i + 1] * h) }
	if (!reversed) {
		for (i in 0 until n - 1) { val a = c1(i); val b = c2(i); path.cubicTo(a.x, a.y, b.x, b.y, points[i + 1].x, points[i + 1].y) }
	} else {
		for (i in n - 2 downTo 0) { val a = c2(i); val b = c1(i); path.cubicTo(a.x, a.y, b.x, b.y, points[i].x, points[i].y) }
	}
}

/** Подпись значения на оси: целое для широкого диапазона, иначе с десятой; точка — как у остальных чисел приложения. */
private fun axisLabel(value: Float, range: Float): String =
	if (range >= 8f) Math.round(value).toString() else String.format(java.util.Locale.ROOT, "%.1f", value)

/** Легенда рядов: цветная точка и подпись поля. */
@Composable
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
internal fun SeriesLegend(labels: List<String>) {
	val colors = seriesColors()
	androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
		labels.forEachIndexed { i, label ->
			Row(verticalAlignment = Alignment.CenterVertically) {
				Box(Modifier.size(10.dp).clip(CircleShape).background(colors[i % colors.size]))
				Spacer(Modifier.width(6.dp))
				Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, softWrap = false)
			}
		}
	}
}

/** Ряды давления: верхнее и нижнее значения и (если есть) пульс. */
internal class PressureSeries(val systolic: FieldSeries, val diastolic: FieldSeries, val pulse: FieldSeries?)

/** Ряды давления вида [type], либо `null`: вид не «Давление» или в нём нет верхнего и нижнего значений. */
internal fun pressureSeries(type: com.example.openhealth.domain.RecordType, series: List<FieldSeries>): PressureSeries? {
	if (type.builtinKey != com.example.openhealth.domain.BuiltinRecordType.BLOOD_PRESSURE) return null
	val systolic = series.firstOrNull { it.field.key == "systolic" } ?: return null
	val diastolic = series.firstOrNull { it.field.key == "diastolic" } ?: return null
	return PressureSeries(systolic, diastolic, series.firstOrNull { it.field.key == "pulse" })
}
