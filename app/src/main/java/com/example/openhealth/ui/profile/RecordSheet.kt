@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.profile

import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.AssistChip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import com.example.openhealth.domain.FieldKind
import com.example.openhealth.domain.RecordEntry
import com.example.openhealth.domain.RecordField
import com.example.openhealth.domain.RecordFieldError
import com.example.openhealth.domain.RecordType
import com.example.openhealth.domain.RecordValidation
import com.example.openhealth.ui.common.ConnectedChoice
import com.example.openhealth.ui.common.DateField
import com.example.openhealth.ui.common.EditSheet
import com.example.openhealth.ui.common.HapticSwitch
import com.example.openhealth.ui.common.TimeField
import com.example.openhealth.ui.common.formatAmount
import com.example.openhealth.ui.common.normalizeAmount
import com.example.openhealth.ui.common.rememberDirty
import com.example.openhealth.ui.common.toEpochMillis
import com.example.openhealth.ui.common.toLocalDateTime
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.UUID

/**
 * Лист записи: вид (если не задан), дата и время, значения полей и заметка.
 * Ошибки показываются после первой попытки сохранить, чтобы не мешать вводу.
 */
@Composable
fun RecordSheet(
	types: List<RecordType>,
	initialType: RecordType?,
	existing: RecordEntry?,
	onDismiss: () -> Unit,
	onSave: (RecordEntry) -> Unit,
	/** Момент новой записи (день, выбранный в Дневнике); `null` — сейчас. */
	initialAt: LocalDateTime? = null,
	/** Открыть список видов: включить или выключить виды, создать свой. */
	onManageTypes: () -> Unit = {},
) {
	val id = remember { existing?.id ?: UUID.randomUUID().toString() }
	var typeId by remember { mutableStateOf(existing?.typeId ?: initialType?.id ?: types.firstOrNull()?.id) }
	// Виды могут прийти чуть позже открытия листа (их только что включили): тогда берём первый
	val type = types.firstOrNull { it.id == typeId } ?: types.firstOrNull() ?: return
	val start = existing?.recordedAt?.toLocalDateTime() ?: initialAt ?: LocalDateTime.now()
	var date by remember { mutableStateOf(start.toLocalDate()) }
	var time by remember { mutableStateOf<LocalTime>(start.toLocalTime()) }
	var values by remember(type.id) { mutableStateOf(initialValues(type, existing)) }
	var note by remember { mutableStateOf(existing?.note.orEmpty()) }
	var attempted by remember { mutableStateOf(false) }

	val prepared = canonicalValues(type, values)
	val errors = RecordValidation.validate(type.fields, prepared)

	EditSheet(
		title = stringResource(if (existing == null) R.string.record_new else R.string.record_edit),
		saveLabel = stringResource(R.string.save),
		saveEnabled = true,
		onDismiss = onDismiss,
		onSave = {
			if (errors.isNotEmpty()) {
				attempted = true
			} else {
				onSave(
					RecordEntry(
						id = id,
						typeId = type.id,
						recordedAt = LocalDateTime.of(date, time).toEpochMillis(),
						values = prepared,
						note = note.trim(),
						createdAt = existing?.createdAt ?: 0,
					),
				)
			}
		},
		dirty = rememberDirty(typeId, date, time, values, note),
	) {
		if (existing == null) {
			FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
				types.forEach { option ->
					FilterChip(
						selected = option.id == type.id,
						onClick = { typeId = option.id },
						label = { Text(option.name) },
						leadingIcon = { Icon(recordIcon(option), contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) },
					)
				}
				AssistChip(
					onClick = onManageTypes,
					label = { Text(stringResource(R.string.record_types_short)) },
					leadingIcon = { Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(AssistChipDefaults.IconSize)) },
				)
			}
		}
		Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
			DateField(stringResource(R.string.record_date), date, onChange = { date = it }, modifier = Modifier.weight(1f))
			TimeField(stringResource(R.string.record_time), time, onChange = { time = it }, modifier = Modifier.weight(1f))
		}
		type.fields.forEach { field ->
			val raw = values[field.key].orEmpty()
			val error = errors[field.key]?.takeIf { attempted }
			val message = error?.let { fieldErrorText(it, field) }
			val unit = field.unit
			when (field.kind) {
				FieldKind.NUMBER -> OutlinedTextField(
					value = raw,
					onValueChange = { values = values + (field.key to it) },
					singleLine = true,
					label = { Text(field.label) },
					suffix = if (unit == null) null else ({ Text(unit) }),
					keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
					isError = message != null,
					supportingText = if (message == null) null else ({ Text(message) }),
					modifier = Modifier.fillMaxWidth(),
				)
				FieldKind.TEXT -> OutlinedTextField(
					value = raw,
					onValueChange = { values = values + (field.key to it) },
					label = { Text(field.label) },
					isError = message != null,
					supportingText = if (message == null) null else ({ Text(message) }),
					modifier = Modifier.fillMaxWidth(),
				)
				FieldKind.BOOLEAN -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
					Text(field.label, modifier = Modifier.weight(1f))
					HapticSwitch(checked = raw == "true", onCheckedChange = { values = values + (field.key to it.toString()) })
				}
				FieldKind.SCALE -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
					Text(field.label, style = MaterialTheme.typography.labelLarge)
					val from = field.min?.toInt() ?: 1
					val to = field.max?.toInt() ?: 5
					ConnectedChoice(
						options = (from..to).map { it.toString() to it.toString() },
						selected = raw.takeIf { it.isNotBlank() },
						onSelect = { values = values + (field.key to it) },
					)
					if (message != null) Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
				}
			}
		}
		// У встроенного вида «Настроение» заметка уже есть среди полей — общую не дублируем
		if (type.fields.none { it.key == "note" }) {
			OutlinedTextField(
				value = note,
				onValueChange = { note = it },
				label = { Text(stringResource(R.string.note)) },
				modifier = Modifier.fillMaxWidth(),
			)
		}
	}
}

/** Начальные значения: при правке — сохранённые, у логических полей по умолчанию «нет». */
private fun initialValues(type: RecordType, existing: RecordEntry?): Map<String, String> {
	if (existing != null && existing.typeId == type.id) return existing.values
	return type.fields.filter { it.kind == FieldKind.BOOLEAN }.associate { it.key to "false" }
}

/** Значения в том виде, в каком их примет проверка и сохранит запись: без пустых, числа с точкой и без лишних нулей. */
private fun canonicalValues(type: RecordType, values: Map<String, String>): Map<String, String> {
	val result = LinkedHashMap<String, String>()
	for (field in type.fields) {
		val raw = values[field.key]?.trim().orEmpty()
		if (raw.isEmpty()) continue
		result[field.key] = when (field.kind) {
			FieldKind.NUMBER, FieldKind.SCALE -> normalizeAmount(raw).toBigDecimalOrNull()?.stripTrailingZeros()?.toPlainString() ?: normalizeAmount(raw)
			FieldKind.TEXT, FieldKind.BOOLEAN -> raw
		}
	}
	return result
}

@Composable
private fun fieldErrorText(error: RecordFieldError, field: RecordField): String = when (error) {
	RecordFieldError.REQUIRED -> stringResource(R.string.error_field_required)
	RecordFieldError.NOT_A_NUMBER -> stringResource(R.string.error_number)
	RecordFieldError.OUT_OF_RANGE -> stringResource(R.string.error_range, formatAmount(field.min), formatAmount(field.max))
	RecordFieldError.NOT_BOOLEAN, RecordFieldError.UNKNOWN_FIELD -> stringResource(R.string.error_value)
}
