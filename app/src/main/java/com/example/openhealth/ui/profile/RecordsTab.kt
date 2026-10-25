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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Bloodtype
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.Mood
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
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
import com.example.openhealth.domain.DoseEvent
import com.example.openhealth.domain.DoseStatus
import com.example.openhealth.domain.FieldKind
import com.example.openhealth.domain.Medication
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

/** Строка ленты «Записи»: запись вида, отметка приёма или приём сегодня, ещё не отмеченный. */
private sealed interface Feed {
	val at: Long
	val key: String

	class Rec(val record: RecordEntry) : Feed {
		override val at = record.recordedAt
		override val key = "r-${record.id}"
	}

	class Dose(val event: DoseEvent) : Feed {
		override val at = event.plannedAt ?: event.takenAt
		override val key = "d-${event.id}"
	}

	class Planned(val dose: PlannedDose) : Feed {
		override val at = dose.plannedAt
		override val key = "p-${dose.schedule.id}@${dose.plannedAt}"
	}
}

/**
 * Раздел «Записи»: записи видов и отметки приёма в одной ленте по дням. Приёмы сегодня, которые ещё не отмечены,
 * можно взять или пропустить прямо здесь. При выбранном виде показываются только его записи.
 */
@Composable
fun RecordsTab(
	types: List<RecordType>?,
	typesById: Map<String, RecordType>,
	records: List<RecordEntry>?,
	doses: List<DoseEvent>?,
	plan: List<PlannedDose>?,
	medications: Map<String, Medication>,
	filter: String?,
	padding: PaddingValues,
	onFilter: (String?) -> Unit,
	onAdd: () -> Unit,
	onEdit: (RecordEntry) -> Unit,
	onDelete: (RecordEntry) -> Unit,
	onManageTypes: () -> Unit,
	allRecords: List<RecordEntry>? = null,
	onMark: (PlannedDose, DoseStatus?) -> Unit,
	onEditDose: (DoseEvent) -> Unit,
	onDeleteDose: (DoseEvent) -> Unit,
) {
	if (types == null || records == null || doses == null) {
		LoadingPane(padding)
		return
	}
	val yes = stringResource(R.string.yes)
	val no = stringResource(R.string.no)
	val pending = plan.orEmpty().filter { it.event == null }
	val feed = remember(records, doses, pending, filter) { buildFeed(records, doses, pending, filter) }
	val days = remember(feed) { feed.groupBy { it.at.toLocalDateTime().toLocalDate() } }
	ContentWidth {
		LazyColumn(
			Modifier.fillMaxSize(),
			contentPadding = listPadding(padding),
			verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
		) {
			item(key = "types-header") {
				SectionHeader(stringResource(R.string.record_types), action = stringResource(R.string.edit) to onManageTypes)
			}
			item(key = "type-all") {
				TypeCard(
					name = stringResource(R.string.record_all_types),
					icon = Icons.Default.EditNote,
					lastLine = null,
					count = allRecords.orEmpty().size,
					selected = filter == null,
					onClick = { onFilter(null) },
				)
			}
			types.forEach { type ->
				item(key = "type-${type.id}") {
					val own = allRecords.orEmpty().filter { it.typeId == type.id }
					val last = own.maxByOrNull { it.recordedAt }
					TypeCard(
						name = type.name,
						icon = recordIcon(type),
						lastLine = last?.let { formatRecordValues(type.fields, it.values, yes, no) + " · " + formatDate(it.recordedAt.toLocalDateTime().toLocalDate()) },
						count = own.size,
						selected = filter == type.id,
						onClick = { onFilter(type.id) },
					)
				}
			}
			if (feed.isEmpty()) {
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
				itemsIndexed(items, key = { _, f -> f.key }) { index, f ->
					when (f) {
						is Feed.Rec -> RecordRow(
							record = f.record,
							type = typesById[f.record.typeId],
							showType = filter == null,
							index = index,
							count = items.size,
							yes = yes,
							no = no,
							onEdit = onEdit,
							onDelete = onDelete,
							modifier = Modifier.animateItem(),
						)
						is Feed.Dose -> DoseRow(
							event = f.event,
							medication = medications[f.event.medicationId],
							index = index,
							count = items.size,
							onEdit = onEditDose,
							onDelete = onDeleteDose,
							modifier = Modifier.animateItem(),
						)
						is Feed.Planned -> PlannedRow(
							dose = f.dose,
							index = index,
							count = items.size,
							onMark = onMark,
							modifier = Modifier.animateItem(),
						)
					}
				}
			}
		}
	}
}

/** Лента: записи выбранного вида (или всех), отметки приёма — только при «Все», приёмы сегодня — ещё не отмеченные. */
private fun buildFeed(
	records: List<RecordEntry>,
	doses: List<DoseEvent>,
	pending: List<PlannedDose>,
	filter: String?,
): List<Feed> {
	val items = mutableListOf<Feed>()
	records.filter { filter == null || it.typeId == filter }.forEach { items += Feed.Rec(it) }
	if (filter == null) {
		doses.forEach { items += Feed.Dose(it) }
		pending.forEach { items += Feed.Planned(it) }
	}
	return items.sortedByDescending { it.at }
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

/** Отметка приёма: по графику — только чтение, вручную («выпил») — правка и удаление. */
@Composable
private fun DoseRow(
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
	val manual = event.scheduleId == null
	val time = formatTime((event.plannedAt ?: event.takenAt).toLocalDateTime().toLocalTime())
	val status = when {
		event.status == DoseStatus.TAKEN && manual -> stringResource(R.string.dose_manual_at, formatTime(event.takenAt.toLocalDateTime().toLocalTime()))
		event.status == DoseStatus.TAKEN -> stringResource(R.string.dose_taken, formatTime(event.takenAt.toLocalDateTime().toLocalTime()))
		else -> stringResource(R.string.dose_skipped)
	}
	SegmentedListItem(
		onClick = { if (manual) onEdit(event) },
		onLongClick = if (manual) ({ haptics.longPress(); menu = true }) else null,
		onLongClickLabel = stringResource(R.string.actions),
		shapes = ListItemDefaults.segmentedShapes(index, count),
		colors = rowColors(),
		modifier = modifier,
		leadingContent = { ItemIcon(Icons.Default.Medication) },
		supportingContent = {
			Text(
				listOfNotNull(time, status).joinToString(" · "),
				style = MaterialTheme.typography.bodySmall,
				color = if (event.status == DoseStatus.TAKEN) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
			)
		},
		trailingContent = if (!manual) null else ({
			RowActions(
				groups = listOf(
					listOf(MenuAction(stringResource(R.string.edit), Icons.Default.Edit) { onEdit(event) }),
					listOf(MenuAction(stringResource(R.string.delete), Icons.Default.Delete, destructive = true) { onDelete(event) }),
				),
				open = menu,
				onOpenChange = { menu = it },
			)
		}),
	) {
		Text(medication?.name ?: stringResource(R.string.medication_deleted), style = MaterialTheme.typography.titleMediumEmphasized)
	}
}

/** Приём по графику, ещё не отмеченный: взял или пропустил. */
@Composable
private fun PlannedRow(dose: PlannedDose, index: Int, count: Int, onMark: (PlannedDose, DoseStatus?) -> Unit, modifier: Modifier) {
	SegmentedListItem(
		// Касание ничего не отмечает: отметка — только кнопками справа
		onClick = {},
		shapes = ListItemDefaults.segmentedShapes(index, count),
		colors = rowColors(),
		modifier = modifier,
		leadingContent = { ItemIcon(Icons.Default.Medication) },
		supportingContent = {
			Text(
				listOf(formatTime(dose.plannedAt.toLocalDateTime().toLocalTime()), stringResource(R.string.dose_pending)).joinToString(" · "),
				style = MaterialTheme.typography.bodySmall,
				color = MaterialTheme.colorScheme.onSurfaceVariant,
			)
		},
		trailingContent = {
			Row(verticalAlignment = Alignment.CenterVertically) {
				TooltipIconButton(stringResource(R.string.dose_take), Icons.Default.Check, { onMark(dose, DoseStatus.TAKEN) })
				TooltipIconButton(stringResource(R.string.dose_skip), Icons.Default.Close, { onMark(dose, DoseStatus.SKIPPED) })
			}
		},
	) {
		Text(dose.medication.name, style = MaterialTheme.typography.titleMediumEmphasized)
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
	BuiltinRecordType.MEDICATION_INTAKE -> Icons.Default.Medication
	null -> Icons.Default.EditNote
}

/** Карточка вида записей: значок в круге, название, последнее значение и число записей. */
@Composable
private fun TypeCard(name: String, icon: ImageVector, lastLine: String?, count: Int, selected: Boolean, onClick: () -> Unit) {
	val colors = MaterialTheme.colorScheme
	Surface(
		onClick = onClick,
		shape = MaterialTheme.shapes.extraLarge,
		color = if (selected) colors.secondaryContainer else colors.surfaceContainer,
		modifier = Modifier.fillMaxWidth(),
	) {
		Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
			ItemIcon(icon, Modifier.size(52.dp))
			Column(Modifier.weight(1f)) {
				Text(name, style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
				Text(
					lastLine ?: stringResource(R.string.records_no_values),
					style = MaterialTheme.typography.bodySmall,
					color = colors.onSurfaceVariant,
					maxLines = 1,
					overflow = TextOverflow.Ellipsis,
				)
			}
			Text(count.toString(), style = MaterialTheme.typography.titleMediumEmphasized, color = colors.primary)
		}
	}
}
