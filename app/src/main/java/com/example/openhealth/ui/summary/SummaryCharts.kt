package com.example.openhealth.ui.summary

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
@Composable
private fun MarkWithCount(icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, count: DayCount?, size: Dp, iconSize: Dp) {
	if (count != null && count.planned > 1 && size >= 28.dp) {
		Column(horizontalAlignment = Alignment.CenterHorizontally) {
			Text("${count.done}/${count.planned}", fontSize = 9.sp, lineHeight = 10.sp, color = tint, maxLines = 1)
			Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.36f))
		}
	} else {
		Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(iconSize))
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
			DayMark.MISSED -> Box(Modifier.size(size).clip(CircleShape).background(colors.errorContainer), contentAlignment = Alignment.Center) {
				MarkWithCount(Icons.Default.Close, colors.onErrorContainer, count, size, iconSize)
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
 * График записей за период [fromMillis]..[toMillis]: по линии на каждое числовое поле, точки на моментах записей,
 * пунктир — нижняя и верхняя граница оси. BigDecimal переводится во Float только для отрисовки.
 */
@Composable
internal fun RecordChart(series: List<FieldSeries>, fromMillis: Long, toMillis: Long, modifier: Modifier = Modifier) {
	val colors = seriesColors()
	val grid = MaterialTheme.colorScheme.outlineVariant
	val background = MaterialTheme.colorScheme.surfaceContainer
	val range = remember(series) {
		val all = series.flatMap { s -> s.points.map { it.value.toFloat() } }
		var lo = all.minOrNull() ?: 0f
		var hi = all.maxOrNull() ?: 1f
		if (hi - lo < 1e-3f) { lo -= 1f; hi += 1f }
		val pad = (hi - lo) * 0.12f
		(lo - pad) to (hi + pad)
	}
	Canvas(modifier.fillMaxWidth().height(160.dp)) {
		val (lo, hi) = range
		val span = (toMillis - fromMillis).coerceAtLeast(1L).toFloat()
		val padX = 8.dp.toPx()
		fun x(at: Long) = padX + (at - fromMillis) / span * (size.width - 2 * padX)
		fun y(v: Float) = (hi - v) / (hi - lo) * size.height
		val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
		listOf(0.25f, 0.5f, 0.75f).forEach { k ->
			drawLine(grid, Offset(0f, size.height * k), Offset(size.width, size.height * k), strokeWidth = 1.dp.toPx(), pathEffect = dash)
		}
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
			pts.forEach { p ->
				drawCircle(color, radius = 5.dp.toPx(), center = p)
				drawCircle(background, radius = 2.dp.toPx(), center = p)
			}
		}
	}
}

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
