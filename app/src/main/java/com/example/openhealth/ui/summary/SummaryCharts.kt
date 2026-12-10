package com.example.openhealth.ui.summary

import com.example.openhealth.ui.common.drawZones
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
 * Сетка дней препарата: кружок на каждый день периода. Галочка — всё принято, крестик — пропуск, половина — часть,
 * пустой контур — день ещё идёт, точка — по графику приёма не было. [columns] — дней в строке.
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

/** Столбик на каждый день: полный — всё принято, неполный — часть, красный огрызок — пропуск, точка — день ещё идёт. */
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
				DayMark.PARTIAL -> ((count?.done ?: 1).toFloat() / (count?.planned ?: 2).coerceAtLeast(1)).coerceIn(0.2f, 0.9f) to colors.tertiary
				DayMark.MISSED, DayMark.SKIPPED -> 0.22f to colors.outline
				DayMark.PENDING -> 0.1f to colors.outline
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
			DayMark.PARTIAL -> Canvas(Modifier.size(size)) {
				drawCircle(colors.errorContainer)
				drawArc(colors.primary, startAngle = 90f, sweepAngle = 180f, useCenter = true)
			}
			DayMark.PENDING -> Box(Modifier.size(size).border(2.dp, colors.outline, CircleShape))
			DayMark.NONE -> Box(Modifier.size(size / 5).clip(CircleShape).background(colors.outlineVariant))
		}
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
	val dayFormat = remember { java.time.format.DateTimeFormatter.ofPattern("d MMM") }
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
			// Зоны референса: у одной линии с нормой — все, у нескольких — только нормы, чтобы зоны не перекрывались
			val withZones = zones.filterNotNull().filter { !it.isEmpty }
			withZones.forEach { z ->
				drawZones(z, palette, ::y, left, right, top, bottom, all = withZones.size == 1)
			}
			selected?.let { drawLine(cursor, Offset(x(it), top), Offset(x(it), bottom), strokeWidth = 1.5.dp.toPx()) }
			series.forEachIndexed { i, s ->
				val color = colors[i % colors.size]
				val pts = s.points.map { Offset(x(it.at), y(it.value.toFloat())) }
				if (pts.size > 1) {
					val path = Path().apply {
						moveTo(pts[0].x, pts[0].y)
						pts.drop(1).forEach { lineTo(it.x, it.y) }
					}
					drawPath(path, color, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
				}
				val lineZones = zones.getOrNull(i)
				s.points.forEachIndexed { index, point ->
					val big = point.at == selected
					// Точка вне нормы — цветом своей зоны
					val dot = lineZones?.zone(point.value)?.takeIf { it != com.example.openhealth.domain.Zone.GREEN }?.let(palette::of) ?: color
					drawCircle(dot, radius = if (big) 7.dp.toPx() else 4.5.dp.toPx(), center = pts[index])
					drawCircle(background, radius = if (big) 3.dp.toPx() else 2.dp.toPx(), center = pts[index])
				}
			}
		}
	}
}

/**
 * График давления одним рисунком вместо двух линий: каждое измерение — вертикальная «капсула» от нижнего (диастолического)
 * до верхнего (систолического) значения, то есть «120/80» видно как отрезок. Пульс сюда не входит — он рисуется отдельно.
 * Капсула вне нормы окрашена цветом худшей зоны. Касание или движение по графику показывает «120/80» ближайшего измерения.
 */
@Composable
internal fun PressureChart(
	systolic: FieldSeries,
	diastolic: FieldSeries,
	fromMillis: Long,
	toMillis: Long,
	modifier: Modifier = Modifier,
	systolicZones: com.example.openhealth.domain.ReferenceZones? = null,
	diastolicZones: com.example.openhealth.domain.ReferenceZones? = null,
) {
	val colors = MaterialTheme.colorScheme
	val grid = colors.outlineVariant
	val labelStyle = MaterialTheme.typography.labelSmall.copy(color = colors.onSurfaceVariant)
	val cursor = colors.outline
	val measurer = rememberTextMeasurer()
	val zone = remember { java.time.ZoneId.systemDefault() }
	val dayFormat = remember { java.time.format.DateTimeFormatter.ofPattern("d MMM") }
	val palette = com.example.openhealth.ui.common.zonePalette()
	// Измерение — пара «верхнее/нижнее» одного момента; запись с одним из чисел на графике не нужна
	val pairs = remember(systolic, diastolic) {
		val low = diastolic.points.associate { it.at to it.value }
		systolic.points.mapNotNull { p -> low[p.at]?.let { Triple(p.at, p.value, it) } }.sortedBy { it.first }
	}
	val range = remember(pairs, systolicZones, diastolicZones) {
		val bounds = listOfNotNull(systolicZones, diastolicZones).flatMap { listOfNotNull(it.green.min, it.green.max) }.map { it.toFloat() }
		val all = pairs.flatMap { listOf(it.second.toFloat(), it.third.toFloat()) } + bounds
		var lo = all.minOrNull() ?: 0f
		var hi = all.maxOrNull() ?: 1f
		if (hi - lo < 1e-3f) { lo -= 1f; hi += 1f }
		val pad = (hi - lo) * 0.1f
		(lo - pad) to (hi + pad)
	}
	var selected by remember(pairs) { mutableStateOf<Long?>(null) }
	val span = (toMillis - fromMillis).coerceAtLeast(1L).toFloat()

	fun nearest(x: Float, left: Float, right: Float): Long? {
		val t = fromMillis + ((x - left) / (right - left).coerceAtLeast(1f)).coerceIn(0f, 1f) * span
		return pairs.minByOrNull { kotlin.math.abs(it.first - t) }?.first
	}

	Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
		Box(Modifier.fillMaxWidth().heightIn(min = 40.dp), contentAlignment = Alignment.CenterStart) {
			val at = selected
			val pair = pairs.firstOrNull { it.first == at }
			if (pair == null) {
				Text(stringResource(com.example.openhealth.R.string.chart_hint), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
			} else {
				val moment = java.time.Instant.ofEpochMilli(pair.first).atZone(zone).toLocalDateTime()
				Column {
					Text(
						moment.toLocalDate().format(dayFormat) + ", " + com.example.openhealth.ui.common.formatTime(moment.toLocalTime()),
						style = MaterialTheme.typography.labelMedium,
						color = colors.onSurfaceVariant,
					)
					Text(
						com.example.openhealth.ui.common.formatAmount(pair.second) + "/" + com.example.openhealth.ui.common.formatAmount(pair.third),
						style = MaterialTheme.typography.titleSmall,
						color = colors.primary,
					)
				}
			}
		}
		Canvas(
			Modifier
				.fillMaxWidth()
				.height(180.dp)
				.pointerInput(pairs, fromMillis, toMillis) {
					detectTapGestures {
						val hit = nearest(it.x, 40.dp.toPx(), size.width - 10.dp.toPx())
						selected = if (hit == selected) null else hit
					}
				}
				.pointerInput(pairs, fromMillis, toMillis) {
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
			val steps = 4
			for (k in 0..steps) {
				val value = hi - (hi - lo) * k / steps
				val yy = top + (bottom - top) * k / steps
				drawLine(grid, Offset(left, yy), Offset(right, yy), strokeWidth = 1.dp.toPx(), pathEffect = dash)
				val text = measurer.measure(axisLabel(value, hi - lo), labelStyle)
				drawText(text, topLeft = Offset(left - text.size.width - 6.dp.toPx(), yy - text.size.height / 2f))
			}
			for (k in 0..3) {
				val at = fromMillis + (span * k / 3).toLong()
				val text = measurer.measure(java.time.Instant.ofEpochMilli(at).atZone(zone).toLocalDate().format(dayFormat), labelStyle)
				val xx = (x(at) - text.size.width / 2f).coerceIn(0f, size.width - text.size.width)
				drawText(text, topLeft = Offset(xx, bottom + 4.dp.toPx()))
			}
			// Нормы верхнего и нижнего давления — полосами за капсулами
			listOfNotNull(systolicZones, diastolicZones).filter { !it.isEmpty }.forEach { z ->
				drawZones(z, palette, ::y, left, right, top, bottom, all = false)
			}
			selected?.let { drawLine(cursor, Offset(x(it), top), Offset(x(it), bottom), strokeWidth = 1.5.dp.toPx()) }
			// Ширина капсулы зависит от числа измерений: редкие — крупнее, частые — тоньше, чтобы не сливались
			val slot = (right - left) / pairs.size.coerceAtLeast(1)
			val base = (slot * 0.6f).coerceIn(2.5.dp.toPx(), 8.dp.toPx())
			pairs.forEach { (at, high, low) ->
				val worst = maxOf(
					systolicZones?.zone(high)?.ordinal ?: 0,
					diastolicZones?.zone(low)?.ordinal ?: 0,
				)
				val color = if (worst == 0) colors.primary else palette.of(com.example.openhealth.domain.Zone.entries[worst])
				val width = if (at == selected) base + 2.dp.toPx() else base
				val yHigh = y(high.toFloat())
				val yLow = y(low.toFloat())
				// Концы капсулы круглые и выступают на полширины: укорачиваем отрезок, чтобы значения остались точными
				val cx = x(at)
				val gap = yLow - yHigh
				if (gap > width) {
					drawLine(color, Offset(cx, yHigh + width / 2), Offset(cx, yLow - width / 2), strokeWidth = width, cap = StrokeCap.Round)
				} else {
					drawCircle(color, radius = width / 2, center = Offset(cx, (yHigh + yLow) / 2))
				}
			}
		}
	}
}

/** Подпись значения на оси: целое для широкого диапазона, иначе с десятой. */
private fun axisLabel(value: Float, range: Float): String =
	if (range >= 8f) Math.round(value).toString() else String.format(java.util.Locale.getDefault(), "%.1f", value)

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
