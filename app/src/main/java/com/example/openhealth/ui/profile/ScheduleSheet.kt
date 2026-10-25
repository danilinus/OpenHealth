@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import com.example.openhealth.ui.common.ConnectedChoice
import com.example.openhealth.ui.common.DateField
import com.example.openhealth.ui.common.WizardDialog
import com.example.openhealth.ui.common.wizardSlide
import androidx.compose.animation.AnimatedContent
import com.example.openhealth.ui.common.HapticSwitch
import com.example.openhealth.ui.common.TimeDialog
import com.example.openhealth.ui.common.formatAmount
import com.example.openhealth.ui.common.formatTime
import com.example.openhealth.ui.common.parseAmount
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

private const val PAGES = 4

/**
 * Мастер графика приёма в четыре шага: препарат и доза → время и заметка-шаблон → период → даты и напоминания.
 * Шаги проверяются по порядку; ошибка показывается на том шаге, где она.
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
	var page by rememberSaveable { mutableIntStateOf(0) }
	var medicationId by remember { mutableStateOf(existing?.medicationId ?: presetMedicationId ?: medications.firstOrNull()?.id) }
	var dosage by remember { mutableStateOf(formatAmount(existing?.dosage)) }
	var dosageUnit by remember {
		mutableStateOf(existing?.dosageUnit ?: medications.firstOrNull { it.id == medicationId }?.unit ?: DoseUnit.TABLET)
	}
	var times by remember { mutableStateOf(existing?.times?.sorted() ?: listOf(LocalTime.of(8, 0))) }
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
	var endDate by remember { mutableStateOf(existing?.endDate ?: startDate.plusMonths(1)) }
	var reminders by remember { mutableStateOf(existing?.remindersEnabled ?: true) }
	var attempted by remember { mutableStateOf(false) }

	val dose = parseAmount(dosage)?.takeIf { it.signum() > 0 }
	val every = everyN.toIntOrNull()?.takeIf { it >= 1 }
	val take = takeDays.toIntOrNull()?.takeIf { it >= 1 }
	val pause = pauseDays.toIntOrNull()?.takeIf { it >= 0 }
	val end = endDate.takeIf { hasEnd }

	/** Ошибка на шаге [step], или `null`, если шаг заполнен верно. */
	fun errorOf(step: Int): Int? = when (step) {
		0 -> when {
			medicationId == null -> R.string.error_no_medications
			dose == null -> R.string.error_dosage
			else -> null
		}
		1 -> when {
			times.isEmpty() -> R.string.error_times
			timing == TimingNote.OTHER && note.isBlank() -> R.string.error_timing_other
			else -> null
		}
		2 -> when {
			periodType == PeriodType.EVERY_N_DAYS && every == null -> R.string.error_period_n
			periodType == PeriodType.WEEKDAYS && weekdays == 0 -> R.string.error_weekdays
			periodType == PeriodType.CYCLE && (take == null || pause == null) -> R.string.error_cycle
			else -> null
		}
		else -> if (end != null && end.isBefore(startDate)) R.string.error_end_before_start else null
	}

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

	/** Сохранение: если какой-то шаг не заполнен, переходит на первый такой. */
	fun trySave() {
		val firstBad = (0 until PAGES).firstOrNull { errorOf(it) != null }
		if (firstBad != null) {
			attempted = true
			page = firstBad
		} else {
			onSave(build())
		}
	}

	WizardDialog(onDismiss) {
		Column(
			Modifier
				.navigationBarsPadding()
				.padding(horizontal = 24.dp)
				.padding(bottom = 16.dp)
				.verticalScroll(rememberScrollState()),
			verticalArrangement = Arrangement.spacedBy(16.dp),
		) {
			Text(stringResource(if (existing == null) R.string.schedule_new else R.string.schedule_edit), style = MaterialTheme.typography.headlineSmall)
			Text(
				stringResource(R.string.wizard_step, page + 1, PAGES) + " · " + stringResource(stepTitle(page)),
				style = MaterialTheme.typography.labelLarge,
				color = MaterialTheme.colorScheme.onSurfaceVariant,
			)

			AnimatedContent(targetState = page, transitionSpec = wizardSlide(), label = "wizard page") { shownPage ->
				Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
			when (shownPage) {
				0 -> {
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
					OutlinedTextField(
						value = dosage,
						onValueChange = { dosage = it },
						singleLine = true,
						label = { Text(stringResource(R.string.schedule_dosage)) },
						keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
						isError = attempted && dose == null,
						modifier = Modifier.fillMaxWidth(),
					)
					Text(stringResource(R.string.schedule_dosage_unit), style = MaterialTheme.typography.labelLarge)
					DoseUnitChips(selected = dosageUnit, onSelect = { dosageUnit = it })
				}
				1 -> {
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
					OutlinedButton(shapes = ButtonDefaults.shapes(), onClick = { addingTime = true }) {
						Text(stringResource(R.string.schedule_time_add))
					}
					Text(stringResource(R.string.schedule_timing), style = MaterialTheme.typography.labelLarge)
					FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
						TimingNote.entries.forEach { option ->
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
				2 -> {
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
						PeriodType.DAILY -> Text(stringResource(R.string.period_daily_summary), style = MaterialTheme.typography.bodyMedium)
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
				}
				else -> {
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
				}
			}

			}
			}
			val error = errorOf(page)
			if (attempted && error != null) {
				Text(stringResource(error), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
			}

			Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
				if (page > 0) {
					TextButton(shapes = ButtonDefaults.shapes(), onClick = { attempted = false; page-- }) { Text(stringResource(R.string.back)) }
				}
				Spacer(Modifier.weight(1f))
				if (page < PAGES - 1) {
					Button(
						shapes = ButtonDefaults.shapes(),
						onClick = { if (errorOf(page) == null) { attempted = false; page++ } else attempted = true },
					) { Text(stringResource(R.string.next_step)) }
				} else {
					Button(shapes = ButtonDefaults.shapes(), onClick = { trySave() }) { Text(stringResource(R.string.save)) }
				}
			}
		}
	}

	if (addingTime) {
		TimeDialog(
			initial = LocalTime.of(12, 0),
			onConfirm = { time -> times = (times + time).distinct().sorted(); addingTime = false },
			onDismiss = { addingTime = false },
		)
	}
}

private fun stepTitle(step: Int): Int = when (step) {
	0 -> R.string.sched_page_medication
	1 -> R.string.sched_page_times
	2 -> R.string.sched_page_period
	else -> R.string.sched_page_dates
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
