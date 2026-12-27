@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.profile

import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineScope
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.key
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.animation.core.updateTransition
import com.example.openhealth.ui.common.TooltipIconButton
import com.example.openhealth.ui.common.RevealOut
import com.example.openhealth.ui.common.RevealIn
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import kotlinx.coroutines.delay
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layoutId
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material.icons.rounded.CalendarViewWeek
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Timelapse
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.util.lerp
import com.example.openhealth.ui.common.FormError
import com.example.openhealth.ui.common.HapticSwitch
import com.example.openhealth.ui.common.RollingValue
import com.example.openhealth.ui.theme.Motion
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.TextAutoSize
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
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
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import com.example.openhealth.ui.common.FitText
import com.example.openhealth.domain.MeasurementSchedule
import com.example.openhealth.domain.PeriodType
import com.example.openhealth.domain.Schedule
import androidx.compose.foundation.layout.Column
import com.example.openhealth.ui.common.ActionIcons
import com.example.openhealth.ui.common.ChipRow
import com.example.openhealth.ui.common.FormEdge
import com.example.openhealth.ui.common.FormSection
import com.example.openhealth.ui.common.bleed
import com.example.openhealth.ui.common.HorizontalNumberWheel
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
		private set

	/** Постоянные номера дней цикла: по ним список узнаёт карточку, когда дни сдвигаются. Идут в том же порядке, что [rotation]. */
	var rotationIds by mutableStateOf(rotation.indices.toList())
		private set
	private var nextRotationId = rotation.size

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

	fun addRotationDay() {
		rotation = rotation + listOf(emptyList())
		rotationIds = rotationIds + nextRotationId++
	}

	/** Такой же день сразу после дня [id]. */
	fun copyRotationDay(id: Int) {
		val index = rotationIds.indexOf(id)
		if (index < 0) return
		rotation = rotation.toMutableList().apply { add(index + 1, rotation[index]) }
		rotationIds = rotationIds.toMutableList().apply { add(index + 1, nextRotationId++) }
	}

	fun moveRotationDay(id: Int, to: Int) {
		val from = rotationIds.indexOf(id)
		if (from < 0 || to !in rotation.indices) return
		rotation = rotation.toMutableList().apply { add(to, removeAt(from)) }
		rotationIds = rotationIds.toMutableList().apply { add(to, removeAt(from)) }
	}

	fun removeRotationDay(id: Int) {
		val index = rotationIds.indexOf(id)
		if (index < 0 || rotation.size <= 1) return
		rotation = rotation.filterIndexed { i, _ -> i != index }
		rotationIds = rotationIds - id
	}

	/** Меняет времена дня цикла; убранный тем временем день не трогает ничего. */
	fun changeRotationDay(id: Int, change: (List<LocalTime>) -> List<LocalTime>) {
		val index = rotationIds.indexOf(id)
		if (index >= 0) rotation = rotation.mapIndexed { i, times -> if (i == index) change(times).distinct().sorted() else times }
	}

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

	/** Строка [schedulePatternItems] (считая от первой своей) с первой ошибкой; `null` — ошибок нет. */
	fun errorItem(): Int? = when {
		periodError != null -> 0
		periodType != PeriodType.ROTATION && times.isEmpty() -> 2
		// Перед сроком: выбор периода, его настройки и время, а у цикла ещё дни и кнопка «Добавить»
		endError -> if (periodType == PeriodType.ROTATION) 4 + rotation.size else 3
		else -> null
	}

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

/** Что сейчас правят в форме графика: открытое окно времени, перестановка дней и смена периода. */
@Stable
class PatternEditing internal constructor(rotating: Boolean, internal val list: LazyListState, private val scope: CoroutineScope) {
	var time by mutableStateOf<LocalTime?>(null)
	var addingTime by mutableStateOf(false)

	/** Время дня цикла: (постоянный номер дня, время); время `null` — новое время в этот день. */
	var rotation by mutableStateOf<Pair<Int, LocalTime?>?>(null)

	/** Число перестановок дней: пока идёт очередная, блоки едут на новые места. */
	internal var moves by mutableIntStateOf(0)

	/**
	 * Блоки списка анимируются, только когда дни добавляют, убирают и переставляют. В остальных случаях блок сам анимирует свою
	 * высоту, и соседи идут за ним кадр в кадр — вторая анимация поверх отставала бы.
	 */
	internal var moving by mutableStateOf(false)

	/**
	 * Дни цикла стоят отдельными строками ленивого списка. На время смены периода они переходят в блок настроек (только те, что
	 * помещаются на экран) и двигаются вместе с ним, как настройки любого другого периода.
	 */
	internal var daysInList by mutableStateOf(rotating)
		private set

	/** Высоты строки ошибки и дней внутри блока настроек: по ним список встаёт на то же место, когда забирает дни себе. */
	internal val inlineHeights = HashMap<Int, Int>()
	private var switching: Job? = null

	internal fun move(change: () -> Unit) {
		moves++
		moving = true
		change()
	}

	/** Удаление: строка гаснет, только если узнала об этом до того, как исчезла, поэтому — кадром позже. */
	internal fun moveNextFrame(change: () -> Unit) {
		move { }
		scope.launch { withFrameNanos { }; change() }
	}

	internal fun select(state: PatternState, type: PeriodType) {
		switching?.cancel()
		if (state.periodType != PeriodType.ROTATION || !daysInList) {
			state.periodType = type
		} else if (type != PeriodType.ROTATION) {
			moving = false
			daysInList = false
			// Блок настроек сначала забирает дни (на вид ничего не меняется) и только потом уезжает
			switching = scope.launch {
				repeat(2) { withFrameNanos { } }
				state.periodType = type
			}
		}
	}

	/** Дни приехали: дальше ими занимается ленивый список. */
	internal fun daysArrived() {
		if (daysInList) return
		if (list.firstVisibleItemIndex == SettingsIndex) {
			// Во время перехода успели прокрутить: находим тот же день и тот же сдвиг
			var rest = list.firstVisibleItemScrollOffset
			var index = 0
			while (rest >= (inlineHeights[index] ?: Int.MAX_VALUE)) rest -= inlineHeights.getValue(index++)
			if (index > 0) list.requestScrollToItem(SettingsIndex + index, rest)
		}
		daysInList = true
	}
}

/** Место блока настроек периода в списке формы: перед ним карточка препарата или вида записи и выбор периода. */
private const val SettingsIndex = 2

private const val MoveMs = 600L

@Composable
fun rememberPatternEditing(state: PatternState, list: LazyListState): PatternEditing {
	val scope = rememberCoroutineScope()
	val editing = remember { PatternEditing(state.periodType == PeriodType.ROTATION, list, scope) }
	LaunchedEffect(editing.moves) {
		delay(MoveMs)
		editing.moving = false
	}
	return editing
}

/** Поведение блока при правке дней цикла: новый проявляется, убранный гаснет, остальные едут на новые места. */
@Composable
private fun LazyItemScope.blockMotion(editing: PatternEditing, placed: Boolean = true): Modifier = Modifier.animateItem(
	fadeInSpec = if (editing.moving) Motion.effects() else null,
	placementSpec = if (placed && editing.moving) Motion.effects() else null,
	fadeOutSpec = if (editing.moving) Motion.exit() else null,
)

/**
 * Разделы формы графика: как часто, время, срок и уведомления. Дни своего цикла — отдельные строки списка: их бывает больше
 * сотни, и создаются только видимые. [attempted] включает показ ошибок после первой попытки сохранить.
 * Вместе с ними на экране нужен [SchedulePatternDialogs].
 */
internal fun LazyListScope.schedulePatternItems(
	state: PatternState,
	editing: PatternEditing,
	drag: RotationDrag,
	attempted: Boolean,
	allowRotation: Boolean = false,
	amountCourse: Boolean = false,
) {
	item(key = "period") {
		FormSection(stringResource(R.string.schedule_period), Modifier.formBlock()) {
			ChipRow {
				PeriodChoices.filter { allowRotation || it.type != PeriodType.ROTATION }.forEach { choice ->
					SmoothChip(selected = state.periodType == choice.type, label = stringResource(choice.label), icon = choice.icon, onClick = { editing.select(state, choice.type) })
				}
			}
		}
	}
	item(key = "settings") { PeriodSettings(state, editing, attempted, amountCourse) }
	if (state.periodType == PeriodType.ROTATION && editing.daysInList) {
		itemsIndexed(state.rotationIds, key = { _, id -> rotationKey(id) }, contentType = { _, _ -> "day" }) { index, id ->
			val dragged = drag.id == id
			RotationDay(
				state, editing, index, id,
				handle = drag.handle(id),
				lifted = dragged && drag.held,
				modifier = Modifier
					.zIndex(if (dragged) 1f else 0f)
					.then(blockMotion(editing, placed = !dragged))
					.graphicsLayer { translationY = if (dragged) drag.offset else 0f }
					.padding(horizontal = FormEdge),
			)
		}
		item(key = "add-day") { AddDayChip(state, editing, blockMotion(editing).padding(horizontal = FormEdge)) }
	}
	// У своего цикла времена заданы по дням, общего списка нет
	item(key = "times") {
		AnimatedVisibility(visible = state.periodType != PeriodType.ROTATION, enter = RevealIn, exit = RevealOut) {
			FormSection(stringResource(R.string.schedule_times), Modifier.formBlock()) {
				Column {
					TimeGrid(
						times = state.times,
						addLabel = stringResource(R.string.schedule_time_add),
						onEdit = { editing.time = it },
						onRemove = { state.times = state.times - it },
						onAdd = { editing.addingTime = true },
					)
					FormError(if (attempted && state.times.isEmpty()) stringResource(R.string.error_times) else null)
					TimePresets(state)
				}
			}
		}
	}
	item(key = "dates") {
		FormSection(
			stringResource(R.string.sched_page_dates),
			modifier = blockMotion(editing).formBlock(),
			action = {
				AnimatedVisibility(visible = state.hasEnd, enter = fadeIn(Motion.effects()), exit = fadeOut(Motion.exit())) {
					RemoveEndButton { state.hasEnd = false }
				}
			},
		) {
			Column {
				StartEndRow(
					hasEnd = state.hasEnd,
					start = { DateCell(stringResource(R.string.schedule_start), state.startDate, onChange = state::moveStart, modifier = Modifier.fillMaxSize()) },
					noEnd = { NoEndCell { state.hasEnd = true } },
					end = { DateCell(stringResource(R.string.schedule_end), state.endDate, onChange = { state.endDate = it }, modifier = Modifier.fillMaxWidth()) },
					// Меняется дата окончания или число дней — другое пересчитывается само
					length = { LengthCell(state.lengthDays, onChange = state::setLength, modifier = Modifier.fillMaxWidth()) },
				)
				FormError(if (state.hasEnd && state.endError) stringResource(R.string.error_end_before_start) else null)
				// Подсказка срока нужна, только пока окончания нет: потом его правят в самих карточках
				ChipsReveal(visible = !state.hasEnd) {
					LengthPresets.forEach { days ->
						SmoothChip(
							selected = false,
							label = "$days " + pluralStringResource(R.plurals.days_word, days),
							onClick = { state.setLength(days); state.hasEnd = true },
						)
					}
				}
			}
		}
	}
	item(key = "reminders") {
		RemindersCard(state.reminders, blockMotion(editing).formBlock()) { state.reminders = it }
	}
}

/** Поля блока формы внутри строки во всю ширину: анимация строки ничего не срезает по бокам. */
private fun Modifier.formBlock() = padding(start = FormEdge, end = FormEdge, top = 20.dp)

/** Частые сроки, в днях. */
private val LengthPresets = listOf(7, 14, 30, 90)

private val TimeSets = listOf(
	R.string.times_morning to listOf(LocalTime.of(9, 0)),
	R.string.times_morning_evening to listOf(LocalTime.of(9, 0), LocalTime.of(21, 0)),
	R.string.times_three to listOf(LocalTime.of(8, 0), LocalTime.of(14, 0), LocalTime.of(20, 0)),
)

/** Готовые наборы времени. Видны, пока времён не больше одного или выбран набор: свои несколько времён касание бы стёрло. */
@Composable
private fun TimePresets(state: PatternState) {
	ChipsReveal(visible = state.times.size <= 1 || TimeSets.any { it.second == state.times }) {
		TimeSets.forEach { (label, times) ->
			SmoothChip(selected = state.times == times, label = stringResource(label), onClick = { state.times = times })
		}
	}
}

/** Ряд чипов-подсказок под полями: раскрывается и сворачивается. Анимация идёт на всю ширину экрана, как и сам ряд. */
@Composable
private fun ChipsReveal(visible: Boolean, content: @Composable RowScope.() -> Unit) {
	AnimatedVisibility(visible = visible, enter = RevealIn, exit = RevealOut, modifier = Modifier.bleed(FormEdge)) {
		Box(Modifier.padding(start = FormEdge, end = FormEdge, top = 8.dp)) { ChipRow(content = content) }
	}
}

/** Окна времени для [schedulePatternItems]: живут вне списка, чтобы не закрыться, когда строка уйдёт с экрана. */
@Composable
fun SchedulePatternDialogs(state: PatternState, editing: PatternEditing) {
	editing.rotation?.let { (id, old) ->
		val day = state.rotation.getOrNull(state.rotationIds.indexOf(id)).orEmpty()
		TimeDialog(
			initial = old ?: day.maxOrNull()?.let { last -> last.plusHours(4).takeIf { it.isAfter(last) } } ?: LocalTime.of(9, 0),
			onConfirm = { time -> state.changeRotationDay(id) { (it - listOfNotNull(old).toSet()) + time }; editing.rotation = null },
			onDismiss = { editing.rotation = null },
			onDelete = old?.let { value -> { state.changeRotationDay(id) { it - value }; editing.rotation = null } },
		)
	}
	if (editing.addingTime) {
		val last = state.times.maxOrNull()
		TimeDialog(
			initial = last?.plusHours(4)?.takeIf { it.isAfter(last) } ?: LocalTime.of(21, 0),
			onConfirm = { time -> state.times = (state.times + time).distinct().sorted(); editing.addingTime = false },
			onDismiss = { editing.addingTime = false },
		)
	}
	editing.time?.let { old ->
		// Касание времени — изменить или удалить его
		TimeDialog(
			initial = old,
			onConfirm = { time -> state.times = (state.times - old + time).distinct().sorted(); editing.time = null },
			onDismiss = { editing.time = null },
			onDelete = { state.times = state.times - old; editing.time = null },
		)
	}
}

/** Вид периода в ряду выбора. */
private class PeriodChoice(val type: PeriodType, val label: Int, val icon: ImageVector)

private val PeriodChoices = listOf(
	PeriodChoice(PeriodType.DAILY, R.string.period_daily, Icons.Rounded.Today),
	PeriodChoice(PeriodType.EVERY_N_DAYS, R.string.period_every_n, Icons.Rounded.EventRepeat),
	PeriodChoice(PeriodType.WEEKDAYS, R.string.period_weekdays, Icons.Rounded.CalendarViewWeek),
	PeriodChoice(PeriodType.CYCLE, R.string.period_cycle, Icons.Rounded.Timelapse),
	PeriodChoice(PeriodType.ROTATION, R.string.period_rotation, Icons.Rounded.Loop),
)

/** Чип выбора в ряду [ChipRow]: цвет меняется плавно, а чип у края при касании сам въезжает в экран целиком. */
@Composable
private fun SmoothChip(selected: Boolean, label: String, onClick: () -> Unit, icon: ImageVector? = null) {
	val colors = MaterialTheme.colorScheme
	val scope = rememberCoroutineScope()
	val bring = remember { BringIntoViewRequester() }
	val container by animateColorAsState(if (selected) colors.secondaryContainer else colors.secondaryContainer.copy(alpha = 0f), Motion.effects(), label = "chip")
	FilterChip(
		selected = selected,
		onClick = { onClick(); scope.launch { bring.bringIntoView() } },
		label = { Text(label) },
		leadingIcon = icon?.let { { Icon(it, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) } },
		colors = FilterChipDefaults.filterChipColors(containerColor = container, selectedContainerColor = container),
		modifier = Modifier.bringIntoViewRequester(bring),
	)
}

/** Настройки выбранного периода под рядом чипов: при смене периода прежние уходят в сторону, новые приезжают с другой. */
@Composable
private fun PeriodSettings(state: PatternState, editing: PatternEditing, attempted: Boolean, amountCourse: Boolean) {
	val transition = updateTransition(state.periodType, label = "period")
	LaunchedEffect(transition.currentState, transition.isRunning) {
		if (!transition.isRunning && transition.currentState == PeriodType.ROTATION && transition.targetState == PeriodType.ROTATION) editing.daysArrived()
	}
	val error = state.periodError?.takeIf { attempted }?.let { stringResource(it) }
	Column {
		transition.AnimatedContent(
			transitionSpec = {
				fun place(type: PeriodType) = PeriodChoices.indexOfFirst { it.type == type }
				val sign = if (place(targetState) > place(initialState)) 1 else -1
				(slideInHorizontally(Motion.spatialFast()) { sign * it / 6 } + fadeIn(Motion.effects())) togetherWith
					(slideOutHorizontally(Motion.exit()) { -sign * it / 6 } + fadeOut(Motion.exit())) using SizeTransform { _, _ -> Motion.effects() }
			},
		) { type ->
			// Пустой блок «Ежедневно» той же ширины: меняется только высота. Поля внутри: блок едет вбок и у полей не срезается
			Box(Modifier.fillMaxWidth().padding(horizontal = FormEdge)) {
				when (type) {
					PeriodType.DAILY -> Unit
					PeriodType.EVERY_N_DAYS -> SettingsCard { HorizontalNumberWheel(stringResource(R.string.schedule_every_n), state.everyN, { state.everyN = it }, 2..60) }
					PeriodType.WEEKDAYS -> {
						val names = stringArrayResource(R.array.weekdays_short)
						Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
							names.forEachIndexed { i, name ->
								val bit = 1 shl i
								WeekdayToggle(name, (state.weekdays and bit) != 0, onChange = { state.weekdays = state.weekdays xor bit }, modifier = Modifier.weight(1f))
							}
						}
					}
					PeriodType.CYCLE -> CourseSettings(state, amountCourse)
					PeriodType.ROTATION -> RotationSettings(state, editing, error)
				}
			}
		}
		FormError(error.takeIf { state.periodType != PeriodType.ROTATION }, Modifier.padding(horizontal = FormEdge))
	}
}

/** Ошибка своего цикла, а пока блок едет — и сами дни, сколько помещается на экран: дальше их показывает ленивый список. */
@Composable
private fun RotationSettings(state: PatternState, editing: PatternEditing, error: String?) {
	val density = LocalDensity.current
	Column {
		Column(Modifier.onSizeChanged { editing.inlineHeights[0] = it.height }.padding(top = 4.dp)) {
			FormError(error, top = 4.dp)
		}
		if (!editing.daysInList) {
			val fits = remember { Snapshot.withoutReadObservation { with(density) { (editing.list.layoutInfo.viewportSize.height / MinDayHeight.toPx()).toInt() } } + 2 }
			state.rotationIds.take(fits).forEachIndexed { index, id ->
				key(id) {
					RotationDay(state, editing, index, id, handle = Modifier, lifted = false, modifier = Modifier.onSizeChanged { editing.inlineHeights[index + 1] = it.height })
				}
			}
			if (state.rotationIds.size <= fits) AddDayChip(state, editing, Modifier)
		}
	}
}

/** Самая низкая карточка дня вместе с отступом. */
private val MinDayHeight = 100.dp

@Composable
private fun RotationDay(state: PatternState, editing: PatternEditing, index: Int, id: Int, handle: Modifier, lifted: Boolean, modifier: Modifier) {
	RotationDayCard(
		number = index + 1,
		times = state.rotation.getOrNull(index).orEmpty(),
		onEdit = { time -> editing.rotation = id to time },
		onRemoveTime = { time -> state.changeRotationDay(id) { it - time } },
		onCopy = { editing.move { state.copyRotationDay(id) } },
		onRemoveDay = { editing.moveNextFrame { state.removeRotationDay(id) } }.takeIf { state.rotation.size > 1 },
		handle = handle.takeIf { state.rotation.size > 1 },
		lifted = lifted,
		modifier = modifier,
	)
}

@Composable
private fun AddDayChip(state: PatternState, editing: PatternEditing, modifier: Modifier) {
	AssistChip(
		onClick = { editing.move { state.addRotationDay() } },
		label = { Text(stringResource(R.string.rotation_add_day)) },
		leadingIcon = { Icon(ActionIcons.add, contentDescription = null, modifier = Modifier.size(AssistChipDefaults.IconSize)) },
		modifier = modifier.padding(top = 4.dp),
	)
}

/** Подложка настроек периода — та же, что у остальных карточек формы. */
@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
	Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
		Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
	}
}

/** Курс по дням или по количеству приёмов: во втором случае он кончается, когда принято столько, сколько задано. */
@Composable
private fun CourseSettings(state: PatternState, amountCourse: Boolean) {
	SettingsCard {
		if (amountCourse) {
			com.example.openhealth.ui.common.ConnectedChoice(
				options = listOf(false to stringResource(R.string.schedule_take_by_days), true to stringResource(R.string.schedule_take_by_amount)),
				selected = state.byAmount,
				onSelect = { state.byAmount = it },
				modifier = Modifier.fillMaxWidth(),
			)
		}
		Crossfade(amountCourse && state.byAmount, animationSpec = Motion.effects(), label = "course by") { byAmount ->
			if (byAmount) {
				HorizontalNumberWheel(stringResource(R.string.schedule_take_amount), state.takeAmountText, { state.takeAmountText = it }, 1..999)
			} else {
				HorizontalNumberWheel(stringResource(R.string.schedule_take_days), state.takeDays, { state.takeDays = it }, 1..365)
			}
		}
		HorizontalNumberWheel(stringResource(R.string.schedule_pause_days), state.pauseDays, { state.pauseDays = it }, 1..365)
	}
}

/** Напоминания относятся ко всему графику, поэтому стоят отдельной карточкой в конце формы. */
@Composable
private fun RemindersCard(checked: Boolean, modifier: Modifier, onChange: (Boolean) -> Unit) {
	val colors = MaterialTheme.colorScheme
	Surface(shape = MaterialTheme.shapes.large, color = colors.surfaceContainerHigh, modifier = modifier.fillMaxWidth()) {
		Row(Modifier.clickable { onChange(!checked) }.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
			Crossfade(checked, animationSpec = Motion.effects(), label = "bell") { on ->
				Icon(if (on) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff, contentDescription = null, tint = if (on) colors.primary else colors.onSurfaceVariant)
			}
			Text(stringResource(R.string.schedule_reminders), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
			HapticSwitch(checked = checked, onCheckedChange = onChange)
		}
	}
}

/** Убрать окончание: справа от заголовка «Срок», видна, только пока окончание задано. */
@Composable
private fun RemoveEndButton(onClick: () -> Unit) {
	Row(
		Modifier.clip(MaterialTheme.shapes.small).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 8.dp, vertical = 4.dp),
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.spacedBy(4.dp),
	) {
		val tint = MaterialTheme.colorScheme.onSurfaceVariant
		Text(stringResource(R.string.schedule_end_remove), style = MaterialTheme.typography.labelLarge, color = tint, maxLines = 1)
		Icon(Icons.Rounded.Close, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
	}
}

/** Место окончания, пока его нет: касание задаёт дату. */
@Composable
private fun NoEndCell(onClick: () -> Unit) {
	val colors = MaterialTheme.colorScheme
	Surface(onClick = onClick, shape = MaterialTheme.shapes.large, color = Color.Transparent, border = BorderStroke(1.dp, colors.outlineVariant), modifier = Modifier.fillMaxSize()) {
		Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
			Icon(ActionIcons.add, contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp))
			Column {
				Text(stringResource(R.string.schedule_end), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
				FitText(stringResource(R.string.schedule_end_none), style = MaterialTheme.typography.bodyMedium)
			}
		}
	}
}

/**
 * Слева начало, справа окончание. Пока окончания нет, справа одна плитка [noEnd]; когда его задают, она делится на дату
 * [end] и число дней [length], которое выезжает из-под даты. Начало растёт вместе с правой колонкой.
 */
@Composable
private fun StartEndRow(hasEnd: Boolean, start: @Composable () -> Unit, noEnd: @Composable () -> Unit, end: @Composable () -> Unit, length: @Composable () -> Unit) {
	val progress = animateFloatAsState(if (hasEnd) 1f else 0f, Motion.effects(), label = "end date")
	val endShown by remember { derivedStateOf { progress.value > 0f } }
	val noEndShown by remember { derivedStateOf { progress.value < 1f } }
	Layout(
		content = {
			Box(Modifier.layoutId("start")) { start() }
			// Порядок — и слои: число дней под датой, пустая плитка под ними, чтобы касания доставались видимому
			if (!hasEnd || noEndShown) Box(Modifier.layoutId("none")) { noEnd() }
			if (hasEnd || endShown) {
				Box(Modifier.layoutId("length")) { length() }
				Box(Modifier.layoutId("end")) { end() }
			}
		},
		modifier = Modifier.fillMaxWidth(),
	) { measurables, constraints ->
		fun part(id: String) = measurables.firstOrNull { it.layoutId == id }
		val k = progress.value.coerceIn(0f, 1f)
		val gap = 12.dp.roundToPx()
		val rowGap = 8.dp.roundToPx()
		val half = (constraints.maxWidth - gap) / 2
		val first = part("start")!!
		val none = part("none")
		val alone = maxOf(first.minIntrinsicHeight(half), none?.minIntrinsicHeight(half) ?: 0)
		val endPlaceable = part("end")?.measure(Constraints.fixedWidth(half))
		val lengthPlaceable = part("length")?.measure(Constraints.fixedWidth(half))
		val split = if (endPlaceable == null || lengthPlaceable == null) alone else endPlaceable.height + rowGap + lengthPlaceable.height
		val height = lerp(alone, maxOf(alone, split), k)
		val startPlaceable = first.measure(Constraints.fixed(half, height))
		val nonePlaceable = none?.measure(Constraints.fixed(half, alone))
		val right = half + gap
		layout(constraints.maxWidth, height) {
			startPlaceable.place(0, 0)
			nonePlaceable?.placeWithLayer(right, 0) { alpha = 1f - k }
			if (endPlaceable != null) {
				lengthPlaceable?.placeWithLayer(right, lerp(0, endPlaceable.height + rowGap, k)) { alpha = k }
				endPlaceable.placeWithLayer(right, 0) { alpha = k }
			}
		}
	}
}

/** День недели в ряду из семи: вид чипа, но без его боковых отступов — на узком экране они не оставляли места подписи. */
@Composable
private fun WeekdayToggle(name: String, checked: Boolean, onChange: () -> Unit, modifier: Modifier) {
	val colors = MaterialTheme.colorScheme
	val container by animateColorAsState(if (checked) colors.secondaryContainer else colors.secondaryContainer.copy(alpha = 0f), Motion.effects(), label = "weekday")
	val border by animateColorAsState(if (checked) colors.outlineVariant.copy(alpha = 0f) else colors.outlineVariant, Motion.effects(), label = "weekday border")
	Surface(
		checked = checked,
		onCheckedChange = { onChange() },
		shape = MaterialTheme.shapes.small,
		color = container,
		contentColor = if (checked) colors.onSecondaryContainer else colors.onSurfaceVariant,
		border = BorderStroke(1.dp, border),
		modifier = modifier.semantics { role = Role.Checkbox },
	) {
		Box(Modifier.fillMaxWidth().heightIn(min = 36.dp), contentAlignment = Alignment.Center) {
			FitText(name, style = MaterialTheme.typography.labelLarge)
		}
	}
}

/** День своего цикла на отдельной карточке; день без времени — пауза. За ручку [handle] день переносят на другое место. */
@Composable
private fun RotationDayCard(
	number: Int,
	times: List<LocalTime>,
	onEdit: (LocalTime?) -> Unit,
	onRemoveTime: (LocalTime) -> Unit,
	onCopy: () -> Unit,
	onRemoveDay: (() -> Unit)?,
	handle: Modifier?,
	lifted: Boolean,
	modifier: Modifier,
) {
	val colors = MaterialTheme.colorScheme
	val color by animateColorAsState(if (lifted) colors.surfaceContainerHighest else colors.surfaceContainerHigh, Motion.effects(), label = "day card")
	val elevation by animateDpAsState(if (lifted) 6.dp else 0.dp, Motion.effects(), label = "day lift")
	Box(modifier.fillMaxWidth().padding(top = 8.dp)) {
		Surface(shape = MaterialTheme.shapes.large, color = color, shadowElevation = elevation, modifier = Modifier.fillMaxWidth()) {
			Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 12.dp)) {
				CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
					Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
						if (handle != null) {
							Icon(
								ActionIcons.dragHandle,
								contentDescription = stringResource(R.string.tab_drag_handle),
								tint = colors.onSurfaceVariant,
								modifier = handle.size(40.dp).padding(start = 0.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
							)
						}
						RollingValue(number, isUp = { old, new -> new > old }) {
							Text(stringResource(R.string.rotation_day, it), style = MaterialTheme.typography.titleSmallEmphasized)
						}
						// Пустой день — пауза: подпись рядом с номером, а кнопка всегда добавляет время
						AnimatedVisibility(visible = times.isEmpty(), enter = fadeIn(Motion.effects()), exit = fadeOut(Motion.exit())) {
							Text(
								stringResource(R.string.rotation_pause),
								style = MaterialTheme.typography.labelMedium,
								color = colors.onSurfaceVariant,
								modifier = Modifier.padding(start = 8.dp),
							)
						}
						Spacer(Modifier.weight(1f))
						TooltipIconButton(stringResource(R.string.rotation_copy_day), ActionIcons.copy, onCopy, Modifier.size(40.dp).padding(2.dp), above = true, tint = colors.onSurfaceVariant)
						if (onRemoveDay != null) {
							TooltipIconButton(stringResource(R.string.rotation_remove_day), ActionIcons.close, onRemoveDay, Modifier.size(40.dp).padding(2.dp), above = true, tint = colors.onSurfaceVariant)
						}
					}
				}
				TimeGrid(times, addLabel = stringResource(R.string.schedule_time_add), onEdit = { onEdit(it) }, onRemove = onRemoveTime, onAdd = { onEdit(null) })
			}
		}
	}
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
				// Дата в одну строку: с крупным шрифтом — мельче, а не с переносом года
				RollingValue(value, isUp = { old, new -> new > old }) { date ->
					Text(formatDate(date), style = MaterialTheme.typography.bodyMedium, maxLines = 1, softWrap = false, autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = MaterialTheme.typography.bodyMedium.fontSize))
				}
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
			Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
				// Ширина — по числу и ещё место под курсор: без него поле прокручивается и срезает первую цифру
				val style = MaterialTheme.typography.titleMedium.copy(color = colors.primary)
				val digits = rememberTextMeasurer().measure(field.text.ifEmpty { "0" }, style, maxLines = 1).size.width
				Box(Modifier.width(with(LocalDensity.current) { digits.toDp() } + 4.dp)) {
					BasicTextField(
						value = field,
						onValueChange = { next ->
							val digits = next.text.filter(Char::isDigit).trimStart('0').take(4)
							field = if (digits == next.text) next else TextFieldValue(digits, TextRange(digits.length))
							digits.toIntOrNull()?.takeIf { it != days }?.let(onChange)
						},
						singleLine = true,
						textStyle = style,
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
