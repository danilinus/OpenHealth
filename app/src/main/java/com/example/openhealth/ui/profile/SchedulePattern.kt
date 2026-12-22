@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import com.example.openhealth.ui.common.DayDialog
import com.example.openhealth.ui.common.formatDate
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.Stable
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
import com.example.openhealth.domain.MeasurementSchedule
import com.example.openhealth.domain.PeriodType
import com.example.openhealth.domain.Schedule
import androidx.compose.foundation.layout.Column
import com.example.openhealth.ui.common.ActionIcons
import com.example.openhealth.ui.common.FormSection
import com.example.openhealth.ui.common.HorizontalNumberWheel
import com.example.openhealth.ui.common.SwitchLine
import com.example.openhealth.ui.common.TimeDialog
import com.example.openhealth.ui.common.formatTime
import java.time.LocalDate
import java.time.LocalTime

/**
 * Время, период, даты и напоминания графика: общая часть формы графика приёма и графика измерения.
 * Состояние держит этот класс, поля рисует [SchedulePatternFields].
 */
@Stable
class PatternState(
	times: List<LocalTime>,
	periodType: PeriodType,
	every: Int,
	weekdays: Int,
	take: Int,
	pause: Int,
	start: LocalDate,
	end: LocalDate?,
	reminders: Boolean,
	rotation: List<List<LocalTime>> = listOf(listOf(LocalTime.of(9, 0)), listOf(LocalTime.of(9, 0), LocalTime.of(21, 0))),
	byAmount: Boolean = false,
	amount: Int = 30,
) {
	/** Курс считается по количеству приёмов, а не по дням (только у графика препарата). */
	var byAmount by mutableStateOf(byAmount)
	var takeAmountText by mutableStateOf(amount.toString())

	/** Чередование: времена по дням цикла (пустой день — пауза). Используется при [PeriodType.ROTATION]. */
	var rotation by mutableStateOf(rotation)
	var times by mutableStateOf(times)
	var periodType by mutableStateOf(periodType)
	var everyN by mutableStateOf(every.toString())
	var weekdays by mutableIntStateOf(weekdays)
	var takeDays by mutableStateOf(take.toString())
	var pauseDays by mutableStateOf(pause.toString())
	var startDate by mutableStateOf(start)
	var hasEnd by mutableStateOf(end != null)
	var endDate by mutableStateOf(end ?: start.plusDays(13))
	var reminders by mutableStateOf(reminders)

	val every: Int? get() = everyN.toIntOrNull()?.takeIf { it >= 1 }
	val take: Int? get() = takeDays.toIntOrNull()?.takeIf { it >= 1 }
	val amount: java.math.BigDecimal? get() = takeAmountText.toIntOrNull()?.takeIf { it >= 1 }?.toBigDecimal()
	val pause: Int? get() = pauseDays.toIntOrNull()?.takeIf { it >= 0 }
	val end: LocalDate? get() = endDate.takeIf { hasEnd }

	/** Дней от начала до окончания, оба включительно; меньше 1 — окончание раньше начала. */
	val lengthDays: Int get() = java.time.temporal.ChronoUnit.DAYS.between(startDate, endDate).toInt() + 1

	/** Длина приёма в днях: сдвигает дату окончания. */
	fun setLength(days: Int) { endDate = startDate.plusDays(days - 1L) }

	/** Новое начало: длина приёма остаётся прежней, окончание сдвигается вместе с ним. */
	fun moveStart(date: LocalDate) {
		val days = lengthDays
		startDate = date
		if (days >= 1) setLength(days)
	}

	val periodError: Int?
		get() = when {
			periodType == PeriodType.EVERY_N_DAYS && every == null -> R.string.error_period_n
			periodType == PeriodType.WEEKDAYS && weekdays == 0 -> R.string.error_weekdays
			periodType == PeriodType.CYCLE && ((if (byAmount) amount == null else take == null) || pause == null) -> R.string.error_cycle
			periodType == PeriodType.ROTATION && rotation.none { it.isNotEmpty() } -> R.string.error_rotation
			else -> null
		}
	val endError: Boolean get() = end?.isBefore(startDate) == true
	val valid: Boolean get() = (periodType == PeriodType.ROTATION || times.isNotEmpty()) && periodError == null && !endError

	/** Значения для [com.example.openhealth.ui.common.rememberDirty]. */
	fun dirtyValues(): Array<Any?> = arrayOf(rotation, times, periodType, everyN, weekdays, takeDays, pauseDays, byAmount, takeAmountText, startDate, hasEnd, endDate, reminders)

	/** Времена графика для сохранения: у чередования — объединение времён всех дней цикла. */
	fun effectiveTimes(): List<LocalTime> =
		(if (periodType == PeriodType.ROTATION) rotation.flatten() else times).distinct().sorted()

	fun rotationOrEmpty(): List<List<LocalTime>> =
		if (periodType == PeriodType.ROTATION) rotation.map { it.distinct().sorted() } else emptyList()

	fun everyOrNull(): Int? = every.takeIf { periodType == PeriodType.EVERY_N_DAYS }
	fun weekdaysOrNull(): Int? = weekdays.takeIf { periodType == PeriodType.WEEKDAYS }
	fun amountOrNull(): java.math.BigDecimal? = amount.takeIf { periodType == PeriodType.CYCLE && byAmount }
	fun takeOrNull(): Int? = take.takeIf { periodType == PeriodType.CYCLE }
	fun pauseOrNull(): Int? = pause.takeIf { periodType == PeriodType.CYCLE }
}

@Composable
fun rememberPatternState(schedule: Schedule?): PatternState = remember {
	PatternState(
		times = schedule?.times?.sorted() ?: listOf(LocalTime.of(9, 0)),
		periodType = schedule?.periodType ?: PeriodType.DAILY,
		every = schedule?.periodN ?: 2,
		weekdays = schedule?.weekdayMask ?: 0b0011111,
		take = schedule?.takeDays ?: 21,
		pause = schedule?.pauseDays ?: 7,
		start = schedule?.startDate ?: LocalDate.now(),
		end = schedule?.endDate,
		reminders = schedule?.remindersEnabled ?: true,
		rotation = schedule?.rotation?.takeIf { it.isNotEmpty() } ?: listOf(listOf(LocalTime.of(9, 0)), listOf(LocalTime.of(9, 0), LocalTime.of(21, 0))),
		byAmount = schedule?.takeAmount != null,
		amount = schedule?.takeAmount?.toInt() ?: 30,
	)
}

@Composable
fun rememberPatternState(schedule: MeasurementSchedule?): PatternState = rememberPatternState(schedule?.asSchedule())

/** Разделы формы: время, период, даты и переключатели. [attempted] включает показ ошибок после первой попытки сохранить. */
@Composable
fun SchedulePatternFields(state: PatternState, attempted: Boolean, allowRotation: Boolean = false, amountCourse: Boolean = false) {
	var editingTime by remember { mutableStateOf<LocalTime?>(null) }
	var addingTime by remember { mutableStateOf(false) }
	// Время в чередовании: (день цикла, время) — правка; время `null` — новое время в этот день
	var rotationEdit by remember { mutableStateOf<Pair<Int, LocalTime?>?>(null) }
	if (state.periodType != PeriodType.ROTATION) FormSection(stringResource(R.string.schedule_times)) {
		FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
			state.times.forEach { time ->
				InputChip(
					selected = true,
					onClick = { editingTime = time },
					label = { Text(formatTime(time), style = MaterialTheme.typography.titleMedium) },
					trailingIcon = { Icon(Icons.Default.Close, contentDescription = null) },
				)
			}
			AssistChip(
				onClick = { addingTime = true },
				label = { Text(stringResource(R.string.schedule_time_add)) },
				leadingIcon = { Icon(ActionIcons.add, contentDescription = null) },
			)
		}
		if (attempted && state.times.isEmpty()) {
			Text(stringResource(R.string.error_times), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
		}
	}
	FormSection(stringResource(R.string.schedule_period)) {
		ChipRow {
			listOf(
				PeriodType.DAILY to R.string.period_daily,
				PeriodType.EVERY_N_DAYS to R.string.period_every_n,
				PeriodType.WEEKDAYS to R.string.period_weekdays,
				PeriodType.CYCLE to R.string.period_cycle,
				PeriodType.ROTATION to R.string.period_rotation,
			).filter { allowRotation || it.first != PeriodType.ROTATION }.forEach { (type, label) ->
				FilterChip(selected = state.periodType == type, onClick = { state.periodType = type }, label = { Text(stringResource(label)) })
			}
		}
		when (state.periodType) {
			PeriodType.DAILY -> Unit
			PeriodType.EVERY_N_DAYS -> HorizontalNumberWheel(stringResource(R.string.schedule_every_n), state.everyN, { state.everyN = it }, 2..60)
			PeriodType.WEEKDAYS -> {
				val names = stringArrayResource(R.array.weekdays_short)
				Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
					names.forEachIndexed { i, name ->
						val bit = 1 shl i
						FilterChip(
							selected = (state.weekdays and bit) != 0,
							onClick = { state.weekdays = state.weekdays xor bit },
							label = { Text(name, maxLines = 1, softWrap = false) },
							modifier = Modifier.weight(1f),
						)
					}
				}
			}
			PeriodType.ROTATION -> RotationEditor(state, onEdit = { day, time -> rotationEdit = day to time })
			PeriodType.CYCLE -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
				// Курс по дням или по количеству приёмов: во втором случае он кончается, когда принято столько, сколько задано
				if (amountCourse) {
					com.example.openhealth.ui.common.ConnectedChoice(
						options = listOf(false to stringResource(R.string.schedule_take_by_days), true to stringResource(R.string.schedule_take_by_amount)),
						selected = state.byAmount,
						onSelect = { state.byAmount = it },
						modifier = Modifier.fillMaxWidth(),
					)
				}
				if (amountCourse && state.byAmount) {
					HorizontalNumberWheel(stringResource(R.string.schedule_take_amount), state.takeAmountText, { state.takeAmountText = it }, 1..999)
				} else {
					HorizontalNumberWheel(stringResource(R.string.schedule_take_days), state.takeDays, { state.takeDays = it }, 1..365)
				}
				HorizontalNumberWheel(stringResource(R.string.schedule_pause_days), state.pauseDays, { state.pauseDays = it }, 1..365)
			}
		}
		val periodError = state.periodError
		if (attempted && periodError != null) {
			Text(stringResource(periodError), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
		}
	}
	FormSection(stringResource(R.string.sched_page_dates)) {
		// Справа от начала — окончание и под ним число дней: меняется одно, другое пересчитывается само
		Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
			DateCell(stringResource(R.string.schedule_start), state.startDate, onChange = state::moveStart, modifier = Modifier.weight(1f).fillMaxHeight())
			if (state.hasEnd) {
				Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
					DateCell(stringResource(R.string.schedule_end), state.endDate, onChange = { state.endDate = it }, modifier = Modifier.fillMaxWidth())
					LengthCell(state.lengthDays, onChange = state::setLength, modifier = Modifier.fillMaxWidth())
				}
			}
		}
		if (state.hasEnd && state.endError) {
			Text(stringResource(R.string.error_end_before_start), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
		}
		SwitchLine(title = stringResource(R.string.schedule_end_enabled), checked = state.hasEnd, onCheckedChange = { state.hasEnd = it })
		SwitchLine(title = stringResource(R.string.schedule_reminders), checked = state.reminders, onCheckedChange = { state.reminders = it })
	}

	rotationEdit?.let { (day, old) ->
		TimeDialog(
			initial = old ?: state.rotation.getOrNull(day)?.maxOrNull()?.plusHours(4)?.takeIf { t -> t.isAfter(state.rotation[day].max()) } ?: LocalTime.of(9, 0),
			onConfirm = { time ->
				state.rotation = state.rotation.mapIndexed { i, times -> if (i == day) ((times - listOfNotNull(old)) + time).distinct().sorted() else times }
				rotationEdit = null
			},
			onDismiss = { rotationEdit = null },
			onDelete = old?.let { value ->
				{
					state.rotation = state.rotation.mapIndexed { i, times -> if (i == day) times - value else times }
					rotationEdit = null
				}
			},
		)
	}
	if (addingTime) {
		val last = state.times.maxOrNull()
		TimeDialog(
			initial = last?.plusHours(4)?.takeIf { it.isAfter(last) } ?: LocalTime.of(21, 0),
			onConfirm = { time -> state.times = (state.times + time).distinct().sorted(); addingTime = false },
			onDismiss = { addingTime = false },
		)
	}
	editingTime?.let { old ->
		// Касание времени — изменить или удалить его
		TimeDialog(
			initial = old,
			onConfirm = { time -> state.times = (state.times - old + time).distinct().sorted(); editingTime = null },
			onDismiss = { editingTime = null },
			onDelete = { state.times = state.times - old; editingTime = null },
		)
	}
}

/** Редактор чередования: строка на каждый день цикла с его временами; пустой день — пауза. */
@Composable
private fun RotationEditor(state: PatternState, onEdit: (day: Int, time: LocalTime?) -> Unit) {
	Text(stringResource(R.string.rotation_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
	state.rotation.forEachIndexed { index, day ->
		Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
			Text(stringResource(R.string.rotation_day, index + 1), style = MaterialTheme.typography.titleSmall, modifier = Modifier.width(64.dp))
			FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
				day.forEach { time ->
					InputChip(
						selected = true,
						onClick = { onEdit(index, time) },
						label = { Text(formatTime(time), style = MaterialTheme.typography.titleMedium) },
						trailingIcon = { Icon(Icons.Default.Close, contentDescription = null) },
					)
				}
				AssistChip(
					onClick = { onEdit(index, null) },
					label = { Text(stringResource(if (day.isEmpty()) R.string.rotation_pause else R.string.schedule_time_add)) },
					leadingIcon = { Icon(ActionIcons.add, contentDescription = null) },
				)
			}
			if (state.rotation.size > 1) {
				androidx.compose.material3.IconButton(onClick = { state.rotation = state.rotation.filterIndexed { i, _ -> i != index } }) {
					Icon(Icons.Default.Close, contentDescription = stringResource(R.string.rotation_remove_day))
				}
			}
		}
	}
	AssistChip(
		onClick = { state.rotation = state.rotation + listOf(emptyList<LocalTime>()) },
		label = { Text(stringResource(R.string.rotation_add_day)) },
		leadingIcon = { Icon(ActionIcons.add, contentDescription = null) },
	)
}

/** Дата в половину ширины: компактнее [com.example.openhealth.ui.common.DateField], чтобы «26 апр. 2027 г.» вставала в строку. */
@Composable
private fun DateCell(label: String, value: LocalDate, onChange: (LocalDate) -> Unit, modifier: Modifier) {
	var open by remember { mutableStateOf(false) }
	val colors = MaterialTheme.colorScheme
	Surface(onClick = { open = true }, shape = MaterialTheme.shapes.large, color = colors.surfaceContainerHigh, modifier = modifier) {
		Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
			Icon(Icons.Rounded.Event, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
			Column {
				Text(label, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
				Text(formatDate(value), style = MaterialTheme.typography.bodyMedium)
			}
		}
	}
	if (open) DayDialog(value, onConfirm = { onChange(it); open = false }, onDismiss = { open = false })
}

/**
 * Длина приёма: число дней вводится прямо в карточке. Пустое поле ничего не меняет, а при уходе из него возвращается
 * нынешнее число. Касание выделяет число — новое вводится сразу поверх.
 */
@Composable
private fun LengthCell(days: Int, onChange: (Int) -> Unit, modifier: Modifier) {
	val colors = MaterialTheme.colorScheme
	val shown = if (days >= 1) days.toString() else ""
	var field by remember { mutableStateOf(TextFieldValue(shown)) }
	var focused by remember { mutableStateOf(false) }
	val focus = remember { FocusRequester() }
	val focusManager = LocalFocusManager.current
	LaunchedEffect(days, focused) {
		if (!focused && field.text != shown || focused && field.text.isNotEmpty() && field.text.toIntOrNull() != days) field = TextFieldValue(shown, TextRange(shown.length))
	}
	// Выделение — после того как касание само поставит курсор
	LaunchedEffect(focused) { if (focused) field = field.copy(selection = TextRange(0, field.text.length)) }
	Surface(shape = MaterialTheme.shapes.large, color = colors.surfaceContainerHigh, modifier = modifier) {
		Row(
			Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { focus.requestFocus() }
				.heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 8.dp),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(10.dp),
		) {
			Icon(Icons.Rounded.DateRange, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
			Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
				Box(Modifier.width(IntrinsicSize.Min).widthIn(min = 16.dp)) {
					BasicTextField(
						value = field,
						onValueChange = { next ->
							val digits = next.text.filter(Char::isDigit).trimStart('0').take(4)
							field = if (digits == next.text) next else TextFieldValue(digits, TextRange(digits.length))
							digits.toIntOrNull()?.takeIf { it != days }?.let(onChange)
						},
						singleLine = true,
						textStyle = MaterialTheme.typography.titleMedium.copy(color = colors.primary),
						cursorBrush = SolidColor(colors.primary),
						keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
						keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
						modifier = Modifier.focusRequester(focus).onFocusChanged { focused = it.isFocused },
					)
				}
				Text(pluralStringResource(R.plurals.days_word, days.coerceAtLeast(0)), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
			}
		}
	}
}
