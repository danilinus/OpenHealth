@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.example.openhealth.R
import com.example.openhealth.domain.Medication
import com.example.openhealth.domain.PeriodType
import com.example.openhealth.domain.Schedule
import com.example.openhealth.ui.common.ContentWidth
import com.example.openhealth.ui.common.EmptyState
import com.example.openhealth.ui.common.ItemIcon
import com.example.openhealth.ui.common.LoadingPane
import com.example.openhealth.ui.common.MenuAction
import com.example.openhealth.ui.common.RowActions
import com.example.openhealth.ui.common.formatAmount
import com.example.openhealth.ui.common.formatDate
import com.example.openhealth.ui.common.formatTime
import com.example.openhealth.ui.common.listPadding
import com.example.openhealth.ui.common.rememberHaptics
import com.example.openhealth.ui.common.rowColors

/** Вкладка «Графики»: назначенные приёмы. Касание — правка, удержание — меню. */
@Composable
fun SchedulesTab(
	schedules: List<Schedule>?,
	medications: Map<String, Medication>,
	padding: PaddingValues,
	onAdd: () -> Unit,
	onEdit: (Schedule) -> Unit,
	onDelete: (Schedule) -> Unit,
) {
	when {
		schedules == null -> LoadingPane(padding)
		schedules.isEmpty() -> ContentWidth {
			EmptyState(
				icon = Icons.Default.Schedule,
				title = stringResource(R.string.schedules_empty_title),
				text = stringResource(R.string.schedules_empty_text),
				modifier = Modifier.padding(padding),
				primaryAction = stringResource(R.string.schedule_add) to onAdd,
			)
		}
		else -> ContentWidth {
			LazyColumn(
				contentPadding = listPadding(padding),
				verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
			) {
				itemsIndexed(schedules, key = { _, s -> s.id }) { index, schedule ->
					ScheduleRow(
						schedule = schedule,
						medicationName = medications[schedule.medicationId]?.name ?: stringResource(R.string.medication_deleted),
						index = index,
						count = schedules.size,
						onEdit = onEdit,
						onDelete = onDelete,
						modifier = Modifier.animateItem(),
					)
				}
			}
		}
	}
}

@Composable
internal fun ScheduleRow(
	schedule: Schedule,
	medicationName: String,
	index: Int,
	count: Int,
	onEdit: (Schedule) -> Unit,
	onDelete: (Schedule) -> Unit,
	modifier: Modifier,
) {
	val haptics = rememberHaptics()
	var menu by remember { mutableStateOf(false) }
	SegmentedListItem(
		onClick = { onEdit(schedule) },
		onLongClick = { haptics.longPress(); menu = true },
		onLongClickLabel = stringResource(R.string.actions),
		shapes = ListItemDefaults.segmentedShapes(index, count),
		colors = rowColors(),
		modifier = modifier,
		leadingContent = { ItemIcon(Icons.Default.Schedule) },
		supportingContent = {
			Text(scheduleSummary(schedule), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
		},
		trailingContent = {
			RowActions(
				groups = listOf(
					listOf(MenuAction(stringResource(R.string.edit), Icons.Default.Edit) { onEdit(schedule) }),
					listOf(MenuAction(stringResource(R.string.delete), Icons.Default.Delete, destructive = true) { onDelete(schedule) }),
				),
				open = menu,
				onOpenChange = { menu = it },
			)
		},
	) {
		Text(medicationName, style = MaterialTheme.typography.titleMediumEmphasized)
	}
}

/** Одна строка о графике: доза, время, период, даты. */
@Composable
internal fun scheduleSummary(schedule: Schedule): String {
	val dosage = listOf(formatAmount(schedule.dosage), stringResource(doseUnitRes(schedule.dosageUnit))).joinToString(" ")
	val times = schedule.times.sorted().joinToString(", ") { formatTime(it) }
	val from = stringResource(R.string.schedule_from, formatDate(schedule.startDate))
	val until = schedule.endDate?.let { stringResource(R.string.schedule_until, formatDate(it)) }
	return listOfNotNull(dosage, times, periodText(schedule), from, until).joinToString(" · ")
}

/** Период словами: «Каждый день», «Каждые 3 дн.», «По дням: Пн, Ср», «Приём 21 дн., пауза 7 дн.». */
@Composable
internal fun periodText(schedule: Schedule): String = when (schedule.periodType) {
	PeriodType.DAILY -> stringResource(R.string.period_daily_summary)
	PeriodType.EVERY_N_DAYS -> stringResource(R.string.period_every_n_summary, schedule.periodN ?: 1)
	PeriodType.WEEKDAYS -> {
		val names = stringArrayResource(R.array.weekdays_short)
		val days = names.filterIndexed { i, _ -> (schedule.weekdayMask ?: 0) and (1 shl i) != 0 }
		stringResource(R.string.period_weekdays_summary, days.joinToString(", "))
	}
	PeriodType.CYCLE -> stringResource(R.string.period_cycle_summary, schedule.takeDays ?: 0, schedule.pauseDays ?: 0)
}
