@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.profile

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bloodtype
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Mood
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material.icons.filled.Tune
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.domain.BuiltinRecordType
import com.example.openhealth.domain.FieldKind
import com.example.openhealth.domain.RecordEntry
import com.example.openhealth.domain.RecordField
import com.example.openhealth.domain.RecordType
import com.example.openhealth.ui.common.ConnectedChoice
import com.example.openhealth.ui.common.ContentWidth
import com.example.openhealth.ui.common.EmptyState
import com.example.openhealth.ui.common.ItemIcon
import com.example.openhealth.ui.common.LoadingPane
import com.example.openhealth.ui.common.MenuAction
import com.example.openhealth.ui.common.RowActions
import com.example.openhealth.ui.common.SectionHeader
import com.example.openhealth.ui.common.TooltipIconButton
import com.example.openhealth.ui.common.formatDate
import com.example.openhealth.ui.common.formatTime
import com.example.openhealth.ui.common.listPadding
import com.example.openhealth.ui.common.rememberHaptics
import com.example.openhealth.ui.common.rowColors
import com.example.openhealth.ui.common.toLocalDateTime
import java.time.LocalDate

/** Вкладка «Записи»: выбор вида, записи по дням. Касание — правка, удержание — меню. */
@Composable
fun RecordsTab(
	types: List<RecordType>?,
	typesById: Map<String, RecordType>,
	records: List<RecordEntry>?,
	filter: String?,
	padding: PaddingValues,
	onFilter: (String?) -> Unit,
	onAdd: () -> Unit,
	onEdit: (RecordEntry) -> Unit,
	onDelete: (RecordEntry) -> Unit,
	onManageTypes: () -> Unit,
) {
	if (types == null || records == null) {
		LoadingPane(padding)
		return
	}
	val yes = stringResource(R.string.yes)
	val no = stringResource(R.string.no)
	val days = remember(records) { records.sortedByDescending { it.recordedAt }.groupBy { it.recordedAt.toLocalDateTime().toLocalDate() } }
	ContentWidth {
		LazyColumn(
			Modifier.fillMaxSize(),
			contentPadding = listPadding(padding),
			verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
		) {
			item(key = "filter") {
				Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
					Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
						ConnectedChoice(
							options = listOf<Pair<String?, String>>(null to stringResource(R.string.record_all_types)) +
								types.map { it.id to it.name },
							selected = filter,
							onSelect = onFilter,
							fillWidth = false,
						)
					}
					TooltipIconButton(stringResource(R.string.record_types), Icons.Default.Tune, onManageTypes)
				}
			}
			if (records.isEmpty()) {
				item(key = "empty") {
					EmptyState(
						icon = Icons.Default.EditNote,
						title = stringResource(R.string.records_empty_title),
						text = stringResource(R.string.records_empty_text),
						primaryAction = stringResource(R.string.record_add) to onAdd,
					)
				}
			}
			days.forEach { (day, items) ->
				item(key = "day-$day") { SectionHeader(dayLabel(day)) }
				itemsIndexed(items, key = { _, record -> record.id }) { index, record ->
					RecordRow(
						record = record,
						type = typesById[record.typeId],
						showType = filter == null,
						index = index,
						count = items.size,
						yes = yes,
						no = no,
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
private fun dayLabel(day: LocalDate): String {
	val today = LocalDate.now()
	return when (day) {
		today -> stringResource(R.string.day_today)
		today.minusDays(1) -> stringResource(R.string.day_yesterday)
		else -> formatDate(day)
	}
}

@Composable
private fun RecordRow(
	record: RecordEntry,
	type: RecordType?,
	showType: Boolean,
	index: Int,
	count: Int,
	yes: String,
	no: String,
	onEdit: (RecordEntry) -> Unit,
	onDelete: (RecordEntry) -> Unit,
	modifier: Modifier,
) {
	val haptics = rememberHaptics()
	var menu by remember { mutableStateOf(false) }
	val time = formatTime(record.recordedAt.toLocalDateTime().toLocalTime())
	val values = type?.let { formatRecordValues(it.fields, record.values, yes, no) }.orEmpty()
	SegmentedListItem(
		onClick = { onEdit(record) },
		onLongClick = { haptics.longPress(); menu = true },
		onLongClickLabel = stringResource(R.string.actions),
		shapes = ListItemDefaults.segmentedShapes(index, count),
		colors = rowColors(),
		modifier = modifier,
		leadingContent = { ItemIcon(recordIcon(type)) },
		supportingContent = {
			Column {
				Text(
					listOfNotNull(if (showType) type?.name else null, time).joinToString(" · "),
					style = MaterialTheme.typography.bodySmall,
					color = MaterialTheme.colorScheme.onSurfaceVariant,
				)
				if (record.note.isNotBlank()) Text(record.note, maxLines = 2, overflow = TextOverflow.Ellipsis)
			}
		},
		trailingContent = {
			RowActions(
				groups = listOf(
					listOf(MenuAction(stringResource(R.string.edit), Icons.Default.Edit) { onEdit(record) }),
					listOf(MenuAction(stringResource(R.string.delete), Icons.Default.Delete, destructive = true) { onDelete(record) }),
				),
				open = menu,
				onOpenChange = { menu = it },
			)
		},
	) {
		Text(values.ifBlank { type?.name.orEmpty() }, style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 2)
	}
}

/** Значения записи одной строкой: «72 кг», «Да», «4», текст как есть. Поля без значения пропускаются. */
internal fun formatRecordValues(fields: List<RecordField>, values: Map<String, String>, yes: String, no: String): String =
	fields.mapNotNull { field ->
		val raw = values[field.key]?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
		when (field.kind) {
			FieldKind.BOOLEAN -> if (raw == "true") yes else no
			FieldKind.NUMBER -> listOfNotNull(raw, field.unit).joinToString(" ")
			FieldKind.SCALE, FieldKind.TEXT -> raw
		}
	}.joinToString(" · ")

/** Значок вида: встроенные — свой, пользовательские — общий. */
internal fun recordIcon(type: RecordType?): ImageVector = when (type?.builtinKey) {
	BuiltinRecordType.WEIGHT -> Icons.Default.Scale
	BuiltinRecordType.BLOOD_PRESSURE -> Icons.Default.Bloodtype
	BuiltinRecordType.PULSE -> Icons.Default.MonitorHeart
	BuiltinRecordType.MOOD -> Icons.Default.Mood
	BuiltinRecordType.EXERCISE -> Icons.Default.FitnessCenter
	null -> Icons.Default.EditNote
}
