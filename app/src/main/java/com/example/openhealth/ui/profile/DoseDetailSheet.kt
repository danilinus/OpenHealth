@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Schedule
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.example.openhealth.R
import com.example.openhealth.domain.DoseStatus
import com.example.openhealth.ui.common.ActionIcons
import com.example.openhealth.ui.common.ActionMenu
import com.example.openhealth.ui.common.ItemIcon
import com.example.openhealth.ui.common.MenuAction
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

/** Варианты отложить, в минутах. 60 подписывается как «1 час». Своё время — последним пунктом. */
private val SnoozeChoices = listOf(5, 10, 15, 30, 60)

/** Статусы, при которых приём ещё можно отложить или пропустить. */
private val PendingStatuses = setOf(DoseStatus.PLANNED, DoseStatus.SNOOZED)

/** Высота у «Отложить» и «Пропустить» одинаковая. */
private val SecondaryButtonHeight = 48.dp

/**
 * Страница приёма: фактическое время, доза и заметка меняются до отметки и после неё. Пока приём ожидает,
 * сверху два одинаковых по размеру кнопки: «Отложить» (открывает выбор срока) и «Пропустить» с крестиком.
 * Внизу — «Принять» на всю ширину. [onReset] есть, только если приём уже отмечен.
 */
@Composable
fun DoseDetailSheet(
	dose: PlannedDose,
	snoozeMinutes: Int,
	onDismiss: () -> Unit,
	/** «Принял»: доза, заметка и фактическое время приёма (epoch millis). */
	onTake: (dosage: BigDecimal, note: String, takenAt: Long) -> Unit,
	onSkip: (note: String) -> Unit,
	/** Отложить на минуты (из выбора). */
	onSnooze: (minutes: Int) -> Unit,
	/** Отложить до точного времени (epoch millis). */
	onSnoozeAt: (atMillis: Long) -> Unit,
	onReset: (() -> Unit)?,
) {
	val existing = dose.event
	var dosage by remember { mutableStateOf(formatAmount(existing?.dosage ?: dose.schedule.dosage)) }
	var note by remember { mutableStateOf(existing?.note.orEmpty()) }
	var attempted by remember { mutableStateOf(false) }
	var choosing by remember { mutableStateOf(false) }
	var customTime by remember { mutableStateOf(false) }
	var editingIntake by remember { mutableStateOf(false) }
	// Фактическое время: у уже принятого — его прежнее, у остальных — сейчас
	val takenAt = existing?.takeIf { it.status == DoseStatus.TAKEN }?.takenAt
	var intake by remember { mutableStateOf((takenAt ?: System.currentTimeMillis()).toLocalDateTime()) }
	var intakeNow by remember { mutableStateOf(takenAt == null) }
	val parsed = parseAmount(dosage)?.takeIf { it.signum() > 0 }
	val future = intake.isAfter(LocalDateTime.now())
	val snoozedUntil = existing?.takeIf { it.status == DoseStatus.SNOOZED }?.snoozedUntil
	val pending = existing == null || existing.status in PendingStatuses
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
					if (snoozedUntil != null) {
						// Нейтральный цвет: отсрочка — не просрочка
						Text(
							stringResource(R.string.dose_snoozed_until, formatTime(snoozedUntil.toLocalDateTime().toLocalTime())),
							style = MaterialTheme.typography.bodyMedium,
							color = MaterialTheme.colorScheme.onSurfaceVariant,
						)
					}
				}
			}
			Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
				Text(
					stringResource(R.string.dose_intake_time),
					style = MaterialTheme.typography.labelLarge,
					color = MaterialTheme.colorScheme.onSurfaceVariant,
				)
				// Одна кнопка с фактическим временем: «Сейчас» по умолчанию, иначе «Принято в HH:mm»
				OutlinedButton(
					shapes = ButtonDefaults.shapes(),
					onClick = { editingIntake = true },
					contentPadding = PaddingValues(horizontal = 12.dp),
				) {
					Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
					Text(
						if (intakeNow) {
							stringResource(R.string.dose_intake_now)
						} else {
							stringResource(R.string.dose_intake_taken_at, formatTime(intake.toLocalTime()))
						},
						style = MaterialTheme.typography.labelLarge,
						maxLines = 1,
						modifier = Modifier.padding(start = 6.dp),
					)
				}
			}
			if (attempted && future) {
				Text(stringResource(R.string.dose_intake_future), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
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
			// Отложить и пропустить — только для ожидающего приёма; у отмеченного остаётся «Принять»
			if (pending) {
				// «Отложить» и «Пропустить»: одинаковые высота, ширина, отступы, шрифт и обводка
				Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
					// Выпадающее меню «Отложить» открывается прямо у кнопки
					Box(Modifier.weight(1f)) {
						OutlinedButton(
							shapes = ButtonDefaults.shapes(),
							onClick = { choosing = true },
							contentPadding = PaddingValues(horizontal = 8.dp),
							modifier = Modifier.fillMaxWidth().height(SecondaryButtonHeight),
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
						// Затемнение на весь экран, включая верхнюю и нижнюю панели; касание вне меню закрывает его
						if (choosing) {
							Popup(
								onDismissRequest = { choosing = false },
								properties = PopupProperties(focusable = false, clippingEnabled = false),
							) {
								Box(
									Modifier
										.fillMaxSize()
										.background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
										.clickable { choosing = false },
								)
							}
						}
						ActionMenu(
							expanded = choosing,
							onDismiss = { choosing = false },
							groups = snoozeMenu(defaultMinutes = snoozeMinutes, onPick = onSnooze, onCustom = { customTime = true }),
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
			}
			Button(
				shapes = ButtonDefaults.shapes(),
				onClick = {
					val ok = parsed
					// «Сейчас» — момент нажатия, а не открытия страницы
					val at = if (intakeNow) LocalDateTime.now() else intake
					if (ok == null || at.isAfter(LocalDateTime.now())) attempted = true else onTake(ok, note.trim(), at.toEpochMillis())
				},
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

	if (editingIntake) {
		// Дата остаётся прежней, меняется только время
		TimeDialog(
			initial = intake.toLocalTime(),
			onConfirm = { picked ->
				editingIntake = false
				intake = LocalDateTime.of(intake.toLocalDate(), picked)
				intakeNow = false
			},
			onDismiss = { editingIntake = false },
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

/**
 * Пункты меню «Отложить» одной группой: 5 минут, 10, 15, 30, 1 час и «Своё время». Срок по умолчанию из настроек
 * отмечен мелкой подписью под названием пункта.
 */
@Composable
private fun snoozeMenu(defaultMinutes: Int, onPick: (Int) -> Unit, onCustom: () -> Unit): List<List<MenuAction>> {
	val items = SnoozeChoices.map { minutes ->
		MenuAction(
			label = if (minutes == 60) stringResource(R.string.dose_hour) else pluralStringResource(R.plurals.dose_minutes_plural, minutes, minutes),
			icon = ActionIcons.postpone,
			supporting = if (minutes == defaultMinutes) stringResource(R.string.dose_snooze_default) else null,
			onClick = { onPick(minutes) },
		)
	} + MenuAction(stringResource(R.string.dose_snooze_custom), ActionIcons.postpone, onClick = onCustom)
	return listOf(items)
}

/** Ближайший момент с таким временем суток: сегодня, если ещё впереди, иначе завтра. */
private fun snoozeAtMillis(time: LocalTime): Long {
	val now = LocalDateTime.now()
	val candidate = LocalDateTime.of(LocalDate.now(), time)
	return (if (candidate.isAfter(now)) candidate else candidate.plusDays(1)).toEpochMillis()
}
