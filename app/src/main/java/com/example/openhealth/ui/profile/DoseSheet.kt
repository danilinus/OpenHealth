@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.profile

import com.example.openhealth.ui.common.ReleaseFocusOnScroll
import com.example.openhealth.ui.common.AppTextField
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.domain.DoseEvent
import com.example.openhealth.domain.DoseUnit
import com.example.openhealth.domain.DoseStatus
import com.example.openhealth.domain.Medication
import com.example.openhealth.ui.common.DayDialog
import com.example.openhealth.ui.common.DiscardGuardSheet
import com.example.openhealth.ui.common.LocalSheetClose
import com.example.openhealth.ui.common.MedicationIcon
import com.example.openhealth.ui.common.TimeDialog
import com.example.openhealth.ui.common.formatAmount
import com.example.openhealth.ui.common.formatDate
import com.example.openhealth.ui.common.formatTime
import com.example.openhealth.ui.common.parseAmount
import com.example.openhealth.ui.common.rememberHaptics
import com.example.openhealth.ui.common.toEpochMillis
import com.example.openhealth.ui.common.toLocalDateTime
import java.math.BigDecimal
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.UUID

/**
 * Ручная отметка «выпил» — приём вне графика, в том же виде, что окно отметки приёма и измерения ([IntakeSheet]): шапка с
 * препаратом (у новой отметки по касанию его можно заменить), плитки времени и даты, доза со счётчиком, заметка и крупное
 * «Сохранить». Доза обязательна и больше нуля: пока её нет, «Сохранить» неактивна; у новой отметки она по умолчанию дозировка графика или 1. [existing] — правка такой же отметки: препарат тогда не меняется, иначе остаток списался бы с другого
 * препарата. [dosageHints] — дозировка графика, подставляется для новой отметки.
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
	/** Единица дозы графика, если правится приём по графику; `null` — единица препарата. */
	doseUnit: DoseUnit? = null,
	onDismiss: () -> Unit,
	onSave: (DoseEvent) -> Unit,
) {
	val haptics = rememberHaptics()
	val id = remember { existing?.id ?: UUID.randomUUID().toString() }
	var medicationId by remember { mutableStateOf(existing?.medicationId ?: initialMedicationId ?: medications.firstOrNull()?.id) }
	val start = existing?.takenAt?.toLocalDateTime() ?: initialAt ?: LocalDateTime.now()
	var date by remember { mutableStateOf(start.toLocalDate()) }
	var time by remember { mutableStateOf<LocalTime>(start.toLocalTime().withSecond(0).withNano(0)) }
	var dosage by remember { mutableStateOf(formatAmount(existing?.dosage ?: medicationId?.let { dosageHints[it] ?: BigDecimal.ONE })) }
	var note by remember { mutableStateOf(existing?.note.orEmpty()) }
	var attempted by remember { mutableStateOf(false) }
	var pickingMedication by remember { mutableStateOf(false) }
	var editingTime by remember { mutableStateOf(false) }
	var editingDay by remember { mutableStateOf(false) }
	val medication = medications.firstOrNull { it.id == medicationId }
	val initial = remember { listOf(medicationId, date, time, dosage, note) }
	val future = LocalDateTime.of(date, time).isAfter(LocalDateTime.now())
	val amount = parseAmount(dosage) ?: BigDecimal.ZERO
	val doseValid = amount.signum() > 0
	val step = if (medication != null && (doseUnit ?: medication.unit) in FractionalUnits) BigDecimal("0.5") else BigDecimal.ONE

	fun save(close: (then: () -> Unit) -> Unit) {
		val chosen = medicationId
		if (chosen == null || !doseValid || future) {
			attempted = true
			return
		}
		haptics.confirm()
		val event =
			DoseEvent(
				id = id,
				medicationId = chosen,
				scheduleId = existing?.scheduleId,
				plannedAt = existing?.plannedAt,
				takenAt = LocalDateTime.of(date, time).toEpochMillis(),
				status = DoseStatus.TAKEN,
				dosage = amount,
				note = note.trim(),
				createdAt = existing?.createdAt ?: 0,
			)
		close { onSave(event) }
	}

	DiscardGuardSheet(dirty = listOf(medicationId, date, time, dosage, note) != initial, onDismiss = onDismiss) {
		Column(Modifier.navigationBarsPadding().padding(horizontal = 24.dp).padding(top = 4.dp, bottom = 16.dp)) {
			val scroll = rememberScrollState()
			ReleaseFocusOnScroll(scroll.interactionSource)
			Column(Modifier.weight(1f, fill = false).verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(20.dp)) {
				if (medication == null) {
					Text(stringResource(R.string.error_no_medications), color = MaterialTheme.colorScheme.error)
				} else {
					// Выбранный препарат — шапкой, как вид у новой записи измерения; у новой отметки по касанию его можно заменить
					val changeable = existing == null && medications.size > 1
					Row(
						Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).then(if (changeable) Modifier.clickable { pickingMedication = true } else Modifier),
						verticalAlignment = Alignment.CenterVertically,
						horizontalArrangement = Arrangement.spacedBy(16.dp),
					) {
						MedicationIcon(medication, size = 64.dp)
						Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
							Text(medication.name, style = MaterialTheme.typography.headlineSmallEmphasized, maxLines = 2, overflow = TextOverflow.Ellipsis)
							Text(
								stringResource(if (changeable) R.string.dose_medication_change else formLabel(medication.form)),
								style = MaterialTheme.typography.bodyMedium,
								color = MaterialTheme.colorScheme.onSurfaceVariant,
							)
						}
						if (changeable) Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(32.dp))
					}
				}
				Row(Modifier.fillMaxWidth().height(96.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
					Tile(label = stringResource(R.string.record_time), modifier = Modifier.weight(1f), onClick = { editingTime = true }) {
						TimeText(formatTime(time), future)
					}
					Tile(label = stringResource(R.string.record_date), modifier = Modifier.weight(1f), onClick = { editingDay = true }) {
						// Дата видна целиком: на узкой плитке и с крупным шрифтом — мельче, а не обрезана
						Text(formatDate(date), style = MaterialTheme.typography.titleLarge, maxLines = 1, softWrap = false, autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 22.sp))
					}
				}
				Tile(label = stringResource(R.string.dose_amount), modifier = Modifier.fillMaxWidth().height(96.dp)) {
					AmountStepper(
						text = dosage,
						unit = medication?.let { stringResource(doseUnitRes(doseUnit ?: it.unit)) }.orEmpty(),
						onText = { dosage = it },
						onLess = { haptics.tick(); dosage = formatAmount((amount - step).max(BigDecimal.ZERO)) },
						onMore = { haptics.tick(); dosage = formatAmount(amount + step) },
					)
				}
				if (!doseValid) {
					Text(stringResource(R.string.dose_amount_positive), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
				} else if (attempted && future) {
					Text(stringResource(R.string.dose_intake_future), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
				}
				AppTextField(
					value = note,
					onValueChange = { note = it },
					label = { Text(stringResource(R.string.note)) },
					placeholder = { Text(stringResource(R.string.dose_note_hint)) },
					leadingIcon = { Icon(Icons.Rounded.EditNote, contentDescription = null) },
					maxLines = 3,
					keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
					shape = MaterialTheme.shapes.large,
					modifier = Modifier.fillMaxWidth(),
				)
			}
			val close = LocalSheetClose.current
			Button(
				contentPadding = PaddingValues(horizontal = 24.dp, vertical = 0.dp),
				onClick = { save(close) },
				enabled = medication != null && doseValid,
				shapes = ButtonDefaults.shapes(),
				modifier = Modifier.padding(top = 20.dp).fillMaxWidth().height(TakeHeight),
			) {
				Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(28.dp))
				Spacer(Modifier.width(10.dp))
				Text(stringResource(R.string.save), style = MaterialTheme.typography.titleLargeEmphasized, maxLines = 1)
			}
		}
	}

	if (editingTime) {
		TimeDialog(initial = time, onConfirm = { time = it; editingTime = false }, onDismiss = { editingTime = false })
	}
	if (editingDay) {
		DayDialog(initial = date, onConfirm = { date = it; editingDay = false }, onDismiss = { editingDay = false })
	}
	if (pickingMedication) {
		MedicationPickerDialog(
			medications = medications,
			onPick = { picked ->
				pickingMedication = false
				medicationId = picked
				dosage = formatAmount(dosageHints[picked] ?: BigDecimal.ONE)
			},
			onDismiss = { pickingMedication = false },
		)
	}
}
