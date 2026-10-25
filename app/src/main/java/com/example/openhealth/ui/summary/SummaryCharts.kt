package com.example.openhealth.ui.summary

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.domain.DaySummary
import com.example.openhealth.domain.SummaryPeriod
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** Кольцо выполнения: дуга — доля принятых приёмов, в центре — процент (или «—», если приёмов не было). */
@Composable
internal fun PercentRing(percent: Int?, modifier: Modifier = Modifier) {
	val track = MaterialTheme.colorScheme.surfaceContainerHighest
	val progress = MaterialTheme.colorScheme.primary
	Box(modifier, contentAlignment = Alignment.Center) {
		Canvas(Modifier.fillMaxSize()) {
			val stroke = 14.dp.toPx()
			val inset = stroke / 2
			val arc = Size(size.width - stroke, size.height - stroke)
			drawArc(
				color = track, startAngle = -90f, sweepAngle = 360f, useCenter = false,
				topLeft = Offset(inset, inset), size = arc, style = Stroke(width = stroke, cap = StrokeCap.Round),
			)
			if (percent != null && percent > 0) {
				drawArc(
					color = progress, startAngle = -90f, sweepAngle = 360f * percent / 100f, useCenter = false,
					topLeft = Offset(inset, inset), size = arc, style = Stroke(width = stroke, cap = StrokeCap.Round),
				)
			}
		}
		Column(horizontalAlignment = Alignment.CenterHorizontally) {
			Text(
				percent?.let { "$it%" } ?: stringResource(R.string.summary_percent_none),
				style = MaterialTheme.typography.headlineMediumEmphasized,
				color = MaterialTheme.colorScheme.onSurface,
			)
			Text(
				stringResource(R.string.summary_done),
				style = MaterialTheme.typography.labelMedium,
				color = MaterialTheme.colorScheme.onSurfaceVariant,
			)
		}
	}
}

/**
 * Столбцы по дням периода: снизу принятые (primary), выше пропущенные и просроченные (error),
 * сверху ещё не отмеченные. Высота — относительно самого загруженного дня.
 */
@Composable
internal fun DayBars(days: List<DaySummary>, period: SummaryPeriod, modifier: Modifier = Modifier) {
	val taken = MaterialTheme.colorScheme.primary
	val failed = MaterialTheme.colorScheme.error
	val pending = MaterialTheme.colorScheme.surfaceContainerHighest
	val maxPlanned = days.maxOf { it.planned }.coerceAtLeast(1)
	Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
		Canvas(Modifier.fillMaxWidth().height(160.dp)) {
			val slot = size.width / days.size
			val barWidth = (slot * 0.6f).coerceAtMost(28.dp.toPx())
			val unit = size.height / maxPlanned
			val radius = CornerRadius(4.dp.toPx())
			days.forEachIndexed { i, day ->
				val left = i * slot + (slot - barWidth) / 2
				var bottom = size.height
				listOf(
					day.taken to taken,
					(day.skipped + day.missed) to failed,
					(day.planned - day.taken - day.skipped - day.missed) to pending,
				).forEach { (count, color) ->
					if (count > 0) {
						val h = count * unit
						drawRoundRect(
							color = color,
							topLeft = Offset(left, bottom - h),
							size = Size(barWidth, h),
							cornerRadius = radius,
						)
						bottom -= h
					}
				}
			}
		}
		Row(Modifier.fillMaxWidth()) {
			days.forEachIndexed { i, day ->
				Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
					barLabel(day.date, period)?.let {
						Text(
							it,
							style = MaterialTheme.typography.labelSmall,
							color = MaterialTheme.colorScheme.onSurfaceVariant,
							maxLines = 1,
							softWrap = false,
						)
					}
				}
			}
		}
	}
}

/** Легенда под столбцами: что означают цвета. */
@Composable
internal fun BarLegend(modifier: Modifier = Modifier) {
	Row(modifier, horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
		LegendItem(MaterialTheme.colorScheme.primary, stringResource(R.string.summary_taken))
		LegendItem(MaterialTheme.colorScheme.error, stringResource(R.string.summary_skipped))
		LegendItem(MaterialTheme.colorScheme.surfaceContainerHighest, stringResource(R.string.summary_pending))
	}
}

@Composable
private fun LegendItem(color: Color, label: String) {
	Row(verticalAlignment = Alignment.CenterVertically) {
		Surface(Modifier.size(10.dp), shape = CircleShape, color = color) {}
		Spacer(Modifier.width(6.dp))
		Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
	}
}

/**
 * Дни периода [from]..[to] подряд: дни без приёмов получают нули, чтобы столбцы стояли на всех датах.
 */
internal fun fillDays(from: LocalDate, to: LocalDate, days: List<DaySummary>): List<DaySummary> {
	val byDate = days.associateBy { it.date }
	return generateSequence(from) { it.plusDays(1) }
		.takeWhile { !it.isAfter(to) }
		.map { byDate[it] ?: DaySummary(date = it, planned = 0, taken = 0, skipped = 0, missed = 0) }
		.toList()
}

/** Подпись столбца: день недели для недели, каждый пятый день для месяца (и первый). `null` — подписи не будет. */
private fun barLabel(date: LocalDate, period: SummaryPeriod): String? = when (period) {
	SummaryPeriod.WEEK -> date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
	SummaryPeriod.MONTH -> if (date.dayOfMonth == 1 || date.dayOfMonth % 5 == 0) date.dayOfMonth.toString() else null
}
