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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openhealth.R
import com.example.openhealth.ui.common.MonthTitleBar
import com.example.openhealth.ui.common.WeekdayHeader
import com.example.openhealth.ui.common.monthCells
import com.example.openhealth.ui.common.pageMonth
import com.example.openhealth.ui.common.rememberMonthPagerState
import java.time.LocalDate
import java.time.YearMonth

/**
 * Календарь месячных: касание дня ставит или снимает галочку (так вносятся и старые данные). Месяцы листаются свайпом
 * влево и вправо. В клетке — число месяца, а под ним мелко номер дня цикла. Интенсивность выделений уточняется в отметках дня.
 */
@Composable
fun CycleCalendarSheet(
	flowDays: Set<LocalDate>,
	cycleDay: ((LocalDate) -> Int?)?,
	onDismiss: () -> Unit,
	onToggle: (day: LocalDate, on: Boolean) -> Unit,
) {
	val today = LocalDate.now()
	val first = YearMonth.from(today).minusMonths(HISTORY_MONTHS)
	val pager = rememberMonthPagerState(YearMonth.from(today), first, YearMonth.from(today))
	val colors = MaterialTheme.colorScheme
	ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
		Column(
			Modifier.navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp),
			verticalArrangement = Arrangement.spacedBy(12.dp),
		) {
			Text(stringResource(R.string.cycle_calendar_title), style = MaterialTheme.typography.headlineSmall)
			Text(stringResource(R.string.cycle_calendar_hint), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
			MonthTitleBar(pager, first)
			WeekdayHeader()
			HorizontalPager(pager, Modifier.fillMaxWidth(), pageSpacing = 16.dp, verticalAlignment = Alignment.Top) { page ->
				CycleMonth(pageMonth(first, page), today, flowDays, cycleDay, onToggle)
			}
		}
	}
}

/** За сколько месяцев назад можно листать календарь месячных. */
private const val HISTORY_MONTHS = 36L

@Composable
private fun CycleMonth(month: YearMonth, today: LocalDate, flowDays: Set<LocalDate>, cycleDay: ((LocalDate) -> Int?)?, onToggle: (LocalDate, Boolean) -> Unit) {
	val colors = MaterialTheme.colorScheme
	Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
		monthCells(month).chunked(7).forEach { week ->
			Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
				week.forEach { date ->
					Box(Modifier.weight(1f).aspectRatio(0.8f)) {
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
			}
		}
	}
}
