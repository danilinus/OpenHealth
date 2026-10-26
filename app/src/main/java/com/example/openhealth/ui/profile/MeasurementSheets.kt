@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.profile

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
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
	onDismiss: () -> Unit,
	onPickTemplate: (BuiltinRecordType) -> Unit,
	onCustom: () -> Unit,
) {
	val templates = BuiltinRecordTypes.templates.filter { it.key != BuiltinRecordType.MEDICATION_INTAKE }
	ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
		Column(
			Modifier.navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 16.dp).verticalScroll(rememberScrollState()),
			verticalArrangement = Arrangement.spacedBy(12.dp),
		) {
			Text(stringResource(R.string.measurement_pick_title), style = MaterialTheme.typography.headlineSmall)
			Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
				templates.forEachIndexed { index, template ->
					val added = types.any { it.builtinKey == template.key && it.active }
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
 * Карточка измерения на вкладке «Лечение»: значок, название и график напоминаний. Касание — правка, удержание — меню.
 * Встроенное измерение можно только убрать из списка, своё — удалить вместе с записями.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MeasurementCard(
	type: RecordType,
	onEdit: () -> Unit,
	onHide: () -> Unit,
	onDelete: () -> Unit,
	modifier: Modifier = Modifier,
) {
	val haptics = rememberHaptics()
	var menu by remember { mutableStateOf(false) }
	var confirmDelete by remember { mutableStateOf(false) }
	val own = type.builtinKey == null
	Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer, modifier = modifier.fillMaxWidth()) {
		Row(
			Modifier
				.fillMaxWidth()
				.combinedClickable(
					onClick = onEdit,
					onLongClick = { haptics.longPress(); menu = true },
					onLongClickLabel = stringResource(R.string.actions),
				)
				.padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(14.dp),
		) {
			ItemIcon(recordIcon(type))
			Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
				Text(type.name, style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 2, overflow = TextOverflow.Ellipsis)
				Text(
					measurementScheduleText(type),
					style = MaterialTheme.typography.bodyMedium,
					color = MaterialTheme.colorScheme.onSurfaceVariant,
					maxLines = 1,
					overflow = TextOverflow.Ellipsis,
				)
			}
			RowActions(
				groups = listOf(
					listOf(MenuAction(stringResource(R.string.edit), Icons.Default.Edit, onClick = onEdit)),
					if (own) {
						listOf(MenuAction(stringResource(R.string.delete), Icons.Default.Delete, destructive = true) { confirmDelete = true })
					} else {
						listOf(MenuAction(stringResource(R.string.measurement_hide), Icons.Default.VisibilityOff, onClick = onHide))
					},
				),
				open = menu,
				onOpenChange = { menu = it },
			)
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

/** График измерения словами: «Каждый день в 09:00», «Каждые 3 дн. в 09:00» или «Без напоминаний». */
@Composable
internal fun measurementScheduleText(type: RecordType): String {
	val reminder = type.reminder
	if (!reminder.enabled) return stringResource(R.string.measurement_no_reminders)
	val time = formatTime(reminder.time)
	return if (reminder.intervalDays == 1) {
		stringResource(R.string.measurement_every_day, time)
	} else {
		stringResource(R.string.measurement_every_n, reminder.intervalDays, time)
	}
}
