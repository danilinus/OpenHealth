@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.profile

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.domain.DoseEvent
import com.example.openhealth.domain.DoseStatus
import com.example.openhealth.domain.Medication
import com.example.openhealth.ui.common.DateField
import com.example.openhealth.ui.common.EditSheet
import com.example.openhealth.ui.common.TimeField
import com.example.openhealth.ui.common.formatAmount
import com.example.openhealth.ui.common.isOptionalAmount
import com.example.openhealth.ui.common.parseAmount
import com.example.openhealth.ui.common.rememberDirty
import com.example.openhealth.ui.common.toEpochMillis
import com.example.openhealth.ui.common.toLocalDateTime
import java.math.BigDecimal
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.UUID

/**
 * Ручная отметка «выпил» — приём вне графика. [existing] — правка такой же отметки: препарат тогда не меняется,
 * иначе остаток списался бы с другого препарата. [dosageHints] — дозировка графика, подставляется для новой отметки.
 */
@Composable
fun DoseSheet(
	existing: DoseEvent?,
	/** Момент новой отметки (день, выбранный в Дневнике); `null` — сейчас. */
	initialAt: LocalDateTime? = null,
	/** Препарат, выбранный в окне перед вводом. */
	initialMedicationId: String? = null,
	medications: List<Medication>,
	dosageHints: Map<String, BigDecimal>,
	onDismiss: () -> Unit,
	onSave: (DoseEvent) -> Unit,
) {
	val id = remember { existing?.id ?: UUID.randomUUID().toString() }
	var medicationId by remember { mutableStateOf(existing?.medicationId ?: initialMedicationId ?: medications.firstOrNull()?.id) }
	val start = existing?.takenAt?.toLocalDateTime() ?: initialAt ?: LocalDateTime.now()
	var date by remember { mutableStateOf(start.toLocalDate()) }
	var time by remember { mutableStateOf<LocalTime>(start.toLocalTime()) }
	var dosage by remember { mutableStateOf(formatAmount(existing?.dosage ?: medicationId?.let { dosageHints[it] })) }
	var note by remember { mutableStateOf(existing?.note.orEmpty()) }
	var attempted by remember { mutableStateOf(false) }
	val medication = medications.firstOrNull { it.id == medicationId }

	EditSheet(
		title = stringResource(if (existing == null) R.string.dose_new else R.string.dose_edit),
		saveLabel = stringResource(R.string.save),
		saveEnabled = true,
		onDismiss = onDismiss,
		onSave = {
			val chosen = medicationId
			if (chosen == null || !isOptionalAmount(dosage)) {
				attempted = true
			} else {
				onSave(
					DoseEvent(
						id = id,
						medicationId = chosen,
						scheduleId = existing?.scheduleId,
						plannedAt = existing?.plannedAt,
						takenAt = LocalDateTime.of(date, time).toEpochMillis(),
						status = DoseStatus.TAKEN,
						dosage = parseAmount(dosage),
						note = note.trim(),
						createdAt = existing?.createdAt ?: 0,
					),
				)
			}
		},
		dirty = rememberDirty(medicationId, date, time, dosage, note),
	) {
		if (medications.isEmpty()) {
			Text(stringResource(R.string.error_no_medications), color = MaterialTheme.colorScheme.error)
		} else {
			Text(stringResource(R.string.dose_medication), style = MaterialTheme.typography.labelLarge)
			FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
				medications.forEach { option ->
					FilterChip(
						selected = option.id == medicationId,
						onClick = {
							medicationId = option.id
							if (existing == null) dosage = formatAmount(dosageHints[option.id])
						},
						label = { Text(option.name) },
						// У уже сохранённой отметки препарат не меняем: остаток списан с конкретного препарата
						enabled = existing == null,
					)
				}
			}
		}
		Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
			DateField(stringResource(R.string.record_date), date, onChange = { date = it }, modifier = Modifier.weight(1f))
			TimeField(stringResource(R.string.record_time), time, onChange = { time = it }, modifier = Modifier.weight(1f))
		}
		val unit = medication?.let { stringResource(doseUnitRes(it.unit)) }
		val invalid = attempted && !isOptionalAmount(dosage)
		OutlinedTextField(
			value = dosage,
			onValueChange = { dosage = it },
			singleLine = true,
			label = { Text(stringResource(R.string.dose_amount)) },
			suffix = if (unit == null) null else ({ Text(unit) }),
			keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
			isError = invalid,
			supportingText = if (invalid) ({ Text(stringResource(R.string.error_amount)) }) else null,
			modifier = Modifier.fillMaxWidth(),
		)
		OutlinedTextField(
			value = note,
			onValueChange = { note = it },
			label = { Text(stringResource(R.string.note)) },
			modifier = Modifier.fillMaxWidth(),
		)
	}
}
