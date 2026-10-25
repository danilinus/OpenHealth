@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.profile

import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.domain.DoseStatus
import com.example.openhealth.domain.DoseUnit
import com.example.openhealth.ui.common.ActionIcons
import com.example.openhealth.ui.common.MedicationIcon
import androidx.compose.ui.graphics.vector.ImageVector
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

/** Единицы, у которых шаг дозы дробный: жидкости и массы. */
private val FractionalUnits = setOf(DoseUnit.ML, DoseUnit.MG, DoseUnit.G, DoseUnit.MCG, DoseUnit.ML_SOLUTION)

/** Высота таблеточек и поля заметки на странице приёма. */
private val PillHeight = 40.dp

/** Высота крупных кнопок внизу: «Отложить», «Пропустить», «Принять». */
private val ButtonHeight = 56.dp

/** Отступ между элементами страницы: один на всех. */
private val Gap = 8.dp

/** Сколько символов заметки видно на таблетке. */
private const val NoteHintLength = 24

/**
 * Страница приёма. Шапка, ряд «время и доза», заметка под ним, внизу «Отложить» и «Пропустить» в одну строку и
 * «Принять» на всю ширину. [onReset] есть, только если приём уже отмечен.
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
	val unitType = dose.schedule.dosageUnit
	val step = if (unitType in FractionalUnits) BigDecimal("0.5") else BigDecimal.ONE
	// Доза хранится текстом: её можно и менять кнопками, и вводить с клавиатуры
	var amountText by remember { mutableStateOf(formatAmount(existing?.dosage ?: dose.schedule.dosage)) }
	var editingAmount by remember { mutableStateOf(false) }
	var amountFocused by remember { mutableStateOf(false) }
	val amountFocus = remember { FocusRequester() }
	val amount = parseAmount(amountText) ?: BigDecimal.ZERO
	var note by remember { mutableStateOf(existing?.note.orEmpty()) }
	var noteOpen by remember { mutableStateOf(false) }
	var attempted by remember { mutableStateOf(false) }
	var choosing by remember { mutableStateOf(false) }
	var customTime by remember { mutableStateOf(false) }
	var editingIntake by remember { mutableStateOf(false) }
	// Фактическое время: у уже принятого — его прежнее, у остальных — сейчас
	val takenAt = existing?.takeIf { it.status == DoseStatus.TAKEN }?.takenAt
	var intake by remember { mutableStateOf((takenAt ?: System.currentTimeMillis()).toLocalDateTime()) }
	var intakeNow by remember { mutableStateOf(takenAt == null) }
	val future = intake.isAfter(LocalDateTime.now())
	val snoozedUntil = existing?.takeIf { it.status == DoseStatus.SNOOZED }?.snoozedUntil
	val pending = existing == null || existing.status in PendingStatuses
	val time = formatTime(dose.plannedAt.toLocalDateTime().toLocalTime())
	val unit = stringResource(doseUnitRes(unitType))

	// Курсор в поле дозы ставится сразу, а поле закрывается, когда фокус уходит или нажат «Готово»
	LaunchedEffect(editingAmount) {
		if (editingAmount) amountFocus.requestFocus()
	}

	ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
		Column(
			Modifier.navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 16.dp),
			verticalArrangement = Arrangement.spacedBy(Gap),
		) {
			// Шапка: иконка, название и плановое время; отсрочка — отдельной строкой
			Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
				MedicationIcon(dose.medication)
				Column {
					Text(dose.medication.name, style = MaterialTheme.typography.headlineSmall)
					Text(
						stringResource(R.string.dose_at_time, time),
						style = MaterialTheme.typography.bodySmall,
						color = MaterialTheme.colorScheme.onSurfaceVariant,
					)
					if (snoozedUntil != null) {
						// Нейтральный цвет: отсрочка — не просрочка
						Text(
							stringResource(R.string.dose_snoozed_until, formatTime(snoozedUntil.toLocalDateTime().toLocalTime())),
							style = MaterialTheme.typography.bodySmall,
							color = MaterialTheme.colorScheme.onSurfaceVariant,
						)
					}
				}
			}
			// Выбор отсрочки — прямо в листе: всплывающее меню оказалось бы под окном листа
			if (choosing) {
				SnoozeOptions(
					items = snoozeMenu(defaultMinutes = snoozeMinutes, onPick = onSnooze, onCustom = { customTime = true }),
					onBack = { choosing = false },
				)
				return@Column
			}
			// Ряд 1: фактическое время приёма, затем количество справа от него
			Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Gap)) {
				Pill(text = formatTime(intake.toLocalTime()), icon = ActionIcons.history) { editingIntake = true }
				Row(
					Modifier
						.height(PillHeight)
						.border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
						.padding(horizontal = 4.dp),
					verticalAlignment = Alignment.CenterVertically,
				) {
					IconButton(onClick = { amountText = formatAmount((amount - step).max(BigDecimal.ZERO)) }, modifier = Modifier.size(32.dp)) {
						Icon(Icons.Default.Remove, contentDescription = stringResource(R.string.dose_stepper_less), modifier = Modifier.size(18.dp))
					}
					if (editingAmount) {
						BasicTextField(
							value = amountText,
							onValueChange = { amountText = it },
							singleLine = true,
							textStyle = MaterialTheme.typography.labelLarge.copy(color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center),
							keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
							keyboardActions = KeyboardActions(onDone = { editingAmount = false }),
							cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
							modifier = Modifier
								.width(56.dp)
								.focusRequester(amountFocus)
								.onFocusChanged { state ->
									if (state.isFocused) {
										amountFocused = true
									} else if (amountFocused) {
										editingAmount = false
										amountFocused = false
									}
								},
						)
						Text(unit, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(end = 8.dp))
					} else {
						Text(
							"${formatAmount(amount)} $unit",
							style = MaterialTheme.typography.labelLarge,
							maxLines = 1,
							softWrap = false,
							modifier = Modifier
								.clickable {
									amountFocused = false
									editingAmount = true
								}
								.padding(horizontal = 8.dp),
						)
					}
					IconButton(onClick = { amountText = formatAmount(amount + step) }, modifier = Modifier.size(32.dp)) {
						Icon(Icons.Default.Add, contentDescription = stringResource(R.string.dose_stepper_more), modifier = Modifier.size(18.dp))
					}
				}
			}
			// Ряд 2: заметка. Пустая — пунктирная кнопка «+ Заметка»; есть текст — он и показан
			AnimatedVisibility(
				visible = !noteOpen,
				enter = fadeIn() + expandVertically(),
				exit = fadeOut() + shrinkVertically(),
			) {
				if (note.isBlank()) {
					DashedPill(text = stringResource(R.string.dose_note_add)) { noteOpen = true }
				} else {
					Pill(text = note.trim().take(NoteHintLength) + if (note.trim().length > NoteHintLength) "…" else "") { noteOpen = true }
				}
			}
			AnimatedVisibility(
				visible = noteOpen,
				enter = fadeIn() + expandVertically(),
				exit = fadeOut() + shrinkVertically(),
			) {
				OutlinedTextField(
					value = note,
					onValueChange = { note = it },
					label = { Text(stringResource(R.string.note)) },
					singleLine = true,
					modifier = Modifier.fillMaxWidth(),
				)
			}
			if (attempted && (amount.signum() <= 0 || future)) {
				Text(
					stringResource(if (future) R.string.dose_intake_future else R.string.error_dosage),
					style = MaterialTheme.typography.bodySmall,
					color = MaterialTheme.colorScheme.error,
				)
			}
			// Отложить и пропустить — только для ожидающего приёма; у отмеченного остаётся «Принять»
			if (pending) {
				Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Gap)) {
					// Отложить можно только то, время чего уже наступило
					if (dose.plannedAt <= System.currentTimeMillis()) {
						OutlinedButton(
							shape = CircleShape,
							onClick = { choosing = true },
							contentPadding = PaddingValues(horizontal = 8.dp),
							modifier = Modifier.weight(1f).height(ButtonHeight),
						) {
							Icon(ActionIcons.postpone, contentDescription = null, modifier = Modifier.size(20.dp))
							Spacer(Modifier.width(6.dp))
							Text(stringResource(R.string.dose_snooze), style = MaterialTheme.typography.titleMedium, maxLines = 1, softWrap = false)
						}
					}
					OutlinedButton(
						shape = CircleShape,
						onClick = { onSkip(note.trim()) },
						contentPadding = PaddingValues(horizontal = 8.dp),
						modifier = Modifier.weight(1f).height(ButtonHeight),
					) {
						Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(20.dp))
						Spacer(Modifier.width(6.dp))
						Text(stringResource(R.string.dose_skip), style = MaterialTheme.typography.titleMedium, maxLines = 1, softWrap = false)
					}
				}
			}
			Button(
				shape = CircleShape,
				onClick = {
					// «Сейчас» — момент нажатия, а не открытия страницы
					val at = if (intakeNow) LocalDateTime.now() else intake
					if (amount.signum() <= 0 || at.isAfter(LocalDateTime.now())) {
						attempted = true
					} else {
						onTake(amount, note.trim(), at.toEpochMillis())
					}
				},
				modifier = Modifier.fillMaxWidth().height(ButtonHeight),
			) {
				Icon(ActionIcons.take, contentDescription = null, modifier = Modifier.size(20.dp))
				Spacer(Modifier.width(6.dp))
				Text(stringResource(R.string.dose_take), style = MaterialTheme.typography.titleMedium, maxLines = 1)
			}
			if (onReset != null) {
				TextButton(onClick = onReset, modifier = Modifier.fillMaxWidth().height(ButtonHeight)) {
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

/** Варианты отсрочки внутри листа приёма: строки с длительностью, внизу — «Назад» к странице приёма. */
@Composable
private fun SnoozeOptions(items: List<MenuAction>, onBack: () -> Unit) {
	Text(stringResource(R.string.dose_snooze_title), style = MaterialTheme.typography.titleMedium)
	Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
		Column(Modifier.padding(vertical = 8.dp)) {
			items.forEach { action ->
				Row(
					Modifier
						.fillMaxWidth()
						.height(56.dp)
						.clickable { onBack(); action.onClick() }
						.padding(horizontal = 16.dp),
					verticalAlignment = Alignment.CenterVertically,
					horizontalArrangement = Arrangement.spacedBy(12.dp),
				) {
					Icon(action.icon, contentDescription = null, modifier = Modifier.size(20.dp))
					Column(Modifier.weight(1f)) {
						Text(action.label, style = MaterialTheme.typography.bodyLarge)
						action.supporting?.let {
							Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
						}
					}
				}
			}
		}
	}
	TextButton(onClick = onBack, modifier = Modifier.fillMaxWidth().height(ButtonHeight)) {
		Text(stringResource(R.string.back))
	}
}

/** Таблетка с текстом: та же высота и форма, что у остальных элементов страницы. */
@Composable
private fun Pill(text: String, icon: ImageVector? = null, onClick: () -> Unit) {
	OutlinedButton(
		shape = CircleShape,
		onClick = onClick,
		contentPadding = PaddingValues(horizontal = 16.dp),
		modifier = Modifier.height(PillHeight),
	) {
		if (icon != null) {
			Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
			Spacer(Modifier.width(6.dp))
		}
		Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
	}
}

/** Таблетка с пунктирной обводкой: пустая заметка, «+ Заметка». */
@Composable
private fun DashedPill(text: String, onClick: () -> Unit) {
	val outline = MaterialTheme.colorScheme.outline
	val strokeWidth = with(LocalDensity.current) { 1.dp.toPx() }
	Box(
		Modifier
			.height(PillHeight)
			.clickable(onClick = onClick)
			.drawBehind {
				drawRoundRect(
					color = outline,
					topLeft = Offset(strokeWidth / 2, strokeWidth / 2),
					size = Size(size.width - strokeWidth, size.height - strokeWidth),
					cornerRadius = CornerRadius(size.height / 2),
					style = Stroke(width = strokeWidth, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))),
				)
			}
			.padding(horizontal = 16.dp),
		contentAlignment = Alignment.Center,
	) {
		Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
	}
}

/**
 * Пункты меню «Отложить» одной группой: 5 минут, 10, 15, 30, 1 час и «Своё время». Срок по умолчанию из настроек
 * отмечен мелкой подписью под названием пункта.
 */
@Composable
private fun snoozeMenu(defaultMinutes: Int, onPick: (Int) -> Unit, onCustom: () -> Unit): List<MenuAction> {
	val items = SnoozeChoices.map { minutes ->
		MenuAction(
			label = if (minutes == 60) stringResource(R.string.dose_hour) else pluralStringResource(R.plurals.dose_minutes_plural, minutes, minutes),
			icon = ActionIcons.postpone,
			supporting = if (minutes == defaultMinutes) stringResource(R.string.dose_snooze_default) else null,
			onClick = { onPick(minutes) },
		)
	}
	return items + MenuAction(stringResource(R.string.dose_snooze_custom), ActionIcons.postpone, onClick = onCustom)
}

/** Ближайший момент с таким временем суток: сегодня, если ещё впереди, иначе завтра. */
private fun snoozeAtMillis(time: LocalTime): Long {
	val now = LocalDateTime.now()
	val candidate = LocalDateTime.of(LocalDate.now(), time)
	return (if (candidate.isAfter(now)) candidate else candidate.plusDays(1)).toEpochMillis()
}
