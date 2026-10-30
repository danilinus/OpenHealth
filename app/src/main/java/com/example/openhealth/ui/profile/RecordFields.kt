@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.example.openhealth.ui.common.ConnectedChoice
import com.example.openhealth.ui.common.HapticSwitch
import com.example.openhealth.ui.common.formatAmount
import com.example.openhealth.ui.common.normalizeAmount

/**
 * Поля значений вида записи: число, текст, переключатель или шкала. Ошибки показываются после первой попытки сохранить
 * ([attempted]), чтобы не мешать вводу. [onChange] получает новый набор значений целиком.
 */
@Composable
internal fun RecordFieldInputs(
	type: RecordType,
	values: Map<String, String>,
	errors: Map<String, RecordFieldError>,
	attempted: Boolean,
	onChange: (Map<String, String>) -> Unit,
) {
	Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
		type.fields.forEach { field ->
			val raw = values[field.key].orEmpty()
			val message = errors[field.key]?.takeIf { attempted }?.let { fieldErrorText(it, field) }
			val unit = field.unit
			when (field.kind) {
				FieldKind.NUMBER -> OutlinedTextField(
					value = raw,
					onValueChange = { onChange(values + (field.key to it)) },
					singleLine = true,
					label = { Text(field.label) },
					suffix = if (unit == null) null else ({ Text(unit) }),
					keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
					isError = message != null,
					supportingText = if (message == null) null else ({ Text(message) }),
					shape = MaterialTheme.shapes.large,
					modifier = Modifier.fillMaxWidth(),
				)
				FieldKind.TEXT -> OutlinedTextField(
					value = raw,
					onValueChange = { onChange(values + (field.key to it)) },
					label = { Text(field.label) },
					isError = message != null,
					supportingText = if (message == null) null else ({ Text(message) }),
					shape = MaterialTheme.shapes.large,
					modifier = Modifier.fillMaxWidth(),
				)
				FieldKind.BOOLEAN -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
					Text(field.label, modifier = Modifier.weight(1f))
					HapticSwitch(checked = raw == "true", onCheckedChange = { onChange(values + (field.key to it.toString())) })
				}
				FieldKind.SCALE -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
					Text(field.label, style = MaterialTheme.typography.labelLarge)
					val from = field.min?.toInt() ?: 1
					val to = field.max?.toInt() ?: 5
					ConnectedChoice(
						options = (from..to).map { it.toString() to it.toString() },
						selected = raw.takeIf { it.isNotBlank() },
						onSelect = { onChange(values + (field.key to it)) },
					)
					if (message != null) Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
				}
			}
		}
	}
}

/** Начальные значения: при правке — сохранённые, у логических полей по умолчанию «нет». */
internal fun initialValues(type: RecordType, existing: RecordEntry?): Map<String, String> {
	if (existing != null && existing.typeId == type.id) return existing.values
	return type.fields.filter { it.kind == FieldKind.BOOLEAN }.associate { it.key to "false" }
}

/** Значения в том виде, в каком их примет проверка и сохранит запись: без пустых, числа с точкой и без лишних нулей. */
internal fun canonicalValues(type: RecordType, values: Map<String, String>): Map<String, String> {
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
