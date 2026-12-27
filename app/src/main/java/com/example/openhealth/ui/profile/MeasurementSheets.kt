@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.profile

import androidx.compose.ui.platform.LocalContext
import com.example.openhealth.ui.common.localized
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import com.example.openhealth.domain.MeasurementSchedule
import com.example.openhealth.ui.common.ActionIcons
import com.example.openhealth.ui.common.LazyFormScreen
import com.example.openhealth.ui.common.rememberDirty
import java.util.UUID
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import com.example.openhealth.ui.common.FormEdge
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.domain.BuiltinRecordType
import com.example.openhealth.domain.BuiltinRecordTypes
import com.example.openhealth.domain.RecordType
import com.example.openhealth.ui.common.ConfirmDialog
import com.example.openhealth.ui.common.ItemIcon
import com.example.openhealth.ui.common.MenuAction
import com.example.openhealth.ui.common.RowActions
import com.example.openhealth.ui.common.formatTime
import com.example.openhealth.ui.common.rememberHaptics
import com.example.openhealth.ui.common.rowColors

/**
 * Лист «Какое измерение добавить?»: встроенные шаблоны (вес, давление, температура…) и «Своё измерение».
 * Уже добавленные шаблоны недоступны: их график правится в карточке на вкладке «Лечение».
 */
@Composable
fun MeasurementPickerSheet(
	types: List<RecordType>,
	/** Виды, у которых уже есть график: только они считаются добавленными. */
	scheduledTypeIds: Set<String>,
	onDismiss: () -> Unit,
	onPickTemplate: (BuiltinRecordType) -> Unit,
	onCustom: () -> Unit,
) {
	val templates = BuiltinRecordTypes.templates.filter { it.key != BuiltinRecordType.MEDICATION_INTAKE }.map { it.localized(LocalContext.current) }
	ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
		Column(
			Modifier.navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 16.dp).verticalScroll(rememberScrollState()),
			verticalArrangement = Arrangement.spacedBy(12.dp),
		) {
			Text(stringResource(R.string.measurement_pick_title), style = MaterialTheme.typography.headlineSmall)
			Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
				templates.forEachIndexed { index, template ->
					val added = types.any { it.builtinKey == template.key && it.active && it.id in scheduledTypeIds }
					SegmentedListItem(
						onClick = { onPickTemplate(template.key) },
						enabled = !added,
						shapes = ListItemDefaults.segmentedShapes(index, templates.size + 1),
						colors = rowColors(),
						leadingContent = {
							ItemIcon(recordIcon(RecordType(id = "", name = template.name, builtinKey = template.key, fields = emptyList())))
						},
						supportingContent = {
							Text(
								if (added) stringResource(R.string.measurement_added) else fieldsSummary(template.fields),
								style = MaterialTheme.typography.bodySmall,
								color = MaterialTheme.colorScheme.onSurfaceVariant,
								maxLines = 2,
							)
						},
					) { Text(template.name, style = MaterialTheme.typography.titleMediumEmphasized) }
				}
				SegmentedListItem(
					onClick = onCustom,
					shapes = ListItemDefaults.segmentedShapes(templates.size, templates.size + 1),
					colors = rowColors(),
					leadingContent = { ItemIcon(Icons.Default.Add) },
					supportingContent = {
						Text(
							stringResource(R.string.measurement_custom_hint),
							style = MaterialTheme.typography.bodySmall,
							color = MaterialTheme.colorScheme.onSurfaceVariant,
							maxLines = 2,
						)
					},
				) { Text(stringResource(R.string.measurement_custom), style = MaterialTheme.typography.titleMediumEmphasized) }
			}
		}
	}
}

/**
 * Карточка измерения на вкладке «Лечение»: значок, название и графики измерений, как у препарата. Касание графика —
 * правка, удержание — меню. Встроенное измерение можно только убрать из «Лечения» (записи остаются), своё — удалить.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MeasurementCard(
	type: RecordType,
	schedules: List<MeasurementSchedule>,
	onEditType: (() -> Unit)?,
	onAddSchedule: () -> Unit,
	onEditSchedule: (MeasurementSchedule) -> Unit,
	onDeleteSchedule: (MeasurementSchedule) -> Unit,
	onRemove: () -> Unit,
	onDelete: () -> Unit,
	modifier: Modifier = Modifier,
) {
	val colors = MaterialTheme.colorScheme
	val haptics = rememberHaptics()
	var menu by remember { mutableStateOf(false) }
	var confirmDelete by remember { mutableStateOf(false) }
	val own = type.builtinKey == null
	Surface(shape = MaterialTheme.shapes.extraLarge, color = colors.surfaceContainer, modifier = modifier.fillMaxWidth()) {
		Column {
			Row(
				Modifier
					.fillMaxWidth()
					.combinedClickable(
						onClick = { if (onEditType != null) onEditType() else onAddSchedule() },
						onLongClick = { haptics.longPress(); menu = true },
						onLongClickLabel = stringResource(R.string.actions),
					)
					.padding(start = 16.dp, top = 16.dp, bottom = 12.dp, end = 4.dp),
				verticalAlignment = Alignment.CenterVertically,
				horizontalArrangement = Arrangement.spacedBy(14.dp),
			) {
				ItemIcon(recordIcon(type))
				Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
					Text(type.name, style = MaterialTheme.typography.titleLargeEmphasized, maxLines = 2, overflow = TextOverflow.Ellipsis)
					Text(
						fieldsSummary(type.fields),
						style = MaterialTheme.typography.bodyMedium,
						color = colors.onSurfaceVariant,
						maxLines = 1,
						overflow = TextOverflow.Ellipsis,
					)
				}
				RowActions(
					groups = listOfNotNull(
						listOfNotNull(
							onEditType?.let { MenuAction(stringResource(R.string.edit), Icons.Default.Edit, onClick = it) },
							MenuAction(stringResource(R.string.schedule_add), ActionIcons.schedule, onClick = onAddSchedule),
						),
						if (own) {
							listOf(MenuAction(stringResource(R.string.delete), Icons.Default.Delete, destructive = true) { confirmDelete = true })
						} else {
							listOf(MenuAction(stringResource(R.string.measurement_hide), Icons.Default.VisibilityOff, onClick = onRemove))
						},
					),
					open = menu,
					onOpenChange = { menu = it },
				)
			}
			HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.5f), modifier = Modifier.padding(horizontal = 16.dp))
			schedules.forEach { schedule ->
				ScheduleLine(
					schedule = schedule.asSchedule(),
					showDose = false,
					onEdit = { onEditSchedule(schedule) },
					onDelete = { onDeleteSchedule(schedule) },
				)
			}
			TextButton(onClick = onAddSchedule, shapes = ButtonDefaults.shapes(), modifier = Modifier.padding(start = 6.dp, bottom = 6.dp)) {
				Icon(ActionIcons.add, contentDescription = null, modifier = Modifier.size(18.dp))
				Spacer(Modifier.width(8.dp))
				Text(stringResource(R.string.schedule_add))
			}
		}
	}
	if (confirmDelete) {
		ConfirmDialog(
			title = stringResource(R.string.delete_record_type_title, type.name),
			text = stringResource(R.string.delete_record_type_text),
			confirmLabel = stringResource(R.string.delete),
			onConfirm = { confirmDelete = false; onDelete() },
			onDismiss = { confirmDelete = false },
		)
	}
}

/** Форма графика измерения: те же время, период и даты, что у графика приёма, но для вида записи [type]. */
@Composable
fun MeasurementScheduleSheet(
	existing: MeasurementSchedule?,
	type: RecordType,
	onDismiss: () -> Unit,
	onSave: (MeasurementSchedule) -> Unit,
) {
	val id = remember { existing?.id ?: UUID.randomUUID().toString() }
	val pattern = rememberPatternState(existing)
	var attempted by remember { mutableStateOf(false) }

	fun build() = MeasurementSchedule(
		id = id,
		typeId = type.id,
		times = pattern.times.distinct().sorted(),
		periodType = pattern.periodType,
		periodN = pattern.everyOrNull(),
		weekdayMask = pattern.weekdaysOrNull(),
		takeDays = pattern.takeOrNull(),
		pauseDays = pattern.pauseOrNull(),
		startDate = pattern.startDate,
		endDate = pattern.end,
		remindersEnabled = pattern.reminders,
		note = existing?.note.orEmpty(),
		createdAt = existing?.createdAt ?: 0,
	)

	val list = rememberLazyListState()
	val editing = rememberPatternEditing(pattern, list)
	val drag = rememberRotationDrag(pattern, editing, list)
	val scope = rememberCoroutineScope()
	LazyFormScreen(
		title = stringResource(if (existing == null) R.string.measurement_schedule_new else R.string.measurement_schedule_edit),
		onDismiss = onDismiss,
		list = list,
		onSave = {
			if (pattern.valid) {
				onSave(build())
			} else {
				attempted = true
				// Поле с ошибкой может быть за краем экрана; перед разделами графика — карточка вида записи
				scope.launch { list.animateScrollToItem(1 + (pattern.errorItem() ?: 0)) }
			}
		},
		dirty = rememberDirty(*pattern.dirtyValues()),
	) {
		item(key = "type") {
			Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth().padding(horizontal = FormEdge)) {
				Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
					ItemIcon(recordIcon(type))
					Text(type.name, style = MaterialTheme.typography.titleLargeEmphasized, modifier = Modifier.weight(1f), maxLines = 2)
				}
			}
		}
		schedulePatternItems(pattern, editing, drag, attempted)
	}
	SchedulePatternDialogs(pattern, editing)
}
