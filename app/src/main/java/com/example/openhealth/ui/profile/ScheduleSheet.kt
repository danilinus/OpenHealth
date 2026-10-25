@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.domain.DoseUnit
import com.example.openhealth.domain.Medication
import com.example.openhealth.domain.PeriodType
import com.example.openhealth.domain.Schedule
import com.example.openhealth.domain.TimingNote
import com.example.openhealth.ui.common.ActionIcons
import com.example.openhealth.ui.common.DateField
import com.example.openhealth.ui.common.FormScreen
import com.example.openhealth.ui.common.FormSection
import com.example.openhealth.ui.common.SwitchLine
import com.example.openhealth.ui.common.TimeDialog
import com.example.openhealth.ui.common.formatAmount
import com.example.openhealth.ui.common.formatTime
import com.example.openhealth.ui.common.parseAmount
import com.example.openhealth.ui.common.rememberDirty
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

/**
 * Форма графика приёма на одном экране: препарат, доза, время, когда принимать, период, даты и напоминания.
 * Ошибки показываются под своим полем после первой попытки сохранить.
 */
@Composable
fun ScheduleSheet(
	existing: Schedule?,
	medications: List<Medication>,
	onDismiss: () -> Unit,
	onSave: (Schedule) -> Unit,
	presetMedicationId: String? = null,
) {
	val id = remember { existing?.id ?: UUID.randomUUID().toString() }
	var medicationId by remember { mutableStateOf(existing?.medicationId ?: presetMedicationId ?: medications.firstOrNull()?.id) }
	var dosage by remember { mutableStateOf(formatAmount(existing?.dosage).ifEmpty { "1" }) }
	var dosageUnit by remember {
		mutableStateOf(existing?.dosageUnit ?: medications.firstOrNull { it.id == medicationId }?.unit ?: DoseUnit.TABLET)
	}
	// Единица дозы следует за единицей препарата, пока её не выбрали руками. Препарат, сохранённый только что,
	// появляется в списке чуть позже открытия формы — поэтому подхватываем его и после
	var unitChosen by remember { mutableStateOf(existing != null) }
	val medicationUnit = medications.firstOrNull { it.id == medicationId }?.unit
	LaunchedEffect(medicationUnit) {
		if (!unitChosen && medicationUnit != null) dosageUnit = medicationUnit
	}
	var times by remember { mutableStateOf(existing?.times?.sorted() ?: listOf(LocalTime.of(9, 0))) }
	var editingTime by remember { mutableStateOf<LocalTime?>(null) }
	var addingTime by remember { mutableStateOf(false) }
	var timing by remember { mutableStateOf(existing?.timingNote ?: TimingNote.BY_TIME) }
	var note by remember { mutableStateOf(existing?.note.orEmpty()) }
	var periodType by remember { mutableStateOf(existing?.periodType ?: PeriodType.DAILY) }
	var everyN by remember { mutableStateOf((existing?.periodN ?: 2).toString()) }
	var weekdays by remember { mutableIntStateOf(existing?.weekdayMask ?: 0b0011111) }
	var takeDays by remember { mutableStateOf((existing?.takeDays ?: 21).toString()) }
	var pauseDays by remember { mutableStateOf((existing?.pauseDays ?: 7).toString()) }
	var startDate by remember { mutableStateOf(existing?.startDate ?: LocalDate.now()) }
	var hasEnd by remember { mutableStateOf(existing?.endDate != null) }
	var endDate by remember { mutableStateOf(existing?.endDate ?: startDate.plusDays(13)) }
	var reminders by remember { mutableStateOf(existing?.remindersEnabled ?: true) }
	var attempted by remember { mutableStateOf(false) }

	val dose = parseAmount(dosage)?.takeIf { it.signum() > 0 }
	val every = everyN.toIntOrNull()?.takeIf { it >= 1 }
	val take = takeDays.toIntOrNull()?.takeIf { it >= 1 }
	val pause = pauseDays.toIntOrNull()?.takeIf { it >= 0 }
	val end = endDate.takeIf { hasEnd }
	val periodError = when {
		periodType == PeriodType.EVERY_N_DAYS && every == null -> R.string.error_period_n
		periodType == PeriodType.WEEKDAYS && weekdays == 0 -> R.string.error_weekdays
		periodType == PeriodType.CYCLE && (take == null || pause == null) -> R.string.error_cycle
		else -> null
	}
	val endError = end != null && end.isBefore(startDate)
	val valid = medicationId != null && dose != null && times.isNotEmpty() && periodError == null && !endError &&
		!(timing == TimingNote.OTHER && note.isBlank())

	fun build(): Schedule = Schedule(
		id = id,
		medicationId = medicationId!!,
		dosage = dose!!,
		dosageUnit = dosageUnit,
		times = times.distinct().sorted(),
		periodType = periodType,
		periodN = every.takeIf { periodType == PeriodType.EVERY_N_DAYS },
		weekdayMask = weekdays.takeIf { periodType == PeriodType.WEEKDAYS },
		takeDays = take.takeIf { periodType == PeriodType.CYCLE },
		pauseDays = pause.takeIf { periodType == PeriodType.CYCLE },
		startDate = startDate,
		endDate = end,
		remindersEnabled = reminders,
		timingNote = timing,
		note = note.trim(),
		createdAt = existing?.createdAt ?: 0,
	)

	FormScreen(
		title = stringResource(if (existing == null) R.string.schedule_new else R.string.schedule_edit),
		onDismiss = onDismiss,
		onSave = { if (valid) onSave(build()) else attempted = true },
		dirty = rememberDirty(medicationId, dosage, dosageUnit, times, timing, note, periodType, everyN, weekdays, takeDays, pauseDays, startDate, hasEnd, endDate, reminders),
	) {
		FormSection(stringResource(R.string.schedule_medication)) {
			if (medications.isEmpty()) {
				Text(stringResource(R.string.error_no_medications), color = MaterialTheme.colorScheme.error)
			}
			ChipRow {
				medications.forEach { medication ->
					FilterChip(
						selected = medication.id == medicationId,
						onClick = { medicationId = medication.id },
						label = { Text(medication.name) },
					)
				}
			}
		}
		FormSection(stringResource(R.string.schedule_dosage)) {
			OutlinedTextField(
				value = dosage,
				onValueChange = { dosage = it },
				singleLine = true,
				label = { Text(stringResource(R.string.schedule_dosage_one)) },
				suffix = { Text(stringResource(doseUnitRes(dosageUnit))) },
				keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
				isError = attempted && dose == null,
				supportingText = if (attempted && dose == null) ({ Text(stringResource(R.string.error_dosage)) }) else null,
				modifier = Modifier.fillMaxWidth(),
			)
			ChipRow {
				DoseUnit.entries.forEach { unit ->
					FilterChip(selected = unit == dosageUnit, onClick = { dosageUnit = unit; unitChosen = true }, label = { Text(stringResource(doseUnitRes(unit))) })
				}
			}
		}
		FormSection(stringResource(R.string.schedule_times)) {
			FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
				times.forEach { time ->
					InputChip(
						selected = true,
						onClick = { editingTime = time },
						label = { Text(formatTime(time), style = MaterialTheme.typography.titleMedium) },
						trailingIcon = {
							Icon(Icons.Default.Close, contentDescription = null)
						},
					)
				}
				AssistChip(
					onClick = { addingTime = true },
					label = { Text(stringResource(R.string.schedule_time_add)) },
					leadingIcon = { Icon(ActionIcons.add, contentDescription = null) },
				)
			}
			if (attempted && times.isEmpty()) {
				Text(stringResource(R.string.error_times), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
			}
		}
		FormSection(stringResource(R.string.schedule_timing)) {
			ChipRow {
				// «По времени» — первым: это выбор по умолчанию
				(listOf(TimingNote.BY_TIME) + TimingNote.entries.filter { it != TimingNote.BY_TIME }).forEach { option ->
					FilterChip(selected = option == timing, onClick = { timing = option }, label = { Text(stringResource(timingLabel(option))) })
				}
			}
			OutlinedTextField(
				value = note,
				onValueChange = { note = it },
				label = { Text(stringResource(if (timing == TimingNote.OTHER) R.string.schedule_own_text else R.string.schedule_note_optional)) },
				isError = attempted && timing == TimingNote.OTHER && note.isBlank(),
				modifier = Modifier.fillMaxWidth(),
			)
		}
		FormSection(stringResource(R.string.schedule_period)) {
			ChipRow {
				listOf(
					PeriodType.DAILY to R.string.period_daily,
					PeriodType.EVERY_N_DAYS to R.string.period_every_n,
					PeriodType.WEEKDAYS to R.string.period_weekdays,
					PeriodType.CYCLE to R.string.period_cycle,
				).forEach { (type, label) ->
					FilterChip(selected = periodType == type, onClick = { periodType = type }, label = { Text(stringResource(label)) })
				}
			}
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
					Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
						names.forEachIndexed { i, name ->
							val bit = 1 shl i
							FilterChip(
								selected = (weekdays and bit) != 0,
								onClick = { weekdays = weekdays xor bit },
								label = { Text(name, maxLines = 1, softWrap = false) },
								modifier = Modifier.weight(1f),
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
			if (attempted && periodError != null) {
				Text(stringResource(periodError), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
			}
		}
		FormSection(stringResource(R.string.sched_page_dates)) {
			DateField(stringResource(R.string.schedule_start), startDate, onChange = { startDate = it }, modifier = Modifier.fillMaxWidth())
			SwitchLine(title = stringResource(R.string.schedule_end_enabled), checked = hasEnd, onCheckedChange = { hasEnd = it })
			if (hasEnd) {
				DateField(stringResource(R.string.schedule_end), endDate, onChange = { endDate = it }, modifier = Modifier.fillMaxWidth())
				if (endError) {
					Text(stringResource(R.string.error_end_before_start), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
				}
			}
			SwitchLine(title = stringResource(R.string.schedule_reminders), checked = reminders, onCheckedChange = { reminders = it })
		}
	}

	if (addingTime) {
		val last = times.maxOrNull()
		TimeDialog(
			initial = last?.plusHours(4)?.takeIf { it.isAfter(last) } ?: LocalTime.of(21, 0),
			onConfirm = { time -> times = (times + time).distinct().sorted(); addingTime = false },
			onDismiss = { addingTime = false },
		)
	}
	editingTime?.let { old ->
		// Касание времени — изменить или удалить его
		TimeDialog(
			initial = old,
			onConfirm = { time -> times = (times - old + time).distinct().sorted(); editingTime = null },
			onDismiss = { editingTime = null },
			onDelete = { times = times - old; editingTime = null },
		)
	}
}

/** Название заметки-шаблона о времени приёма. */
internal fun timingLabel(note: TimingNote): Int = when (note) {
	TimingNote.BEFORE_SLEEP -> R.string.timing_before_sleep
	TimingNote.AFTER_MEAL -> R.string.timing_after_meal
	TimingNote.BEFORE_MEAL -> R.string.timing_before_meal
	TimingNote.DURING_MEAL -> R.string.timing_during_meal
	TimingNote.FASTING -> R.string.timing_fasting
	TimingNote.MORNING -> R.string.timing_morning
	TimingNote.EVENING -> R.string.timing_evening
	TimingNote.AS_NEEDED -> R.string.timing_as_needed
	TimingNote.BY_TIME -> R.string.timing_by_time
	TimingNote.OTHER -> R.string.timing_other
}
