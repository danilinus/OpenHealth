@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.example.openhealth.R
import com.example.openhealth.domain.DoseEvent
import com.example.openhealth.domain.DoseStatus
import com.example.openhealth.domain.Medication
import com.example.openhealth.domain.RecordType
import com.example.openhealth.domain.Schedule
import com.example.openhealth.ui.common.ContentWidth
import com.example.openhealth.ui.common.EmptyState
import com.example.openhealth.ui.common.ItemIcon
import com.example.openhealth.ui.common.LoadingPane
import com.example.openhealth.ui.common.MenuAction
import com.example.openhealth.ui.common.RowActions
import com.example.openhealth.ui.common.SectionHeader
import com.example.openhealth.ui.common.TooltipIconButton
import com.example.openhealth.ui.common.formatAmount
import com.example.openhealth.ui.common.formatTime
import com.example.openhealth.ui.common.listPadding
import com.example.openhealth.ui.common.rememberHaptics
import com.example.openhealth.ui.common.rowColors
import com.example.openhealth.ui.common.toLocalDateTime

/** Вкладка «Сегодня»: плановые приёмы с отметками и ручные отметки «выпил». */
@Composable
fun TodayTab(
	plan: List<PlannedDose>?,
	manual: List<DoseEvent>?,
	medications: Map<String, Medication>,
	padding: PaddingValues,
	onMark: (PlannedDose, DoseStatus?) -> Unit,
	onEditSchedule: (Schedule) -> Unit,
	onEditDose: (DoseEvent) -> Unit,
	onDeleteDose: (DoseEvent) -> Unit,
	/** Виды, по которым сегодня пора сделать запись (напоминания о записи). */
	dueRecords: List<RecordType>? = null,
	onRecordDue: (RecordType) -> Unit = {},
) {
	val manualDoses = manual.orEmpty()
	val due = dueRecords.orEmpty()
	when {
		plan == null -> LoadingPane(padding)
		plan.isEmpty() && manualDoses.isEmpty() && due.isEmpty() -> ContentWidth {
			EmptyState(
				icon = Icons.Default.Event,
				title = stringResource(R.string.today_empty_title),
				text = stringResource(R.string.today_empty_text),
				modifier = Modifier.padding(padding),
			)
		}
		else -> ContentWidth {
			LazyColumn(
				Modifier.fillMaxSize(),
				contentPadding = listPadding(padding),
				verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
			) {
				if (due.isNotEmpty()) {
					item(key = "due") { SectionHeader(stringResource(R.string.today_records_due)) }
					itemsIndexed(due, key = { _, type -> "due-${type.id}" }) { index, type ->
						DueRecordRow(type, index, due.size, onRecordDue, Modifier.animateItem())
					}
				}
				if (plan.isNotEmpty()) {
					item(key = "planned") { SectionHeader(stringResource(R.string.today_planned)) }
					itemsIndexed(plan, key = { _, dose -> "${dose.schedule.id}@${dose.plannedAt}" }) { index, dose ->
						PlannedDoseRow(
							dose = dose,
							index = index,
							count = plan.size,
							onMark = onMark,
							onEdit = onEditSchedule,
							modifier = Modifier.animateItem(),
						)
					}
				}
				if (manualDoses.isNotEmpty()) {
					item(key = "manual") { SectionHeader(stringResource(R.string.today_manual)) }
					itemsIndexed(manualDoses, key = { _, event -> event.id }) { index, event ->
						ManualDoseRow(
							event = event,
							medication = medications[event.medicationId],
							index = index,
							count = manualDoses.size,
							onEdit = onEditDose,
							onDelete = onDeleteDose,
							modifier = Modifier.animateItem(),
						)
					}
				}
			}
		}
	}
}

/** Напоминание о записи: касание открывает ввод значения вида. */
@Composable
private fun DueRecordRow(type: RecordType, index: Int, count: Int, onOpen: (RecordType) -> Unit, modifier: Modifier) {
	SegmentedListItem(
		onClick = { onOpen(type) },
		shapes = ListItemDefaults.segmentedShapes(index, count),
		colors = rowColors(),
		modifier = modifier,
		leadingContent = { ItemIcon(recordIcon(type)) },
		supportingContent = {
			Text(stringResource(R.string.today_record_due_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
		},
	) {
		Text(type.name, style = MaterialTheme.typography.titleMediumEmphasized)
	}
}

@Composable
private fun PlannedDoseRow(
	dose: PlannedDose,
	index: Int,
	count: Int,
	onMark: (PlannedDose, DoseStatus?) -> Unit,
	onEdit: (Schedule) -> Unit,
	modifier: Modifier,
) {
	val taken = dose.event?.takeIf { it.status == DoseStatus.TAKEN }
	val skipped = dose.event?.takeIf { it.status == DoseStatus.SKIPPED }
	val time = formatTime(dose.plannedAt.toLocalDateTime().toLocalTime())
	val dosage = listOf(formatAmount(dose.schedule.dosage), stringResource(doseUnitRes(dose.schedule.dosageUnit))).joinToString(" ")
	val statusText: String
	val statusColor: Color
	when {
		taken != null -> {
			statusText = stringResource(R.string.dose_taken, formatTime(taken.takenAt.toLocalDateTime().toLocalTime()))
			statusColor = MaterialTheme.colorScheme.primary
		}
		skipped != null -> {
			statusText = stringResource(R.string.dose_skipped)
			statusColor = MaterialTheme.colorScheme.error
		}
		else -> {
			statusText = stringResource(R.string.dose_pending)
			statusColor = MaterialTheme.colorScheme.onSurfaceVariant
		}
	}
	SegmentedListItem(
		// Касание открывает график: отметки — кнопками справа, чтобы не отметить приём случайно
		onClick = { onEdit(dose.schedule) },
		shapes = ListItemDefaults.segmentedShapes(index, count),
		colors = rowColors(),
		modifier = modifier,
		leadingContent = { ItemIcon(Icons.Default.Medication) },
		supportingContent = {
			Column {
				Text(listOf(time, dosage).filter { it.isNotBlank() }.joinToString(" · "), maxLines = 1, overflow = TextOverflow.Ellipsis)
				Text(statusText, color = statusColor, style = MaterialTheme.typography.bodySmall)
			}
		},
		trailingContent = {
			Row(verticalAlignment = Alignment.CenterVertically) {
				if (taken == null && skipped == null) {
					TooltipIconButton(stringResource(R.string.dose_take), Icons.Default.Check, { onMark(dose, DoseStatus.TAKEN) })
					TooltipIconButton(stringResource(R.string.dose_skip), Icons.Default.Close, { onMark(dose, DoseStatus.SKIPPED) })
				} else {
					TooltipIconButton(stringResource(R.string.dose_reset), Icons.AutoMirrored.Filled.Undo, { onMark(dose, null) })
				}
			}
		},
	) {
		Text(dose.medication.name, style = MaterialTheme.typography.titleMediumEmphasized)
	}
}

@Composable
private fun ManualDoseRow(
	event: DoseEvent,
	medication: Medication?,
	index: Int,
	count: Int,
	onEdit: (DoseEvent) -> Unit,
	onDelete: (DoseEvent) -> Unit,
	modifier: Modifier,
) {
	val haptics = rememberHaptics()
	var menu by remember { mutableStateOf(false) }
	val time = formatTime(event.takenAt.toLocalDateTime().toLocalTime())
	val unit = medication?.let { stringResource(doseUnitRes(it.unit)) }.orEmpty()
	val dosage = event.dosage?.let { listOf(formatAmount(it), unit).joinToString(" ").trim() }
	SegmentedListItem(
		onClick = { onEdit(event) },
		onLongClick = { haptics.longPress(); menu = true },
		onLongClickLabel = stringResource(R.string.actions),
		shapes = ListItemDefaults.segmentedShapes(index, count),
		colors = rowColors(),
		modifier = modifier,
		leadingContent = { ItemIcon(Icons.Default.Medication) },
		supportingContent = {
			Text(
				listOfNotNull(stringResource(R.string.dose_manual_at, time), dosage).joinToString(" · "),
				maxLines = 1,
				overflow = TextOverflow.Ellipsis,
			)
		},
		trailingContent = {
			RowActions(
				groups = listOf(
					listOf(MenuAction(stringResource(R.string.edit), Icons.Default.Edit) { onEdit(event) }),
					listOf(MenuAction(stringResource(R.string.delete), Icons.Default.Delete, destructive = true) { onDelete(event) }),
				),
				open = menu,
				onOpenChange = { menu = it },
			)
		},
	) {
		Text(medication?.name ?: stringResource(R.string.medication_deleted), style = MaterialTheme.typography.titleMediumEmphasized)
	}
}
