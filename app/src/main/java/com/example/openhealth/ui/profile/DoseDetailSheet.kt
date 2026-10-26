@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.profile

import kotlinx.coroutines.delay
import androidx.compose.runtime.produceState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDropdownMenuItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SplitButtonShapes
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.foundation.layout.PaddingValues
import com.example.openhealth.R
import com.example.openhealth.domain.DoseStatus
import com.example.openhealth.domain.DoseUnit
import com.example.openhealth.domain.TimingNote
import com.example.openhealth.ui.common.ActionIcons
import com.example.openhealth.ui.common.MedicationIcon
import com.example.openhealth.ui.common.TimeDialog
import com.example.openhealth.ui.common.formatAmount
import com.example.openhealth.ui.common.formatTime
import com.example.openhealth.ui.common.parseAmount
import com.example.openhealth.ui.common.rememberHaptics
import com.example.openhealth.ui.common.toEpochMillis
import com.example.openhealth.ui.common.toLocalDateTime
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Варианты «Отложить», в минутах. 60 подписывается как «1 час». Своё время — последним пунктом. */
private val SnoozeChoices = listOf(5, 10, 15, 30, 60)

/** Статусы, при которых приём ещё можно отложить или пропустить. */
private val PendingStatuses = setOf(DoseStatus.PLANNED, DoseStatus.SNOOZED)

/** Единицы, у которых шаг дозы дробный: жидкости и массы. */
internal val FractionalUnits = setOf(DoseUnit.ML, DoseUnit.MG, DoseUnit.G, DoseUnit.MCG, DoseUnit.ML_SOLUTION)

private val ButtonHeight = 56.dp

/** Стрелка составной кнопки: значок 28 dp и отступы слева 2 dp, справа 6 dp; ширина по содержимому. */
private val ArrowIconSize = 28.dp
private val ArrowStartMargin = 1.dp
private val ArrowEndMargin = 4.dp
private val ArrowWidth = ArrowStartMargin + ArrowIconSize + ArrowEndMargin

/**
 * Форма стрелки составной кнопки: слева малое скругление, справа полукруг на всю высоту. Обычный `RoundedCornerShape`
 * ужимает радиус до половины ширины, а стрелка уже, чем выше, поэтому контур строим сами.
 */
private val ArrowButtonShape = object : Shape {
	override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
		val inner = with(density) { 4.dp.toPx() }.coerceAtMost(size.width / 2)
		val outer = (size.height / 2).coerceAtMost(size.width - inner)
		val path = Path().apply {
			moveTo(inner, 0f)
			lineTo(size.width - outer, 0f)
			arcTo(Rect(size.width - 2 * outer, 0f, size.width, 2 * outer), -90f, 90f, false)
			lineTo(size.width, size.height - outer)
			arcTo(Rect(size.width - 2 * outer, size.height - 2 * outer, size.width, size.height), 0f, 90f, false)
			lineTo(inner, size.height)
			arcTo(Rect(0f, size.height - 2 * inner, 2 * inner, size.height), 90f, 90f, false)
			lineTo(0f, inner)
			arcTo(Rect(0f, 0f, 2 * inner, 2 * inner), 180f, 90f, false)
			close()
		}
		return Outline.Generic(path)
	}
}
private val TakeHeight = 64.dp

/**
 * Лист приёма. Сверху — препарат, плановое время и когда принимать. Ниже две плитки: «Принято в» (касание меняет время)
 * и «Доза» со степпером; поле заметки всегда на виду. Внизу «Отложить» (всплывающее меню у кнопки, срок по умолчанию
 * выделен) и «Пропустить», под ними крупная «Принять». [onReset] есть, только если приём уже отмечен.
 */
@Composable
fun DoseDetailSheet(
	dose: PlannedDose,
	snoozeMinutes: Int,
	onDismiss: () -> Unit,
	onTake: (dosage: BigDecimal, note: String, takenAt: Long) -> Unit,
	onSkip: (note: String) -> Unit,
	onSnooze: (minutes: Int) -> Unit,
	onSnoozeAt: (atMillis: Long) -> Unit,
	onReset: (() -> Unit)?,
) {
	val colors = MaterialTheme.colorScheme
	val haptics = rememberHaptics()
	val existing = dose.event
	val unitType = dose.schedule.dosageUnit
	val step = if (unitType in FractionalUnits) BigDecimal("0.5") else BigDecimal.ONE
	var amountText by remember { mutableStateOf(formatAmount(existing?.dosage ?: dose.schedule.dosage)) }
	val amount = parseAmount(amountText) ?: BigDecimal.ZERO
	var note by remember { mutableStateOf(existing?.note.orEmpty()) }
	var attempted by remember { mutableStateOf(false) }
	var snoozeMenu by remember { mutableStateOf(false) }
	var customTime by remember { mutableStateOf(false) }
	var editingIntake by remember { mutableStateOf(false) }
	// Фактическое время: у уже принятого — его прежнее, у остальных — «сейчас» в момент нажатия
	val takenAt = existing?.takeIf { it.status == DoseStatus.TAKEN }?.takenAt
	var intake by remember { mutableStateOf((takenAt ?: System.currentTimeMillis()).toLocalDateTime()) }
	var intakeNow by remember { mutableStateOf(takenAt == null) }
	val future = !intakeNow && intake.isAfter(LocalDateTime.now())
	// Пока время не выбрано руками, показываем текущее и обновляем его каждую минуту
	val clock by produceState(LocalTime.now()) {
		while (true) {
			value = LocalTime.now()
			delay(60_000L - (value.second * 1000L + value.nano / 1_000_000))
		}
	}
	val snoozedUntil = existing?.takeIf { it.status == DoseStatus.SNOOZED }?.snoozedUntil
	val pending = existing == null || existing.status in PendingStatuses
	// Отложить можно только то, время чего уже наступило; приём впереди можно перенести на другое время
	val canSnooze = pending && dose.plannedAt <= System.currentTimeMillis()
	val canReschedule = pending && !canSnooze
	var rescheduleTime by remember { mutableStateOf(false) }
	val planned = formatTime(dose.plannedAt.toLocalDateTime().toLocalTime())
	val unit = stringResource(doseUnitRes(unitType))
	val snoozeChoose = stringResource(R.string.dose_snooze_choose)
	val timing = dose.schedule.timingNote.takeIf { it != TimingNote.BY_TIME }?.let {
		if (it == TimingNote.OTHER) dose.schedule.note.takeIf { n -> n.isNotBlank() } else stringResource(timingLabel(it))
	}

	ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
		Column(
			Modifier.navigationBarsPadding().padding(horizontal = 24.dp).padding(top = 4.dp, bottom = 24.dp),
			verticalArrangement = Arrangement.spacedBy(24.dp),
		) {
			Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
				MedicationIcon(dose.medication, size = 64.dp)
				Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
					Text(dose.medication.name, style = MaterialTheme.typography.headlineSmallEmphasized)
					Text(
						listOfNotNull(stringResource(R.string.dose_at_time, planned), timing).joinToString(" · "),
						style = MaterialTheme.typography.bodyMedium,
						color = colors.onSurfaceVariant,
					)
					if (snoozedUntil != null) {
						Text(
							stringResource(R.string.dose_snoozed_until, formatTime(snoozedUntil.toLocalDateTime().toLocalTime())),
							style = MaterialTheme.typography.labelLarge,
							color = colors.tertiary,
						)
					}
				}
			}

			Row(Modifier.fillMaxWidth().height(96.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
				Tile(label = stringResource(R.string.dose_taken_at), modifier = Modifier.weight(1f), onClick = { editingIntake = true }) {
					Text(
						formatTime(if (intakeNow) clock else intake.toLocalTime()),
						style = MaterialTheme.typography.displaySmall,
						maxLines = 1,
						softWrap = false,
						autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = 36.sp),
						color = if (future) colors.error else colors.onSurface,
					)
				}
				Tile(label = stringResource(R.string.dose_amount), modifier = Modifier.weight(1.4f)) {
					AmountStepper(
						text = amountText,
						unit = unit,
						onText = { amountText = it },
						onLess = { haptics.tick(); amountText = formatAmount((amount - step).max(BigDecimal.ZERO)) },
						onMore = { haptics.tick(); amountText = formatAmount(amount + step) },
					)
				}
			}

			OutlinedTextField(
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

			if (attempted && (amount.signum() <= 0 || future)) {
				Text(
					stringResource(if (future) R.string.dose_intake_future else R.string.error_dosage),
					style = MaterialTheme.typography.bodySmall,
					color = colors.error,
				)
			}

			// Отдельный отступ: кнопки действий не прилипают к полю заметки
			Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
				if (pending) {
					Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
						if (canSnooze) {
							BoxWithConstraints(Modifier.weight(1f)) {
								// Составная кнопка: левая часть сразу откладывает на срок по умолчанию, стрелка справа открывает выбор срока
								SplitButtonLayout(
									modifier = Modifier.fillMaxWidth().height(ButtonHeight),
									spacing = 2.dp,
									leadingButton = {
										SplitButtonDefaults.TonalLeadingButton(
											onClick = { haptics.tick(); onSnooze(snoozeMinutes) },
											// стрелка (ArrowWidth) и зазор 1 dp между частями: левая часть занимает всё остальное
											modifier = Modifier.fillMaxHeight().width(maxWidth - ArrowWidth - 1.dp),
											contentPadding = PaddingValues(start = 10.dp, end = 4.dp),
										) {
											Icon(ActionIcons.postpone, contentDescription = null, modifier = Modifier.size(20.dp))
											Spacer(Modifier.width(4.dp))
											Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
												Text(
													stringResource(R.string.dose_snooze),
													style = MaterialTheme.typography.titleMedium,
													maxLines = 1,
													softWrap = false,
													autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 16.sp),
												)
												Text(
													if (snoozeMinutes == 60) stringResource(R.string.dose_hour) else pluralStringResource(R.plurals.dose_minutes_plural, snoozeMinutes, snoozeMinutes),
													style = MaterialTheme.typography.labelSmall,
													maxLines = 1,
													softWrap = false,
													autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 12.sp),
												)
											}
										}
									},
									trailingButton = {
										// Своя стрелка вместо стандартной: у библиотечной форма на узкой кнопке не даёт полукруга справа
										Surface(
											onClick = { haptics.tick(); snoozeMenu = true },
											shape = ArrowButtonShape,
											color = colors.secondaryContainer,
											contentColor = colors.onSecondaryContainer,
											modifier = Modifier.fillMaxHeight().semantics { contentDescription = snoozeChoose },
										) {
											Box(Modifier.fillMaxHeight().padding(start = ArrowStartMargin, end = ArrowEndMargin), contentAlignment = Alignment.Center) {
												Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, modifier = Modifier.size(ArrowIconSize))
											}
										}
									},
								)
								// Меню создаётся внутри листа — значит, и показывается поверх него
								SnoozeMenu(
									expanded = snoozeMenu,
									defaultMinutes = snoozeMinutes,
									onDismiss = { snoozeMenu = false },
									onPick = { snoozeMenu = false; onSnooze(it) },
									onCustom = { snoozeMenu = false; customTime = true },
								)
							}
						}
						if (canReschedule) {
							FilledTonalButton(
								onClick = { haptics.tick(); rescheduleTime = true },
								shapes = ButtonDefaults.shapes(),
								modifier = Modifier.weight(1f).height(ButtonHeight),
								contentPadding = PaddingValues(horizontal = 8.dp),
							) {
								Icon(ActionIcons.postpone, contentDescription = null, modifier = Modifier.size(20.dp))
								Spacer(Modifier.width(6.dp))
								Text(
									stringResource(R.string.dose_reschedule),
									style = MaterialTheme.typography.titleMedium,
									maxLines = 1,
									softWrap = false,
									autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 16.sp),
								)
							}
						}
						OutlinedButton(
							onClick = { onSkip(note.trim()) },
							shapes = ButtonDefaults.shapes(),
							modifier = Modifier.weight(1f).height(ButtonHeight),
							contentPadding = PaddingValues(horizontal = 8.dp),
						) {
							Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(20.dp))
							Spacer(Modifier.width(6.dp))
							Text(
								stringResource(R.string.dose_skip),
								style = MaterialTheme.typography.titleMedium,
								maxLines = 1,
								softWrap = false,
								autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 16.sp),
							)
						}
					}
				}
				Button(
					contentPadding = PaddingValues(horizontal = 24.dp, vertical = 0.dp),
					onClick = {
						val at = if (intakeNow) LocalDateTime.now() else intake
						if (amount.signum() <= 0 || at.isAfter(LocalDateTime.now())) {
							attempted = true
						} else {
							haptics.confirm()
							onTake(amount, note.trim(), at.toEpochMillis())
						}
					},
					shapes = ButtonDefaults.shapes(),
					modifier = Modifier.fillMaxWidth().height(TakeHeight),
				) {
					Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(28.dp))
					Spacer(Modifier.width(10.dp))
					// Обрезаем пустые поля строки сверху и снизу, чтобы текст стоял ровно по центру кнопки
					Text(
						stringResource(if (pending) R.string.dose_take else R.string.save),
						style = MaterialTheme.typography.titleLargeEmphasized.copy(
							lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
							platformStyle = PlatformTextStyle(includeFontPadding = false),
						),
						maxLines = 1,
					)
				}
				if (onReset != null) {
					TextButton(onClick = onReset, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth()) {
						Text(stringResource(R.string.dose_reset), color = colors.error)
					}
				}
			}
		}
	}

	if (editingIntake) {
		TimeDialog(
			initial = if (intakeNow) LocalTime.now() else intake.toLocalTime(),
			onConfirm = { picked ->
				editingIntake = false
				intake = LocalDateTime.of(intake.toLocalDate(), picked)
				intakeNow = false
			},
			onDismiss = { editingIntake = false },
		)
	}
	if (rescheduleTime) {
		TimeDialog(
			initial = dose.plannedAt.toLocalDateTime().toLocalTime(),
			onConfirm = { picked -> rescheduleTime = false; onSnoozeAt(rescheduleAtMillis(dose.plannedAt, picked)) },
			onDismiss = { rescheduleTime = false },
		)
	}
	if (customTime) {
		TimeDialog(
			initial = LocalTime.now().plusMinutes(30),
			onConfirm = { picked -> customTime = false; onSnoozeAt(snoozeAtMillis(picked)) },
			onDismiss = { customTime = false },
		)
	}
}

/** Плитка листа приёма: подпись сверху, значение крупно; кликабельна, если передан [onClick]. */
@Composable
private fun Tile(label: String, modifier: Modifier, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
	Surface(
		shape = MaterialTheme.shapes.extraLarge,
		color = MaterialTheme.colorScheme.surfaceContainerHigh,
		modifier = modifier.then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
	) {
		Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
			Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
				Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
			}
			Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.CenterStart) { content() }
		}
	}
}

/** Доза: «−», значение (касание — ввод с клавиатуры) и «+». */
@Composable
internal fun AmountStepper(text: String, unit: String, onText: (String) -> Unit, onLess: () -> Unit, onMore: () -> Unit) {
	var editing by remember { mutableStateOf(false) }
	var focused by remember { mutableStateOf(false) }
	val focus = remember { FocusRequester() }
	LaunchedEffect(editing) { if (editing) focus.requestFocus() }
	Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
		FilledTonalIconButton(onClick = onLess, shapes = IconButtonDefaults.shapes(), modifier = Modifier.size(40.dp)) {
			Icon(Icons.Rounded.Remove, contentDescription = stringResource(R.string.dose_stepper_less))
		}
		Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
			if (editing) {
				BasicTextField(
					value = text,
					onValueChange = onText,
					singleLine = true,
					textStyle = MaterialTheme.typography.headlineSmall.copy(color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center),
					keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
					keyboardActions = KeyboardActions(onDone = { editing = false }),
					cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
					modifier = Modifier
						.fillMaxWidth()
						.focusRequester(focus)
						.onFocusChanged { state -> if (state.isFocused) focused = true else if (focused) { editing = false; focused = false } },
				)
			} else {
				Column(Modifier.clickable { focused = false; editing = true }, horizontalAlignment = Alignment.CenterHorizontally) {
					Text(formatAmount(parseAmount(text)).ifEmpty { "0" }, style = MaterialTheme.typography.headlineSmall, maxLines = 1)
					Text(unit, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
				}
			}
		}
		FilledTonalIconButton(onClick = onMore, shapes = IconButtonDefaults.shapes(), modifier = Modifier.size(40.dp)) {
			Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.dose_stepper_more))
		}
	}
}

/** Всплывающее меню «Отложить» у кнопки. Срок по умолчанию из настроек выделен цветом и подписан. */
@Composable
private fun SnoozeMenu(expanded: Boolean, defaultMinutes: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit, onCustom: () -> Unit) {
	if (!expanded) return
	val colors = MaterialTheme.colorScheme
	// Диалог вместо выпадающего меню: окно затемняет экран позади, а варианты остаются в фокусе
	BasicAlertDialog(onDismissRequest = onDismiss) {
		Surface(shape = MaterialTheme.shapes.extraLarge, color = colors.surfaceContainerHigh, tonalElevation = 6.dp) {
			Column(Modifier.padding(vertical = 12.dp)) {
				Text(
					stringResource(R.string.dose_snooze),
					style = MaterialTheme.typography.titleMediumEmphasized,
					modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
				)
				SnoozeChoices.forEach { minutes ->
					val isDefault = minutes == defaultMinutes
					SnoozeRow(
						icon = if (isDefault) Icons.Rounded.Check else ActionIcons.postpone,
						text = if (minutes == 60) stringResource(R.string.dose_hour) else pluralStringResource(R.plurals.dose_minutes_plural, minutes, minutes),
						supporting = if (isDefault) stringResource(R.string.dose_snooze_default) else null,
						highlighted = isDefault,
						onClick = { onPick(minutes) },
					)
				}
				SnoozeRow(icon = ActionIcons.schedule, text = stringResource(R.string.dose_snooze_custom), supporting = null, highlighted = false, onClick = onCustom)
			}
		}
	}
}

/** Строка варианта отсрочки; срок по умолчанию выделен тем же тоном, что кнопка «Отложить». */
@Composable
private fun SnoozeRow(icon: ImageVector, text: String, supporting: String?, highlighted: Boolean, onClick: () -> Unit) {
	val colors = MaterialTheme.colorScheme
	Row(
		Modifier
			.fillMaxWidth()
			.padding(horizontal = 12.dp)
			.clip(MaterialTheme.shapes.large)
			.background(if (highlighted) colors.secondaryContainer else Color.Transparent)
			.clickable(onClick = onClick)
			.padding(horizontal = 12.dp, vertical = 12.dp),
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.spacedBy(16.dp),
	) {
		Icon(icon, contentDescription = null, tint = if (highlighted) colors.onSecondaryContainer else colors.onSurfaceVariant)
		Column {
			Text(text, style = MaterialTheme.typography.bodyLarge, color = if (highlighted) colors.onSecondaryContainer else colors.onSurface)
			if (supporting != null) Text(supporting, style = MaterialTheme.typography.bodySmall, color = if (highlighted) colors.onSecondaryContainer else colors.onSurfaceVariant)
		}
	}
}

/** Ближайший момент с таким временем суток: сегодня, если ещё впереди, иначе завтра. */
private fun snoozeAtMillis(time: LocalTime): Long {
	val now = LocalDateTime.now()
	val candidate = LocalDateTime.of(LocalDate.now(), time)
	return (if (candidate.isAfter(now)) candidate else candidate.plusDays(1)).toEpochMillis()
}

/** Момент переноса приёма: [picked] в день планового момента; если он уже прошёл — ближайшее такое время (см. [snoozeAtMillis]). */
private fun rescheduleAtMillis(plannedAt: Long, picked: LocalTime): Long {
	val candidate = LocalDateTime.of(plannedAt.toLocalDateTime().toLocalDate(), picked)
	return if (candidate.isAfter(LocalDateTime.now())) candidate.toEpochMillis() else snoozeAtMillis(picked)
}
