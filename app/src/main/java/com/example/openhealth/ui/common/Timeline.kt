@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.example.openhealth.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.domain.DoseStatus
import com.example.openhealth.domain.Medication
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Событие ленты: приём препарата ([status] есть) или запись измерения ([status] нет). [title] — название препарата или
 * вида записи (в списке одного препарата его нет), [detail] — статус приёма или значения записи, [icon] — значок
 * измерения для узла ленты, [medication] — препарат для картинки в карточке.
 */
class TimelineEntry(
	val at: LocalDateTime,
	val title: String?,
	val detail: String,
	val status: DoseStatus?,
	val medication: Medication? = null,
	val icon: ImageVector? = null,
	/** Запись пришла из Health Connect: у карточки его значок. */
	val fromHealthConnect: Boolean = false,
)

private val dayFormat get() = localFormat("EEE, d MMM", "EEEdMMM")

/** Заголовок дня: «Сегодня», «Вчера» или «пн, 27 окт.». */
@Composable
private fun dayTitle(day: LocalDate): String {
	val today = LocalDate.now()
	return when (day) {
		today -> stringResource(R.string.day_today)
		today.minusDays(1) -> stringResource(R.string.day_yesterday)
		else -> day.format(dayFormat).replaceFirstChar { it.uppercase() }
	}
}

/**
 * Дни ленты: у каждого прилипающий заголовок (день и «выполнено N из M») и записи по времени, сверху новые. Слева время,
 * дальше линия с узлом (отметка приёма — такая же, как в сводке: галочка, чёрточка пропуска, крестик), справа карточка.
 * [headerBackground] — цвет под заголовком: он должен совпадать с фоном списка, иначе прокручиваемые карточки просвечивают.
 */
fun LazyListScope.timelineDays(days: List<Pair<LocalDate, List<TimelineEntry>>>, headerBackground: @Composable () -> Color) {
	days.forEach { (day, entries) ->
		stickyHeader(key = "head-${day.toEpochDay()}") {
			val planned = entries.count { it.status != null }
			Row(
				Modifier.fillMaxWidth().background(headerBackground()).padding(horizontal = 4.dp, vertical = 8.dp),
				verticalAlignment = Alignment.CenterVertically,
			) {
				Text(dayTitle(day), style = MaterialTheme.typography.titleMediumEmphasized, modifier = Modifier.weight(1f))
				if (planned > 0) {
					Text(
						stringResource(R.string.summary_done_of, entries.count { it.status == DoseStatus.TAKEN }, planned),
						style = MaterialTheme.typography.labelMedium,
						color = MaterialTheme.colorScheme.onSurfaceVariant,
					)
				}
			}
		}
		entries.forEachIndexed { index, entry ->
			item(key = "entry-${day.toEpochDay()}-$index-${entry.at}") {
				TimelineRow(entry, first = index == 0, last = index == entries.lastIndex)
			}
		}
		item(key = "gap-${day.toEpochDay()}") { Box(Modifier.height(8.dp)) }
	}
}

private val TimeWidth = 48.dp
private val NodeColumn = 36.dp
private val NodeSize = 28.dp
private val NodeTop = 10.dp

@Composable
private fun TimelineRow(entry: TimelineEntry, first: Boolean, last: Boolean) {
	val colors = MaterialTheme.colorScheme
	Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
		Text(
			formatTime(entry.at.toLocalTime()),
			style = MaterialTheme.typography.labelLarge,
			color = colors.onSurfaceVariant,
			modifier = Modifier.width(TimeWidth).padding(top = NodeTop + 4.dp),
		)
		Box(Modifier.width(NodeColumn).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
			val lineColor = colors.outlineVariant
			Canvas(Modifier.fillMaxHeight().width(NodeColumn)) {
				val x = size.width / 2f
				val centre = (NodeTop + NodeSize / 2).toPx()
				val from = if (first) centre else 0f
				val to = if (last) centre else size.height
				if (to > from) drawLine(lineColor, Offset(x, from), Offset(x, to), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
			}
			Box(Modifier.padding(top = NodeTop)) { Node(entry) }
		}
		Surface(
			modifier = Modifier.weight(1f).padding(start = 8.dp, bottom = 8.dp),
			shape = MaterialTheme.shapes.large,
			color = colors.surfaceContainer,
		) {
			Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
				entry.medication?.let { MedicationIcon(it, size = 36.dp) }
				Column(Modifier.weight(1f)) {
					if (entry.title != null) {
						Text(entry.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
					}
					Text(
						entry.detail,
						style = if (entry.title == null) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
						color = when (entry.status) {
							DoseStatus.TAKEN -> colors.primary
							DoseStatus.MISSED -> colors.onSurfaceVariant
							DoseStatus.SKIPPED -> colors.onSurfaceVariant
							else -> colors.primary
						},
					)
				}
				if (entry.fromHealthConnect) HealthConnectBadge()
			}
		}
	}
}

/** Узел ленты: принято — круг с галочкой, пропущено самим пользователем — с крестиком, не отмечено — с вопросом, измерение — со значком вида. */
@Composable
private fun Node(entry: TimelineEntry) {
	val colors = MaterialTheme.colorScheme
	val (container, content, icon) = when (entry.status) {
		DoseStatus.TAKEN -> Triple(colors.primaryContainer, colors.onPrimaryContainer, Icons.Default.Check)
		DoseStatus.SKIPPED -> Triple(colors.surfaceContainerHighest, colors.onSurfaceVariant, Icons.Default.Close)
		DoseStatus.MISSED -> Triple(colors.surfaceContainerHighest, colors.onSurfaceVariant, null)
		else -> Triple(colors.secondaryContainer, colors.onSecondaryContainer, entry.icon ?: Icons.Default.Check)
	}
	Box(Modifier.size(NodeSize).clip(CircleShape).background(container), contentAlignment = Alignment.Center) {
		if (icon == null) MissedMark(content, 18.dp)
		else Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(if (entry.status == null) 16.dp else 18.dp))
	}
}
