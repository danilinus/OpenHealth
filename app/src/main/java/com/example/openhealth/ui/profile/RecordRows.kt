@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.profile

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import com.example.openhealth.ui.common.HealthConnectBadge
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Bloodtype
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.Mood
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Accessibility
import androidx.compose.material.icons.filled.Height
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Percent
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.WaterDrop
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.example.openhealth.R
import com.example.openhealth.ui.common.formatFieldValue
import com.example.openhealth.ui.common.isDailyTotal
import com.example.openhealth.domain.BuiltinRecordType
import com.example.openhealth.domain.FieldKind
import com.example.openhealth.domain.RecordEntry
import com.example.openhealth.domain.RecordField
import com.example.openhealth.domain.RecordType
import com.example.openhealth.ui.common.ItemIcon
import com.example.openhealth.ui.common.RecordIcons
import com.example.openhealth.ui.common.MenuAction
import com.example.openhealth.ui.common.RowActions
import com.example.openhealth.ui.common.formatTime
import com.example.openhealth.ui.common.rememberHaptics
import com.example.openhealth.ui.common.rowColors
import com.example.openhealth.ui.common.toLocalDateTime

/** Строка записи дня: значения крупно, ниже вид и время; касание — правка, удержание или ⋮ — меню. */
@Composable
internal fun RecordRow(
	record: RecordEntry,
	type: RecordType?,
	index: Int,
	count: Int,
	onEdit: (RecordEntry) -> Unit,
	onDelete: (RecordEntry) -> Unit,
	modifier: Modifier,
) {
	val haptics = rememberHaptics()
	var menu by remember { mutableStateOf(false) }
	val yes = stringResource(R.string.yes)
	val no = stringResource(R.string.no)
	val time = sleepRange(type, record) ?: formatTime(record.recordedAt.toLocalDateTime().toLocalTime())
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
				Row(verticalAlignment = Alignment.CenterVertically) {
					Text(
						listOfNotNull(type?.name, time).joinToString(" · "),
						style = MaterialTheme.typography.bodySmall,
						color = MaterialTheme.colorScheme.onSurfaceVariant,
					)
					// Данные из Health Connect помечены его значком, а не текстом в заметке
					if (record.fromHealthConnect) HealthConnectBadge(Modifier.padding(start = 6.dp))
				}
				if (record.userNote.isNotBlank()) Text(record.userNote, maxLines = 2, overflow = TextOverflow.Ellipsis)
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
			FieldKind.NUMBER -> if (field.isDailyTotal()) formatFieldValue(field, raw) else listOfNotNull(raw, field.unit).joinToString(" ")
			FieldKind.SCALE, FieldKind.TEXT -> raw
		}
	}.joinToString(" · ")

/** Значок вида: встроенные — свой, пользовательские — общий. */
internal fun recordIcon(type: RecordType?): ImageVector = recordIconFor(type?.builtinKey)

/** Значок по ключу встроенного вида; `null` — пользовательский вид. */
internal fun recordIconFor(key: BuiltinRecordType?): ImageVector = when (key) {
	BuiltinRecordType.WEIGHT -> RecordIcons.floorScale
	BuiltinRecordType.BLOOD_PRESSURE -> Icons.Default.Bloodtype
	BuiltinRecordType.PULSE -> Icons.Default.MonitorHeart
	BuiltinRecordType.MOOD -> Icons.Default.Mood
	BuiltinRecordType.EXERCISE -> Icons.Default.FitnessCenter
	BuiltinRecordType.MEDICATION_INTAKE -> Icons.Default.Medication
	BuiltinRecordType.TEMPERATURE -> Icons.Default.Thermostat
	BuiltinRecordType.GLUCOSE -> Icons.Default.WaterDrop
	BuiltinRecordType.SATURATION -> Icons.Default.Air
	BuiltinRecordType.STEPS -> Icons.Default.DirectionsWalk
	BuiltinRecordType.SLEEP -> Icons.Default.Bedtime
	BuiltinRecordType.BODY_FAT -> Icons.Default.Percent
	BuiltinRecordType.BONE_MASS -> Icons.Default.Accessibility
	BuiltinRecordType.LEAN_MASS -> Icons.Default.FitnessCenter
	BuiltinRecordType.BODY_WATER -> Icons.Default.WaterDrop
	BuiltinRecordType.BASAL_METABOLISM, BuiltinRecordType.ACTIVE_CALORIES -> Icons.Default.LocalFireDepartment
	BuiltinRecordType.HEIGHT -> Icons.Default.Height
	BuiltinRecordType.RESPIRATORY_RATE -> Icons.Default.Air
	BuiltinRecordType.VO2_MAX -> Icons.Default.Speed
	BuiltinRecordType.DISTANCE -> Icons.Default.Straighten
	null -> Icons.Default.EditNote
}

/** Промежуток сна «02:42–10:23»: начало считается от времени записи (конец сна) и длительности. У других видов — `null`. */
internal fun sleepRange(type: RecordType?, record: RecordEntry): String? {
	if (type?.builtinKey != BuiltinRecordType.SLEEP) return null
	val minutes = record.values["sleepMin"]?.toLongOrNull() ?: return null
	val end = record.recordedAt.toLocalDateTime()
	return formatTime(end.minusMinutes(minutes).toLocalTime()) + "–" + formatTime(end.toLocalTime())
}

/** Значения записи одной строкой, у сна с промежутком времени. */
internal fun recordDetail(type: RecordType, record: RecordEntry, yes: String, no: String): String =
	listOfNotNull(formatRecordValues(type.fields, record.values, yes, no).ifBlank { null }, sleepRange(type, record)).joinToString(" · ")
