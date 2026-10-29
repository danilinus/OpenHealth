@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openhealth.R
import com.example.openhealth.ui.common.TooltipIconButton
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

/**
 * Календарь месячных: касание дня ставит или снимает галочку (так вносятся и старые данные). В клетке — число месяца,
 * а под ним мелко номер дня цикла. Интенсивность выделений уточняется в симптомах дня.
 */
@Composable
fun CycleCalendarSheet(
	flowDays: Set<LocalDate>,
	cycleDay: ((LocalDate) -> Int?)?,
	onDismiss: () -> Unit,
	onToggle: (day: LocalDate, on: Boolean) -> Unit,
) {
	var monthStart by rememberSaveable { mutableLongStateOf(YearMonth.now().atDay(1).toEpochDay()) }
	val month = YearMonth.from(LocalDate.ofEpochDay(monthStart))
	val from = month.atDay(1)
	val to = month.atEndOfMonth()
	val today = LocalDate.now()
	val colors = MaterialTheme.colorScheme
	ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
		Column(
			Modifier.navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp).verticalScroll(rememberScrollState()),
			verticalArrangement = Arrangement.spacedBy(12.dp),
		) {
			Text(stringResource(R.string.cycle_calendar_title), style = MaterialTheme.typography.headlineSmall)
			Text(stringResource(R.string.cycle_calendar_hint), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
			Row(verticalAlignment = Alignment.CenterVertically) {
				TooltipIconButton(stringResource(R.string.summary_prev), Icons.Rounded.ChevronLeft, { monthStart = month.minusMonths(1).atDay(1).toEpochDay() })
				Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
					Text(
						month.month.getDisplayName(TextStyle.FULL_STANDALONE, Locale.getDefault()).replaceFirstChar { it.titlecase(Locale.getDefault()) } + " " + month.year,
						style = MaterialTheme.typography.titleMediumEmphasized,
					)
				}
				TooltipIconButton(
					stringResource(R.string.summary_next),
					Icons.Rounded.ChevronRight,
					{ monthStart = month.plusMonths(1).atDay(1).toEpochDay() },
					enabled = month.isBefore(YearMonth.from(today)),
				)
			}
			Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
				(1..7).forEach { n ->
					Text(
						DayOfWeek.of(n).getDisplayName(TextStyle.SHORT, Locale.getDefault()),
						style = MaterialTheme.typography.labelSmall,
						color = colors.onSurfaceVariant,
						textAlign = TextAlign.Center,
						modifier = Modifier.weight(1f),
					)
				}
			}
			val cells: List<LocalDate?> = List(from.dayOfWeek.value - 1) { null } + generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }.toList()
			cells.chunked(7).forEach { week ->
				Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
					week.forEach { date ->
						Box(Modifier.weight(1f)) {
							if (date != null) {
								val on = date in flowDays
								Column(
									Modifier
										.fillMaxWidth()
										.aspectRatio(0.8f)
										.clip(MaterialTheme.shapes.medium)
										.background(if (on) colors.error.copy(alpha = 0.22f) else colors.surfaceContainer)
										.then(if (date == today) Modifier.border(1.dp, colors.outline, MaterialTheme.shapes.medium) else Modifier)
										.clickable(enabled = !date.isAfter(today)) { onToggle(date, !on) }
										.padding(vertical = 4.dp),
									horizontalAlignment = Alignment.CenterHorizontally,
									verticalArrangement = Arrangement.Center,
								) {
									Text(date.dayOfMonth.toString(), style = MaterialTheme.typography.labelMedium, color = if (date.isAfter(today)) colors.onSurfaceVariant else colors.onSurface)
									if (on) Icon(Icons.Default.Check, contentDescription = null, tint = colors.error, modifier = Modifier.size(18.dp))
									else Spacer(Modifier.size(18.dp))
									Text(cycleDay?.invoke(date)?.toString().orEmpty().ifEmpty { " " }, fontSize = 9.sp, lineHeight = 10.sp, color = colors.tertiary, maxLines = 1)
								}
							}
						}
					}
					repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
				}
			}
		}
	}
}
