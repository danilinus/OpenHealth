@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.ui.common.ActionIcons
import com.example.openhealth.ui.common.ItemIcon
import com.example.openhealth.ui.common.TimeDialog
import com.example.openhealth.ui.common.formatAmount
import com.example.openhealth.ui.common.formatTime
import com.example.openhealth.ui.common.parseAmount
import com.example.openhealth.ui.common.toEpochMillis
import com.example.openhealth.ui.common.toLocalDateTime
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Варианты отложить, в минутах. Своё время — отдельно. */
private val SnoozeChoices = listOf(5, 10, 15, 30, 60)

/**
 * Страница приёма: время, доза и заметка меняются до отметки. Внизу в один ряд — «Пропустить» (крестик),
 * «Отложить» (по умолчанию из настроек, подпись с минутами; остальные варианты — в выборе), «Принять».
 * [onReset] есть, только если приём уже отмечен: тогда отметку можно снять.
 */
@Composable
fun DoseDetailSheet(
	dose: PlannedDose,
	snoozeMinutes: Int,
	onDismiss: () -> Unit,
	onTake: (dosage: BigDecimal, note: String) -> Unit,
	onSkip: (note: String) -> Unit,
	/** Отложить на минуты; `null` — на минуты из настроек. */
	onSnooze: (minutes: Int?) -> Unit,
	/** Отложить до точного времени (epoch millis). */
	onSnoozeAt: (atMillis: Long) -> Unit,
	onReset: (() -> Unit)?,
) {
	var dosage by remember { mutableStateOf(formatAmount(dose.event?.dosage ?: dose.schedule.dosage)) }
	var note by remember { mutableStateOf(dose.event?.note.orEmpty()) }
	var attempted by remember { mutableStateOf(false) }
	var choosing by remember { mutableStateOf(false) }
	var customTime by remember { mutableStateOf(false) }
	val parsed = parseAmount(dosage)?.takeIf { it.signum() > 0 }
	val time = formatTime(dose.plannedAt.toLocalDateTime().toLocalTime())
	val unit = stringResource(doseUnitRes(dose.schedule.dosageUnit))

	ModalBottomSheet(onDismissRequest = onDismiss) {
		Column(
			Modifier.navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 16.dp),
			verticalArrangement = Arrangement.spacedBy(16.dp),
		) {
			Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
				ItemIcon(formIcon(dose.medication.form))
				Column {
					Text(dose.medication.name, style = MaterialTheme.typography.headlineSmall)
					Text(
						stringResource(R.string.dose_at_time, time),
						style = MaterialTheme.typography.bodyMedium,
						color = MaterialTheme.colorScheme.onSurfaceVariant,
					)
				}
			}
			OutlinedTextField(
				value = dosage,
				onValueChange = { dosage = it },
				singleLine = true,
				label = { Text(stringResource(R.string.dose_amount)) },
				suffix = { Text(unit) },
				keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
				isError = attempted && parsed == null,
				supportingText = if (attempted && parsed == null) ({ Text(stringResource(R.string.error_dosage)) }) else null,
				modifier = Modifier.fillMaxWidth(),
			)
			OutlinedTextField(
				value = note,
				onValueChange = { note = it },
				label = { Text(stringResource(R.string.note)) },
				minLines = 2,
				modifier = Modifier.fillMaxWidth(),
			)
			// Три кнопки в один ряд, одинаковой ширины; подписи не переносятся
			Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
				OutlinedButton(
					shapes = ButtonDefaults.shapes(),
					contentPadding = PaddingValues(horizontal = 4.dp),
					onClick = { onSkip(note.trim()) },
					modifier = Modifier.weight(1.25f),
				) {
					Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(14.dp))
					Text(stringResource(R.string.dose_skip), style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
				}
				OutlinedButton(
					shapes = ButtonDefaults.shapes(),
					contentPadding = PaddingValues(horizontal = 4.dp),
					onClick = { choosing = true },
					modifier = Modifier.weight(1.6f),
				) {
					Text(
						stringResource(R.string.dose_snooze_minutes, snoozeMinutes),
						style = MaterialTheme.typography.labelMedium,
						maxLines = 1,
						softWrap = false,
						overflow = TextOverflow.Ellipsis,
						modifier = Modifier.padding(start = 6.dp),
					)
				}
				Button(
					shapes = ButtonDefaults.shapes(),
					contentPadding = PaddingValues(horizontal = 4.dp),
					onClick = { val ok = parsed; if (ok == null) attempted = true else onTake(ok, note.trim()) },
					modifier = Modifier.weight(1.15f),
				) {
					Icon(ActionIcons.take, contentDescription = null, modifier = Modifier.size(16.dp))
					Text(stringResource(R.string.dose_take), maxLines = 1, softWrap = false, )
				}
			}
			if (onReset != null) {
				TextButton(shapes = ButtonDefaults.shapes(), onClick = onReset, modifier = Modifier.fillMaxWidth()) {
					Text(stringResource(R.string.dose_reset), color = MaterialTheme.colorScheme.error)
				}
			}
		}
	}

	if (choosing) {
		SnoozeChooser(
			defaultMinutes = snoozeMinutes,
			onPick = { minutes -> choosing = false; onSnooze(minutes) },
			onCustom = { choosing = false; customTime = true },
			onDismiss = { choosing = false },
		)
	}
	if (customTime) {
		TimeDialog(
			initial = LocalTime.now().plusMinutes(30),
			onConfirm = { picked ->
				customTime = false
				onSnoozeAt(snoozeAtMillis(picked))
			},
			onDismiss = { customTime = false },
		)
	}
}

/** Выбор срока отсрочки: по умолчанию из настроек, варианты и своё время. */
@Composable
private fun SnoozeChooser(defaultMinutes: Int, onPick: (Int) -> Unit, onCustom: () -> Unit, onDismiss: () -> Unit) {
	AlertDialog(
		onDismissRequest = onDismiss,
		title = { Text(stringResource(R.string.dose_snooze_title)) },
		text = {
			Column(Modifier.fillMaxWidth()) {
				(listOf(defaultMinutes) + SnoozeChoices.filter { it != defaultMinutes }).forEach { minutes ->
					TextButton(onClick = { onPick(minutes) }, modifier = Modifier.fillMaxWidth(), shapes = ButtonDefaults.shapes()) {
						val label = stringResource(R.string.dose_snooze_minutes, minutes)
						Text(if (minutes == defaultMinutes) "$label · ${stringResource(R.string.dose_snooze_default)}" else label)
					}
				}
			}
		},
		confirmButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onCustom) { Text(stringResource(R.string.night_threshold_custom)) } },
		dismissButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
	)
}

/** Ближайший момент с таким временем суток: сегодня, если ещё впереди, иначе завтра. */
private fun snoozeAtMillis(time: LocalTime): Long {
	val now = LocalDateTime.now()
	val candidate = LocalDateTime.of(LocalDate.now(), time)
	return (if (candidate.isAfter(now)) candidate else candidate.plusDays(1)).toEpochMillis()
}
