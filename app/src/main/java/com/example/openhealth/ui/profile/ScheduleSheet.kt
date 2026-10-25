@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.domain.Medication
import com.example.openhealth.domain.PeriodType
import com.example.openhealth.domain.Schedule
import com.example.openhealth.ui.common.ConnectedChoice
import com.example.openhealth.ui.common.DateField
import com.example.openhealth.ui.common.EditSheet
import com.example.openhealth.ui.common.HapticSwitch
import com.example.openhealth.ui.common.TimeDialog
import com.example.openhealth.ui.common.formatAmount
import com.example.openhealth.ui.common.formatTime
import com.example.openhealth.ui.common.parseAmount
import com.example.openhealth.ui.common.rememberDirty
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

/** Лист графика приёма: препарат, доза, время, период и даты. Проверка полей — перед сохранением. */
@Composable
fun ScheduleSheet(
	existing: Schedule?,
	medications: List<Medication>,
	onDismiss: () -> Unit,
	onSave: (Schedule) -> Unit,
) {
	val id = remember { existing?.id ?: UUID.randomUUID().toString() }
	var medicationId by remember { mutableStateOf(existing?.medicationId ?: medications.firstOrNull()?.id) }
	var dosage by remember { mutableStateOf(formatAmount(existing?.dosage)) }
	var dosageUnit by remember {
		mutableStateOf(existing?.dosageUnit ?: medications.firstOrNull { it.id == medicationId }?.unit.orEmpty())
	}
	var times by remember { mutableStateOf(existing?.times?.sorted() ?: listOf(LocalTime.of(8, 0))) }
	var addingTime by remember { mutableStateOf(false) }
	var periodType by remember { mutableStateOf(existing?.periodType ?: PeriodType.DAILY) }
	var everyN by remember { mutableStateOf((existing?.periodN ?: 2).toString()) }
	var weekdays by remember { mutableIntStateOf(existing?.weekdayMask ?: 0b0011111) }
	var takeDays by remember { mutableStateOf((existing?.takeDays ?: 21).toString()) }
	var pauseDays by remember { mutableStateOf((existing?.pauseDays ?: 7).toString()) }
	var startDate by remember { mutableStateOf(existing?.startDate ?: LocalDate.now()) }
	var hasEnd by remember { mutableStateOf(existing?.endDate != null) }
	var endDate by remember { mutableStateOf(existing?.endDate ?: startDate.plusMonths(1)) }
	var reminders by remember { mutableStateOf(existing?.remindersEnabled ?: true) }
	var note by remember { mutableStateOf(existing?.note.orEmpty()) }
	var attempted by remember { mutableStateOf(false) }

	val dose = parseAmount(dosage)?.takeIf { it.signum() > 0 }
	val every = everyN.toIntOrNull()?.takeIf { it >= 1 }
	val take = takeDays.toIntOrNull()?.takeIf { it >= 1 }
	val pause = pauseDays.toIntOrNull()?.takeIf { it >= 0 }
	val end = endDate.takeIf { hasEnd }
	val error: Int? = when {
		medicationId == null -> R.string.error_no_medications
		dose == null -> R.string.error_dosage
		times.isEmpty() -> R.string.error_times
		periodType == PeriodType.EVERY_N_DAYS && every == null -> R.string.error_period_n
		periodType == PeriodType.WEEKDAYS && weekdays == 0 -> R.string.error_weekdays
		periodType == PeriodType.CYCLE && (take == null || pause == null) -> R.string.error_cycle
		end != null && end.isBefore(startDate) -> R.string.error_end_before_start
		else -> null
	}

	EditSheet(
		title = stringResource(if (existing == null) R.string.schedule_new else R.string.schedule_edit),
		saveLabel = stringResource(R.string.save),
		saveEnabled = true,
		onDismiss = onDismiss,
		onSave = {
			val medId = medicationId
			if (error != null || medId == null || dose == null) {
				attempted = true
			} else {
				onSave(
					Schedule(
						id = id,
						medicationId = medId,
						dosage = dose,
						dosageUnit = dosageUnit.trim(),
						times = times.distinct().sorted(),
						periodType = periodType,
						periodN = every.takeIf { periodType == PeriodType.EVERY_N_DAYS },
						weekdayMask = weekdays.takeIf { periodType == PeriodType.WEEKDAYS },
						takeDays = take.takeIf { periodType == PeriodType.CYCLE },
						pauseDays = pause.takeIf { periodType == PeriodType.CYCLE },
						startDate = startDate,
						endDate = end,
						remindersEnabled = reminders,
						note = note.trim(),
						createdAt = existing?.createdAt ?: 0,
					),
				)
			}
		},
		dirty = rememberDirty(medicationId, dosage, dosageUnit, times, periodType, everyN, weekdays, takeDays, pauseDays, startDate, hasEnd, endDate, reminders, note),
	) {
		if (medications.isEmpty()) {
			Text(stringResource(R.string.error_no_medications), color = MaterialTheme.colorScheme.error)
		}
		Text(stringResource(R.string.schedule_medication), style = MaterialTheme.typography.labelLarge)
		FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
			medications.forEach { medication ->
				FilterChip(
					selected = medication.id == medicationId,
					onClick = {
						medicationId = medication.id
						if (existing == null) dosageUnit = medication.unit
					},
					label = { Text(medication.name) },
				)
			}
		}
		Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
			OutlinedTextField(
				value = dosage,
				onValueChange = { dosage = it },
				singleLine = true,
				label = { Text(stringResource(R.string.schedule_dosage)) },
				keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
				isError = attempted && dose == null,
				modifier = Modifier.weight(1f),
			)
			OutlinedTextField(
				value = dosageUnit,
				onValueChange = { dosageUnit = it },
				singleLine = true,
				label = { Text(stringResource(R.string.schedule_dosage_unit)) },
				modifier = Modifier.weight(1f),
			)
		}
		if (attempted && error != null) {
			Text(stringResource(error), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
		}

		Text(stringResource(R.string.schedule_times), style = MaterialTheme.typography.labelLarge)
		FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
			times.forEach { time ->
				InputChip(
					selected = false,
					onClick = { times = times - time },
					label = { Text(formatTime(time)) },
					trailingIcon = { Icon(Icons.Default.Close, contentDescription = null) },
				)
			}
		}
		OutlinedButton(shapes = ButtonDefaults.shapes(), onClick = { addingTime = true }) { Text(stringResource(R.string.schedule_time_add)) }

		Text(stringResource(R.string.schedule_period), style = MaterialTheme.typography.labelLarge)
		ConnectedChoice(
			options = listOf(
				PeriodType.DAILY to stringResource(R.string.period_daily),
				PeriodType.EVERY_N_DAYS to stringResource(R.string.period_every_n),
				PeriodType.WEEKDAYS to stringResource(R.string.period_weekdays),
				PeriodType.CYCLE to stringResource(R.string.period_cycle),
			),
			selected = periodType,
			onSelect = { periodType = it },
		)
		when (periodType) {
			PeriodType.DAILY -> Unit
			PeriodType.EVERY_N_DAYS -> OutlinedTextField(
				value = everyN,
				onValueChange = { everyN = it.filter(Char::isDigit) },
				singleLine = true,
				label = { Text(stringResource(R.string.schedule_every_n)) },
				keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
				modifier = Modifier.fillMaxWidth(),
			)
			PeriodType.WEEKDAYS -> {
				val names = stringArrayResource(R.array.weekdays_short)
				FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
					names.forEachIndexed { i, name ->
						val bit = 1 shl i
						FilterChip(
							selected = (weekdays and bit) != 0,
							onClick = { weekdays = weekdays xor bit },
							label = { Text(name) },
						)
					}
				}
			}
			PeriodType.CYCLE -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				OutlinedTextField(
					value = takeDays,
					onValueChange = { takeDays = it.filter(Char::isDigit) },
					singleLine = true,
					label = { Text(stringResource(R.string.schedule_take_days)) },
					keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
					modifier = Modifier.weight(1f),
				)
				OutlinedTextField(
					value = pauseDays,
					onValueChange = { pauseDays = it.filter(Char::isDigit) },
					singleLine = true,
					label = { Text(stringResource(R.string.schedule_pause_days)) },
					keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
					modifier = Modifier.weight(1f),
				)
			}
		}

		DateField(stringResource(R.string.schedule_start), startDate, onChange = { startDate = it }, modifier = Modifier.fillMaxWidth())
		Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
			Text(stringResource(R.string.schedule_end_enabled), modifier = Modifier.weight(1f))
			HapticSwitch(checked = hasEnd, onCheckedChange = { hasEnd = it })
		}
		if (hasEnd) {
			DateField(stringResource(R.string.schedule_end), endDate, onChange = { endDate = it }, modifier = Modifier.fillMaxWidth())
		}
		Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
			Text(stringResource(R.string.schedule_reminders), modifier = Modifier.weight(1f))
			HapticSwitch(checked = reminders, onCheckedChange = { reminders = it })
		}
		OutlinedTextField(
			value = note,
			onValueChange = { note = it },
			label = { Text(stringResource(R.string.note)) },
			modifier = Modifier.fillMaxWidth(),
		)
	}

	if (addingTime) {
		TimeDialog(
			initial = LocalTime.of(12, 0),
			onConfirm = { time -> times = (times + time).distinct().sorted(); addingTime = false },
			onDismiss = { addingTime = false },
		)
	}
}
