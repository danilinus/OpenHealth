@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Button
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.domain.BuiltinRecordType
import com.example.openhealth.domain.BuiltinRecordTypes
import com.example.openhealth.domain.FieldKind
import com.example.openhealth.domain.RecordField
import com.example.openhealth.domain.RecordReminder
import java.time.LocalTime
import com.example.openhealth.ui.common.FormSection
import com.example.openhealth.ui.common.SwitchLine
import com.example.openhealth.ui.common.TimeField
import com.example.openhealth.domain.RecordType
import com.example.openhealth.ui.common.ConfirmDialog
import com.example.openhealth.ui.common.ConnectedChoice
import com.example.openhealth.ui.common.EditSheet
import com.example.openhealth.ui.common.HapticSwitch
import com.example.openhealth.ui.common.ItemIcon
import com.example.openhealth.ui.common.MenuAction
import com.example.openhealth.ui.common.RowActions
import com.example.openhealth.ui.common.formatAmount
import com.example.openhealth.ui.common.isOptionalAmount
import com.example.openhealth.ui.common.parseAmount
import com.example.openhealth.ui.common.rememberDirty
import com.example.openhealth.ui.common.rowColors
import java.math.BigDecimal
import java.util.UUID

/** Больше стольких шагов шкалы не делаем: каждый шаг — кнопка в ряду. */
private const val SCALE_MAX_STEPS = 9

/**
 * Список видов записей. Встроенные шаблоны и свои виды включаются и выключаются переключателем:
 * выключенный вид остаётся в базе, но не показывается при записи. Свои виды правятся и удаляются через меню.
 */
@Composable
fun RecordTypesSheet(
	types: List<RecordType>,
	onDismiss: () -> Unit,
	onAdd: () -> Unit,
	onEdit: (RecordType) -> Unit,
	onDelete: (RecordType) -> Unit,
	onActivateTemplate: (BuiltinRecordType) -> Unit,
	onSetActive: (RecordType, Boolean) -> Unit,
) {
	var deleting by remember { mutableStateOf<RecordType?>(null) }
	val own = types.filter { it.builtinKey == null && !it.deleted }.sortedBy { it.sortOrder }
	ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
		Column(
			Modifier.navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 16.dp).verticalScroll(rememberScrollState()),
			verticalArrangement = Arrangement.spacedBy(12.dp),
		) {
			Text(stringResource(R.string.record_types), style = MaterialTheme.typography.headlineSmall)
			Text(stringResource(R.string.record_type_builtin_section), style = MaterialTheme.typography.labelLarge)
			Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
				// «Приём лекарства» дублирует отметки приёма: показываем его, только если он уже включён
				val templates = BuiltinRecordTypes.templates.filter { template ->
					template.key != BuiltinRecordType.MEDICATION_INTAKE || types.any { it.builtinKey == template.key && it.active }
				}
				templates.forEachIndexed { index, template ->
					val type = types.firstOrNull { it.builtinKey == template.key }
					val active = type?.active == true
					TypeRow(
						name = template.name,
						icon = recordIcon(type ?: RecordType(id = "", name = template.name, builtinKey = template.key, fields = emptyList())),
						supporting = fieldsSummary(template.fields),
						active = active,
						index = index,
						count = templates.size,
						onToggle = { if (type == null) onActivateTemplate(template.key) else onSetActive(type, !active) },
						onOpen = null,
						menu = null,
					)
				}
			}
			if (own.isNotEmpty()) {
				Text(stringResource(R.string.record_type_own_section), style = MaterialTheme.typography.labelLarge)
				Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
					own.forEachIndexed { index, type ->
						TypeRow(
							name = type.name,
							icon = recordIcon(type),
							supporting = fieldsSummary(type.fields),
							active = type.active,
							index = index,
							count = own.size,
							onToggle = { onSetActive(type, !type.active) },
							onOpen = { onEdit(type) },
							menu = listOf(
								listOf(MenuAction(stringResource(R.string.edit), Icons.Default.Edit) { onEdit(type) }),
								listOf(MenuAction(stringResource(R.string.delete), Icons.Default.Delete, destructive = true) { deleting = type }),
							),
						)
					}
				}
			}
			Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				OutlinedButton(shapes = ButtonDefaults.shapes(), onClick = onAdd, modifier = Modifier.weight(1f)) {
					Text(stringResource(R.string.record_type_new))
				}
				Button(shapes = ButtonDefaults.shapes(), onClick = onDismiss, modifier = Modifier.weight(1f)) {
					Text(stringResource(R.string.ok))
				}
			}
		}
	}
	deleting?.let { type ->
		ConfirmDialog(
			title = stringResource(R.string.delete_record_type_title, type.name),
			text = stringResource(R.string.delete_record_type_text),
			confirmLabel = stringResource(R.string.delete),
			onConfirm = { onDelete(type); deleting = null },
			onDismiss = { deleting = null },
		)
	}
}

/** Строка вида: переключатель «показывать в записях»; касание — [onOpen] или переключение, если открыть нельзя. */
@Composable
private fun TypeRow(
	name: String,
	icon: androidx.compose.ui.graphics.vector.ImageVector,
	supporting: String,
	active: Boolean,
	index: Int,
	count: Int,
	onToggle: () -> Unit,
	onOpen: (() -> Unit)?,
	menu: List<List<MenuAction>>?,
) {
	var open by remember { mutableStateOf(false) }
	SegmentedListItem(
		onClick = onOpen ?: onToggle,
		shapes = ListItemDefaults.segmentedShapes(index, count),
		colors = rowColors(),
		leadingContent = { ItemIcon(icon) },
		supportingContent = {
			Text(supporting, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
		},
		trailingContent = {
			Row(verticalAlignment = Alignment.CenterVertically) {
				HapticSwitch(checked = active, onCheckedChange = { onToggle() })
				if (menu != null) RowActions(groups = menu, open = open, onOpenChange = { open = it })
			}
		},
	) {
		Text(name, style = MaterialTheme.typography.titleMediumEmphasized)
	}
}

/** Редактор вида: название и список полей. Поле правится на отдельном листе [FieldSheet]. */
/**
 * [isNew] — вид ещё не сохранён (в том числе включаемый по шаблону): заголовок «Новое…». У встроенного вида название
 * и поля не меняются, правится только график напоминаний. Все остальные свойства вида при сохранении сохраняются.
 */
@Composable
fun RecordTypeSheet(
	existing: RecordType?,
	nextSortOrder: Int,
	onDismiss: () -> Unit,
	onSave: (RecordType) -> Unit,
	isNew: Boolean = existing == null,
	measurement: Boolean = false,
) {
	val id = remember { existing?.id ?: UUID.randomUUID().toString() }
	val builtin = existing?.builtinKey != null
	var name by remember { mutableStateOf(existing?.name.orEmpty()) }
	var fields by remember { mutableStateOf(existing?.fields.orEmpty()) }
	var remind by remember { mutableStateOf(existing?.reminder?.enabled ?: false) }
	var intervalText by remember { mutableStateOf((existing?.reminder?.intervalDays ?: 1).toString()) }
	var time by remember { mutableStateOf(existing?.reminder?.time ?: LocalTime.of(9, 0)) }
	var editing by remember { mutableStateOf<FieldEdit?>(null) }
	var attempted by remember { mutableStateOf(false) }
	val interval = intervalText.toIntOrNull()?.takeIf { it >= 1 }
	val intervalError = remind && interval == null

	EditSheet(
		title = stringResource(
			when {
				measurement -> if (isNew) R.string.measurement_new else R.string.measurement_edit
				isNew -> R.string.record_type_new
				else -> R.string.record_type_edit
			},
		),
		saveLabel = stringResource(R.string.save),
		saveEnabled = true,
		onDismiss = onDismiss,
		onSave = {
			if (name.isBlank() || fields.isEmpty() || intervalError) {
				attempted = true
			} else {
				val reminder = RecordReminder(enabled = remind, intervalDays = interval ?: existing?.reminder?.intervalDays ?: 1, time = time)
				onSave(
					existing?.copy(name = name.trim(), fields = fields, reminder = reminder, active = true)
						?: RecordType(
							id = id,
							name = name.trim(),
							active = true,
							fields = fields,
							sortOrder = nextSortOrder,
							reminder = reminder,
						),
				)
			}
		},
		dirty = rememberDirty(name, fields, remind, intervalText, time),
	) {
		OutlinedTextField(
			value = name,
			onValueChange = { name = it },
			singleLine = true,
			enabled = !builtin,
			label = { Text(stringResource(R.string.record_type_name)) },
			placeholder = if (measurement && !builtin) ({ Text(stringResource(R.string.measurement_custom_hint)) }) else null,
			isError = attempted && name.isBlank(),
			supportingText = if (attempted && name.isBlank()) ({ Text(stringResource(R.string.error_name_empty)) }) else null,
			modifier = Modifier.fillMaxWidth(),
		)
		Text(stringResource(R.string.record_fields), style = MaterialTheme.typography.labelLarge)
		if (builtin) {
			Text(
				listOf(fieldsSummary(fields), stringResource(R.string.measurement_builtin_fields)).joinToString("\n"),
				style = MaterialTheme.typography.bodyMedium,
				color = MaterialTheme.colorScheme.onSurfaceVariant,
			)
		} else {
			if (attempted && fields.isEmpty()) {
				Text(stringResource(R.string.error_fields_empty), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
			}
			Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
				fields.forEachIndexed { index, field ->
					FieldRow(
						field = field,
						index = index,
						count = fields.size,
						onEdit = { editing = FieldEdit(index) },
						onDelete = { fields = fields - field },
					)
				}
			}
			OutlinedButton(shapes = ButtonDefaults.shapes(), onClick = { editing = FieldEdit(null) }, modifier = Modifier.fillMaxWidth()) {
				Text(stringResource(R.string.field_add))
			}
		}
		// График: напоминание раз в N дней в заданное время (отсчёт от последней записи)
		FormSection(stringResource(R.string.measurement_schedule_section)) {
			SwitchLine(title = stringResource(R.string.measurement_reminders), checked = remind, onCheckedChange = { remind = it })
			if (remind) {
				Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
					OutlinedTextField(
						value = intervalText,
						onValueChange = { intervalText = it.filter(Char::isDigit) },
						singleLine = true,
						label = { Text(stringResource(R.string.measurement_interval)) },
						isError = attempted && intervalError,
						keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
						modifier = Modifier.weight(1f),
					)
					TimeField(stringResource(R.string.measurement_time), time, onChange = { time = it }, modifier = Modifier.weight(1f))
				}
				if (attempted && intervalError) {
					Text(stringResource(R.string.error_interval), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
				}
			}
		}
	}

	when (val edit = editing) {
		null -> Unit
		else -> FieldSheet(
			existing = edit.index?.let { fields[it] },
			onDismiss = { editing = null },
			onSave = { field ->
				fields = if (edit.index == null) fields + field else fields.map { if (it.key == field.key) field else it }
				editing = null
			},
		)
	}
}

/** Какое поле правим: индекс в списке или `null` — новое. */
private class FieldEdit(val index: Int?)

@Composable
private fun FieldRow(field: RecordField, index: Int, count: Int, onEdit: () -> Unit, onDelete: () -> Unit) {
	var menu by remember { mutableStateOf(false) }
	SegmentedListItem(
		onClick = onEdit,
		shapes = ListItemDefaults.segmentedShapes(index, count),
		colors = rowColors(),
		supportingContent = {
			Text(
				listOfNotNull(kindLabel(field.kind), field.unit).joinToString(" · "),
				style = MaterialTheme.typography.bodySmall,
				color = MaterialTheme.colorScheme.onSurfaceVariant,
			)
		},
		trailingContent = {
			RowActions(
				groups = listOf(
					listOf(MenuAction(stringResource(R.string.edit), Icons.Default.Edit, onClick = onEdit)),
					listOf(MenuAction(stringResource(R.string.delete), Icons.Default.Delete, destructive = true, onClick = onDelete)),
				),
				open = menu,
				onOpenChange = { menu = it },
			)
		},
	) {
		Text(field.label, style = MaterialTheme.typography.titleMedium)
	}
}

@Composable
private fun kindLabel(kind: FieldKind): String = stringResource(
	when (kind) {
		FieldKind.NUMBER -> R.string.kind_number
		FieldKind.TEXT -> R.string.kind_text
		FieldKind.BOOLEAN -> R.string.kind_boolean
		FieldKind.SCALE -> R.string.kind_scale
	},
)

/** Лист поля: название, тип значения, единица и границы. Ключ поля сохраняется при правке. */
@Composable
private fun FieldSheet(existing: RecordField?, onDismiss: () -> Unit, onSave: (RecordField) -> Unit) {
	val key = remember { existing?.key ?: "field_" + UUID.randomUUID().toString().take(8) }
	var label by remember { mutableStateOf(existing?.label.orEmpty()) }
	var kind by remember { mutableStateOf(existing?.kind ?: FieldKind.NUMBER) }
	var unit by remember { mutableStateOf(existing?.unit.orEmpty()) }
	var min by remember { mutableStateOf(formatAmount(existing?.min)) }
	var max by remember { mutableStateOf(formatAmount(existing?.max)) }
	var required by remember { mutableStateOf(existing?.required ?: false) }
	var attempted by remember { mutableStateOf(false) }

	val hasRange = kind == FieldKind.NUMBER || kind == FieldKind.SCALE
	val minValue = parseAmount(min)
	val maxValue = parseAmount(max)
	// Шкала — целые границы и не больше SCALE_MAX_STEPS + 1 значений: это кнопки в ряд
	val scaleValid = minValue != null && maxValue != null && minValue < maxValue &&
		maxValue.subtract(minValue) <= BigDecimal(SCALE_MAX_STEPS) &&
		minValue.stripTrailingZeros().scale() <= 0 && maxValue.stripTrailingZeros().scale() <= 0
	val rangeValid = when {
		!hasRange -> true
		kind == FieldKind.SCALE -> scaleValid
		else -> isOptionalAmount(min) && isOptionalAmount(max) && (minValue == null || maxValue == null || minValue <= maxValue)
	}

	EditSheet(
		title = stringResource(if (existing == null) R.string.field_new else R.string.field_edit),
		saveLabel = stringResource(R.string.save),
		saveEnabled = true,
		onDismiss = onDismiss,
		onSave = {
			if (label.isBlank() || !rangeValid) {
				attempted = true
			} else {
				onSave(
					RecordField(
						key = key,
						label = label.trim(),
						kind = kind,
						unit = unit.trim().takeIf { kind == FieldKind.NUMBER && it.isNotEmpty() },
						min = if (hasRange) minValue else null,
						max = if (hasRange) maxValue else null,
						required = required,
					),
				)
			}
		},
		dirty = rememberDirty(label, kind, unit, min, max, required),
	) {
		OutlinedTextField(
			value = label,
			onValueChange = { label = it },
			singleLine = true,
			label = { Text(stringResource(R.string.field_label)) },
			isError = attempted && label.isBlank(),
			supportingText = if (attempted && label.isBlank()) ({ Text(stringResource(R.string.error_label_empty)) }) else null,
			modifier = Modifier.fillMaxWidth(),
		)
		Text(stringResource(R.string.field_kind), style = MaterialTheme.typography.labelLarge)
		ConnectedChoice(
			options = listOf(
				FieldKind.NUMBER to stringResource(R.string.kind_number),
				FieldKind.TEXT to stringResource(R.string.kind_text),
				FieldKind.BOOLEAN to stringResource(R.string.kind_boolean),
				FieldKind.SCALE to stringResource(R.string.kind_scale),
			),
			selected = kind,
			onSelect = { kind = it },
		)
		if (kind == FieldKind.NUMBER) {
			OutlinedTextField(
				value = unit,
				onValueChange = { unit = it },
				singleLine = true,
				label = { Text(stringResource(R.string.field_unit)) },
				modifier = Modifier.fillMaxWidth(),
			)
		}
		if (hasRange) {
			Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				OutlinedTextField(
					value = min,
					onValueChange = { min = it },
					singleLine = true,
					label = { Text(stringResource(R.string.field_min)) },
					keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
					modifier = Modifier.weight(1f),
				)
				OutlinedTextField(
					value = max,
					onValueChange = { max = it },
					singleLine = true,
					label = { Text(stringResource(R.string.field_max)) },
					keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
					modifier = Modifier.weight(1f),
				)
			}
			if (attempted && !rangeValid) {
				val message = if (kind == FieldKind.SCALE) R.string.error_scale else R.string.error_min_max
				Text(stringResource(message), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
			}
		}
		Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
			Text(stringResource(R.string.field_required), modifier = Modifier.weight(1f))
			HapticSwitch(checked = required, onCheckedChange = { required = it })
		}
	}
}

/** Поля вида одной строкой: «Систолическое, Диастолическое, Пульс · мм рт. ст.». */
internal fun fieldsSummary(fields: List<RecordField>): String {
	val units = fields.mapNotNull { it.unit }.distinct()
	return (listOf(fields.joinToString(", ") { it.label }) + units).joinToString(" · ")
}
