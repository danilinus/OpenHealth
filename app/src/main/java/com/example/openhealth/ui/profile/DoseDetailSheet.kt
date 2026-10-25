@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.text.style.TextAlign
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

/** Варианты отложить, в минутах. 60 подписывается как «1 час». Своё время — отдельной кнопкой. */
private val SnoozeChoices = listOf(5, 10, 15, 30, 60)

/** Высота у «Отложить» и «Пропустить» одинаковая. */
private val SecondaryButtonHeight = 48.dp

/**
 * Страница приёма: время, доза и заметка меняются до отметки. Сверху два одинаковых по размеру кнопки:
 * «Отложить» (открывает выбор срока) и «Пропустить» с крестиком. Внизу — «Принять» на всю ширину.
 * [onReset] есть, только если приём уже отмечен.
 */
@Composable
fun DoseDetailSheet(
	dose: PlannedDose,
	snoozeMinutes: Int,
	onDismiss: () -> Unit,
	onTake: (dosage: BigDecimal, note: String) -> Unit,
	onSkip: (note: String) -> Unit,
	/** Отложить на минуты (из выбора). */
	onSnooze: (minutes: Int) -> Unit,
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
			verticalArrangement = Arrangement.spacedBy(12.dp),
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
				minLines = 1,
				modifier = Modifier.fillMaxWidth(),
			)
			// «Отложить» и «Пропустить»: одинаковые высота, ширина, отступы, шрифт и обводка
			Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
				OutlinedButton(
					shapes = ButtonDefaults.shapes(),
					onClick = { choosing = true },
					contentPadding = PaddingValues(horizontal = 8.dp),
					modifier = Modifier.weight(1f).height(SecondaryButtonHeight),
				) {
					Icon(ActionIcons.postpone, contentDescription = null, modifier = Modifier.size(18.dp))
					Text(
						stringResource(R.string.dose_snooze),
						style = MaterialTheme.typography.labelLarge,
						maxLines = 1,
						softWrap = false,
						modifier = Modifier.padding(start = 6.dp),
					)
				}
				OutlinedButton(
					shapes = ButtonDefaults.shapes(),
					onClick = { onSkip(note.trim()) },
					contentPadding = PaddingValues(horizontal = 8.dp),
					modifier = Modifier.weight(1f).height(SecondaryButtonHeight),
				) {
					Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(18.dp))
					Text(
						stringResource(R.string.dose_skip),
						style = MaterialTheme.typography.labelLarge,
						maxLines = 1,
						softWrap = false,
						modifier = Modifier.padding(start = 6.dp),
					)
				}
			}
			Button(
				shapes = ButtonDefaults.shapes(),
				onClick = { val ok = parsed; if (ok == null) attempted = true else onTake(ok, note.trim()) },
				modifier = Modifier.fillMaxWidth().height(60.dp),
			) {
				Icon(ActionIcons.take, contentDescription = null, modifier = Modifier.size(22.dp))
				Text(stringResource(R.string.dose_take), style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1, modifier = Modifier.padding(start = 8.dp))
			}
			if (onReset != null) {
				TextButton(shapes = ButtonDefaults.shapes(), onClick = onReset, modifier = Modifier.fillMaxWidth()) {
					Text(stringResource(R.string.dose_reset), color = MaterialTheme.colorScheme.error)
				}
			}
		}
	}

	if (choosing) {
		SnoozeSheet(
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

/** Выбор срока отсрочки: нижний лист с будильником и круглыми чипами; выделен срок по умолчанию из настроек. */
@Composable
private fun SnoozeSheet(defaultMinutes: Int, onPick: (Int) -> Unit, onCustom: () -> Unit, onDismiss: () -> Unit) {
	ModalBottomSheet(onDismissRequest = onDismiss) {
		Column(
			Modifier.navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 16.dp),
			verticalArrangement = Arrangement.spacedBy(16.dp),
			horizontalAlignment = Alignment.CenterHorizontally,
		) {
			Icon(ActionIcons.postpone, contentDescription = null, modifier = Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
			Text(stringResource(R.string.dose_snooze_title), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
			FlowRow(
				Modifier.fillMaxWidth(),
				horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
				verticalArrangement = Arrangement.spacedBy(10.dp),
			) {
				SnoozeChoices.forEach { minutes ->
					FilterChip(
						selected = minutes == defaultMinutes,
						onClick = { onPick(minutes) },
						shape = CircleShape,
						label = {
							Text(
								if (minutes == 60) stringResource(R.string.dose_hour) else stringResource(R.string.dose_minutes_short, minutes),
								maxLines = 1,
								softWrap = false,
							)
						},
					)
				}
				FilterChip(
					selected = false,
					onClick = onCustom,
					shape = CircleShape,
					label = { Text(stringResource(R.string.dose_snooze_custom), maxLines = 1, softWrap = false) },
				)
			}
		}
	}
}

/** Ближайший момент с таким временем суток: сегодня, если ещё впереди, иначе завтра. */
private fun snoozeAtMillis(time: LocalTime): Long {
	val now = LocalDateTime.now()
	val candidate = LocalDateTime.of(LocalDate.now(), time)
	return (if (candidate.isAfter(now)) candidate else candidate.plusDays(1)).toEpochMillis()
}
