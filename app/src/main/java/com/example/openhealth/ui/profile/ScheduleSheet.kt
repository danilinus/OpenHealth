@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.profile

import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.animation.Crossfade
import androidx.compose.material3.HorizontalDivider
import com.example.openhealth.ui.common.FormError
import com.example.openhealth.ui.theme.Motion
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import com.example.openhealth.ui.common.MedicationIcon
import com.example.openhealth.ui.common.rememberHaptics
import java.math.BigDecimal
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
import com.example.openhealth.domain.DoseUnitOptions
import com.example.openhealth.domain.Medication
import com.example.openhealth.domain.PeriodType
import com.example.openhealth.domain.Schedule
import com.example.openhealth.domain.TimingNote
import com.example.openhealth.ui.common.ActionIcons
import com.example.openhealth.ui.common.DateField
import com.example.openhealth.ui.common.LazyFormScreen
import com.example.openhealth.ui.common.FormEdge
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
 * Форма графика приёма на одном экране: препарат с дозой, как часто, время, срок и напоминания.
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
	// Единица дозы по умолчанию — от препарата (табл., капс., кап.…); у большинства форм её можно сменить на «применение»
	val medication = medications.firstOrNull { it.id == medicationId }
	var chosenUnit by remember { mutableStateOf(existing?.dosageUnit) }
	val unitOptions = medication?.let { DoseUnitOptions.options(it.form, it.unit) }.orEmpty()
	val dosageUnit = chosenUnit?.takeIf { it in unitOptions } ?: medication?.unit ?: existing?.dosageUnit ?: DoseUnit.TABLET
	var pickingUnit by remember { mutableStateOf(false) }
	// «Когда принимать» и заметку форма пока не показывает: у существующего графика они сохраняются как были
	val timing = existing?.timingNote ?: TimingNote.BY_TIME
	val note = existing?.note.orEmpty()
	var pickingMedication by remember { mutableStateOf(false) }
	val pattern = rememberPatternState(existing)
	var attempted by remember { mutableStateOf(false) }
	val haptics = rememberHaptics()

	val dose = parseAmount(dosage)?.takeIf { it.signum() > 0 }
	val valid = medicationId != null && dose != null && pattern.valid

	fun build(): Schedule = Schedule(
		id = id,
		medicationId = medicationId!!,
		dosage = dose!!,
		dosageUnit = dosageUnit,
		times = pattern.effectiveTimes(),
		rotation = pattern.rotationOrEmpty(),
		periodType = pattern.periodType,
		periodN = pattern.everyOrNull(),
		weekdayMask = pattern.weekdaysOrNull(),
		// Курс по количеству: число дней — оценка по плану (сколько дней уйдёт, если принимать по графику)
		takeDays = pattern.amountOrNull()?.let { amount ->
			val perDay = dose!!.multiply(java.math.BigDecimal(pattern.effectiveTimes().size.coerceAtLeast(1)))
			amount.divide(perDay, 0, java.math.RoundingMode.CEILING).toInt().coerceAtLeast(1)
		} ?: pattern.takeOrNull(),
		pauseDays = pattern.pauseOrNull(),
		takeAmount = pattern.amountOrNull(),
		startDate = pattern.startDate,
		endDate = pattern.end,
		remindersEnabled = pattern.reminders,
		timingNote = timing,
		note = note.trim(),
		// Скрытые поля существующего графика форма не показывает, но сохранять должна
		startFrom = existing?.startFrom,
		pauses = existing?.pauses.orEmpty(),
		createdAt = existing?.createdAt ?: 0,
	)

	val list = rememberLazyListState()
	val editing = rememberPatternEditing(pattern, list)
	val drag = rememberRotationDrag(pattern, editing, list)
	val scope = rememberCoroutineScope()
	LazyFormScreen(
		title = stringResource(if (existing == null) R.string.schedule_new else R.string.schedule_edit),
		onDismiss = onDismiss,
		list = list,
		onSave = {
			if (valid) {
				onSave(build())
			} else {
				attempted = true
				// Поле с ошибкой может быть за краем экрана; перед разделами графика — карточка препарата с дозой
				scope.launch { list.animateScrollToItem(if (medicationId == null || dose == null) 0 else 1 + (pattern.errorItem() ?: 0)) }
			}
		},
		dirty = rememberDirty(medicationId, dosage, dosageUnit, *pattern.dirtyValues()),
	) {
		item(key = "medication") {
			Column(Modifier.padding(horizontal = FormEdge)) {
				// Выбранный препарат: иконка или картинка и название; при нескольких препаратах касание открывает список
				if (medications.isEmpty()) {
					Text(stringResource(R.string.error_no_medications), color = MaterialTheme.colorScheme.error)
				}
				// Что и сколько — на одной карточке: сверху препарат, под ним доза на один приём (счётчик «−/+», касание значения — ввод с клавиатуры)
				Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
					Column {
						medication?.let { selected ->
							Box {
								Row(
									Modifier.fillMaxWidth().clickable(enabled = medications.size > 1) { pickingMedication = true }.padding(16.dp),
									verticalAlignment = Alignment.CenterVertically,
									horizontalArrangement = Arrangement.spacedBy(16.dp),
								) {
									Crossfade(selected, animationSpec = Motion.effects(), label = "medication", modifier = Modifier.weight(1f)) { shown ->
										Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
											MedicationIcon(shown, size = 48.dp)
											Text(shown.name, style = MaterialTheme.typography.titleLargeEmphasized, modifier = Modifier.weight(1f), maxLines = 2)
										}
									}
									if (medications.size > 1) Icon(Icons.Default.ExpandMore, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
								}
								DropdownMenu(expanded = pickingMedication, onDismissRequest = { pickingMedication = false }) {
									medications.forEach { option ->
										DropdownMenuItem(
											text = { Text(option.name) },
											leadingIcon = { MedicationIcon(option, size = 32.dp) },
											onClick = { medicationId = option.id; pickingMedication = false },
										)
									}
								}
							}
							HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
						}
						Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
							Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
								Text(
									stringResource(R.string.schedule_dosage_one),
									style = MaterialTheme.typography.labelLarge,
									color = MaterialTheme.colorScheme.onSurfaceVariant,
									modifier = Modifier.weight(1f),
								)
								// Выбор единицы: только если у формы препарата есть другой вариант
								if (unitOptions.size > 1) {
									Box {
										Row(
											Modifier.clip(MaterialTheme.shapes.small).clickable { haptics.tick(); pickingUnit = true },
											verticalAlignment = Alignment.CenterVertically,
										) {
											Text(stringResource(doseUnitRes(dosageUnit)), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
											Icon(Icons.Default.ExpandMore, contentDescription = stringResource(R.string.schedule_unit_choose), tint = MaterialTheme.colorScheme.primary)
										}
										DropdownMenu(expanded = pickingUnit, onDismissRequest = { pickingUnit = false }) {
											unitOptions.forEach { option ->
												DropdownMenuItem(
													text = { Text(stringResource(doseUnitRes(option))) },
													onClick = { chosenUnit = option; pickingUnit = false },
												)
											}
										}
									}
								}
							}
							val step = if (dosageUnit in FractionalUnits) BigDecimal("0.5") else BigDecimal.ONE
							AmountStepper(
								text = dosage,
								unit = stringResource(doseUnitRes(dosageUnit)),
								onText = { dosage = it },
								onLess = { haptics.tick(); dosage = formatAmount(((dose ?: BigDecimal.ZERO) - step).max(BigDecimal.ZERO)) },
								onMore = { haptics.tick(); dosage = formatAmount((dose ?: BigDecimal.ZERO) + step) },
							)
							FormError(if (attempted && dose == null) stringResource(R.string.error_dosage) else null, top = 0.dp)
						}
					}
				}
			}
		}
		schedulePatternItems(pattern, editing, drag, attempted, allowRotation = true, amountCourse = true)
	}
	SchedulePatternDialogs(pattern, editing)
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
