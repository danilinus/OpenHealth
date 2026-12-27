@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.profile

import com.example.openhealth.ui.common.localFormat
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import com.example.openhealth.R
import com.example.openhealth.domain.Symptoms
import com.example.openhealth.ui.common.symptomCategoryColor
import com.example.openhealth.ui.common.symptomIcon
import com.example.openhealth.ui.common.MonthTitleBar
import com.example.openhealth.ui.common.WeekdayHeader
import com.example.openhealth.ui.common.monthsBetween
import com.example.openhealth.ui.common.pageMonth
import com.example.openhealth.ui.common.rememberHaptics
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

/** Сколько дней назад и вперёд от сегодняшнего можно листать календарь «Дневника». */
private const val DAYS_BACK = 1100L
private const val DAYS_FORWARD = 180L


/** Сколько значков симптомов помещается под числом. */
private const val MAX_MARKS = 3

/** На сколько шагов дробится раскрытие для перерисовки клеток. */
private const val CELL_STEPS = 6

private val LocalFlowDays = compositionLocalOf<Set<LocalDate>> { emptySet() }
private val LocalReserveMarks = compositionLocalOf { true }

private fun LocalDate.monday(): LocalDate = with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

/**
 * Календарь «Дневника»: под датой — неделя, листается свайпом влево и вправо. Тянуть ручку под календарём вниз (или нажать
 * стрелку) — неделя плавно разворачивается в месяц, который тоже листается свайпом; вверх — сворачивается обратно.
 * Высота меняется непрерывно: строки недель сжимаются вокруг недели выбранного дня, числа остаются прежнего размера.
 * Для женского профиля под числом — мелкий номер дня цикла ([cycleDay]). Под числом — значки отмеченных за день симптомов
 * ([marks], не больше трёх). В месяце строки чуть ниже, чем в неделе; число и круг те же, значки немного мельче.
 */
@Composable
internal fun DateStrip(
	selected: LocalDate,
	today: LocalDate,
	onSelect: (LocalDate) -> Unit,
	cycleDay: ((LocalDate) -> Int?)? = null,
	marks: Map<LocalDate, List<String>> = emptyMap(),
	/** Дни месячных: у них номер дня цикла розовый. */
	flowDays: Set<LocalDate> = emptySet(),
) {
	val haptics = rememberHaptics()
	val scope = rememberCoroutineScope()
	val density = LocalDensity.current
	// Место под значки симптомов занимают только календари, где за последние два месяца что-то отмечали: иначе строки плотнее
	val hasMarks = marks.keys.any { it.isAfter(today.minusDays(60)) }
	val rowHeight = if (hasMarks) 56.dp else 46.dp
	// Строка месяца: число и круг те же, что в неделе, ниже неделю она делается только на пару точек
	val compact = if (hasMarks) 48.dp else 40.dp
	// 0 — неделя, 1 — месяц целиком; между ними — тянется ручкой или анимируется
	var progress by remember { mutableFloatStateOf(0f) }
	var animation by remember { mutableStateOf<Job?>(null) }
	// Счётчик «вернуть календарь к выбранному дню»: нужен, когда выбранный день не изменился (кнопка «Сегодня»)
	var jump by remember { mutableIntStateOf(0) }
	var todayInView by remember { mutableStateOf(true) }

	fun animateTo(target: Float) {
		animation?.cancel()
		animation = scope.launch {
			animate(progress, target, animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)) { value, _ -> progress = value }
		}
	}

	val title = selected.format(localFormat("EEEE, d MMMM", "EEEEdMMMM"))
		.replaceFirstChar { it.titlecase(Locale.getDefault()) }
	Column(Modifier.fillMaxWidth()) {
		Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp).height(44.dp), verticalAlignment = Alignment.CenterVertically) {
			Text(title, style = MaterialTheme.typography.titleMediumEmphasized, modifier = Modifier.weight(1f))
			if (selected != today || !todayInView) {
				TextButton(
					onClick = { haptics.tick(); onSelect(today); jump++ },
					shapes = ButtonDefaults.shapes(),
				) { Text(stringResource(R.string.day_today)) }
			}
			IconButton(onClick = { haptics.tick(); animateTo(if (progress > 0.5f) 0f else 1f) }) {
				Icon(
					if (progress > 0.5f) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
					contentDescription = stringResource(if (progress > 0.5f) R.string.day_calendar_collapse else R.string.day_calendar_expand),
				)
			}
		}
		WeekdayHeader(Modifier.padding(horizontal = 12.dp), spacing = 0.dp)
		CompositionLocalProvider(LocalFlowDays provides flowDays, LocalReserveMarks provides hasMarks) { Box(Modifier.fillMaxWidth()) {
			if (progress > 0f) {
				MonthMode(selected, today, cycleDay, marks, rowHeight, compact, progress, jump, onSelect, onTodayInView = { todayInView = it })
			} else {
				WeekMode(selected, today, cycleDay, marks, rowHeight, jump, onSelect, onTodayInView = { todayInView = it })
			}
		} }
		// Ручка: тянуть вниз — месяц, вверх — неделя; после отпускания календарь доезжает до ближайшего состояния
		val rangePx = with(density) { (compact * 5).toPx() }
		Box(
			Modifier
				.fillMaxWidth()
				.height(24.dp)
				.draggable(
					orientation = Orientation.Vertical,
					state = rememberDraggableState { delta ->
						animation?.cancel()
						progress = (progress + delta / rangePx).coerceIn(0f, 1f)
					},
					onDragStopped = { velocity ->
						animateTo(
							when {
								velocity > 700f -> 1f
								velocity < -700f -> 0f
								progress > 0.5f -> 1f
								else -> 0f
							},
						)
					},
				),
			contentAlignment = Alignment.Center,
		) {
			Box(Modifier.width(40.dp).height(4.dp).clip(CircleShape).background(MaterialTheme.colorScheme.outlineVariant))
		}
	}
}

/** Неделя: страницы-недели листаются свайпом; выбор дня подтягивает страницу выбранного дня. */
@Composable
private fun WeekMode(
	selected: LocalDate,
	today: LocalDate,
	cycleDay: ((LocalDate) -> Int?)?,
	marks: Map<LocalDate, List<String>>,
	rowHeight: Dp,
	jump: Int,
	onSelect: (LocalDate) -> Unit,
	onTodayInView: (Boolean) -> Unit,
) {
	val firstWeek = remember(today) { today.minusDays(DAYS_BACK).monday() }
	val count = remember(today) { ChronoUnit.WEEKS.between(firstWeek, today.plusDays(DAYS_FORWARD).monday()).toInt() + 1 }
	fun indexOf(date: LocalDate) = ChronoUnit.WEEKS.between(firstWeek, date.monday()).toInt().coerceIn(0, count - 1)
	val pager = rememberPagerState(initialPage = indexOf(selected)) { count }
	LaunchedEffect(selected, jump) {
		val index = indexOf(selected)
		if (pager.currentPage != index) pager.animateScrollToPage(index)
	}
	LaunchedEffect(pager.currentPage) { onTodayInView(pager.currentPage == indexOf(today)) }
	// Отступ — внутри страницы: пока страницы едут, они обрезаются у края экрана, а не у внутреннего отступа
	HorizontalPager(pager, Modifier.fillMaxWidth().height(rowHeight)) { page ->
		val start = firstWeek.plusWeeks(page.toLong())
		Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
			(0..6).forEach { d ->
				val date = start.plusDays(d.toLong())
				DayCell(date, date == selected, date == today, date.isAfter(today), cycleDay, marks[date].orEmpty(), rowHeight, 0f, onClick = { onSelect(date) }, modifier = Modifier.weight(1f))
			}
		}
	}
}

/**
 * Месяц: страницы-месяцы листаются свайпом. [progress] от 0 до 1 — раскрытие: строки, кроме недели выбранного дня,
 * сжимаются по высоте, бледнеют и уменьшаются вместе с числами.
 */
@Composable
private fun MonthMode(
	selected: LocalDate,
	today: LocalDate,
	cycleDay: ((LocalDate) -> Int?)?,
	marks: Map<LocalDate, List<String>>,
	rowHeight: Dp,
	compact: Dp,
	progress: Float,
	jump: Int,
	onSelect: (LocalDate) -> Unit,
	onTodayInView: (Boolean) -> Unit,
) {
	val firstMonth = remember(today) { YearMonth.from(today.minusDays(DAYS_BACK)) }
	val lastMonth = remember(today) { YearMonth.from(today.plusDays(DAYS_FORWARD)) }
	val count = monthsBetween(firstMonth, lastMonth) + 1
	fun indexOf(date: LocalDate) = monthsBetween(firstMonth, YearMonth.from(date)).coerceIn(0, count - 1)
	val pager = rememberPagerState(initialPage = indexOf(selected)) { count }
	LaunchedEffect(selected, jump) {
		val index = indexOf(selected)
		if (pager.currentPage != index) pager.animateScrollToPage(index)
	}
	val current = pageMonth(firstMonth, pager.currentPage)
	LaunchedEffect(current) { onTodayInView(current == YearMonth.from(today)) }
	// Число недель текущего месяца (4–6) меняется плавно: высота календаря не прыгает при листании
	val rows by animateFloatAsState(rowsOf(current).toFloat(), label = "month rows")
	val titleHeight = 40.dp * progress
	Column {
		Box(Modifier.fillMaxWidth().height(titleHeight).clipToBounds().graphicsLayer { alpha = progress }) {
			MonthTitleBar(pager, firstMonth, Modifier.requiredHeight(40.dp))
		}
		HorizontalPager(
			pager,
			Modifier.fillMaxWidth().height(lerp(rowHeight, compact, progress) + compact * ((rows - 1f) * progress)),
			verticalAlignment = Alignment.Top,
		) { page ->
			val month = pageMonth(firstMonth, page)
			val anchor = if (YearMonth.from(selected) == month) rowOf(selected) else 0
			MonthPage(month, anchor, progress, selected, today, cycleDay, marks, rowHeight, compact, onSelect)
		}
	}
}

/** Число недель (строк) в сетке месяца. */
private fun rowsOf(month: YearMonth): Int = ceil(((month.atDay(1).dayOfWeek.value - 1) + month.lengthOfMonth()) / 7f).toInt()

/** Строка сетки месяца, в которой лежит [date]. */
private fun rowOf(date: LocalDate): Int = ((date.withDayOfMonth(1).dayOfWeek.value - 1) + date.dayOfMonth - 1) / 7

@Composable
private fun MonthPage(
	month: YearMonth,
	anchorRow: Int,
	progress: Float,
	selected: LocalDate,
	today: LocalDate,
	cycleDay: ((LocalDate) -> Int?)?,
	marks: Map<LocalDate, List<String>>,
	rowHeight: Dp,
	compact: Dp,
	onSelect: (LocalDate) -> Unit,
) {
	// Клетки перерисовываются шагами: пересобирать 35 клеток со значками каждый кадр раскрытия слишком дорого.
	// Высота строк при этом меняется плавно, клетки лишь подстраивают размер числа.
	val cellProgress = (progress * CELL_STEPS).roundToInt() / CELL_STEPS.toFloat()
	val cellHeight = lerp(rowHeight, compact, cellProgress)
	val rowCellHeight = lerp(rowHeight, compact, progress)
	val firstOfGrid = month.atDay(1).minusDays((month.atDay(1).dayOfWeek.value - 1).toLong())
	Column(Modifier.padding(horizontal = 12.dp)) {
		(0 until rowsOf(month)).forEach { r ->
			val anchored = r == anchorRow
			// Строки сжимаются по высоте и бледнеют; ширина колонок и размер чисел не меняются, ничего не обрезается
			Box(
				Modifier
					.fillMaxWidth()
					.height(if (anchored) rowCellHeight else compact * progress),
				contentAlignment = Alignment.Center,
			) {
				Row(
					Modifier
						.fillMaxWidth()
						.requiredHeight(rowCellHeight)
						.graphicsLayer { alpha = if (anchored) 1f else progress },
				) {
					(0..6).forEach { c ->
						val date = firstOfGrid.plusDays((r * 7 + c).toLong())
						// Дни соседних месяцев — тусклые: сетка получается полной, а нажатие переносит на нужный месяц
						val inMonth = date.month == month.month
						Box(Modifier.weight(1f).fillMaxHeight().graphicsLayer { alpha = if (inMonth) 1f else 0.15f }) {
							DayCell(date, date == selected, date == today, date.isAfter(today), cycleDay, marks[date].orEmpty(), cellHeight, cellProgress, onClick = { onSelect(date) }, modifier = Modifier)
						}
					}
				}
			}
		}
	}
}

/**
 * Клетка дня: число в круге (выбранный — заливка, сегодняшний — обводка), под ним значки симптомов дня и, для женского
 * профиля, номер дня цикла маленьким числом у числа (будущие дни полупрозрачные). [squeeze] от 0 (неделя) до 1 (месяц): значки мельчают, число не меняется.
 */
@Composable
private fun DayCell(
	date: LocalDate,
	isSelected: Boolean,
	isToday: Boolean,
	isFuture: Boolean,
	cycleDay: ((LocalDate) -> Int?)?,
	marks: List<String>,
	cellHeight: Dp,
	squeeze: Float,
	onClick: () -> Unit,
	modifier: Modifier,
) {
	val colors = MaterialTheme.colorScheme
	val circle = 32.dp
	val markSize = lerp(12.dp, 8.dp, squeeze)
	val flowDays = LocalFlowDays.current
	val reserveMarks = LocalReserveMarks.current
	Column(
		modifier
			.fillMaxWidth()
			.fillMaxHeight()
			.clip(MaterialTheme.shapes.large)
			.clickable(onClick = onClick),
		horizontalAlignment = Alignment.CenterHorizontally,
		verticalArrangement = Arrangement.Center,
	) {
		// Сверху запас под номер дня цикла, который стоит чуть выше числа
		Box(Modifier.padding(top = 3.dp).size(circle)) {
			Box(
				Modifier
					.fillMaxSize()
					.clip(CircleShape)
					.background(if (isSelected) colors.primary else colors.surface.copy(alpha = 0f))
					.then(if (isToday && !isSelected) Modifier.border(2.dp, colors.primary, CircleShape) else Modifier),
				contentAlignment = Alignment.Center,
			) {
				Text(
					date.dayOfMonth.toString(),
					style = MaterialTheme.typography.titleMedium,
					fontSize = 16.sp,
					color = when {
						isSelected -> colors.onPrimary
						isFuture -> colors.onSurfaceVariant
						else -> colors.onSurface
					},
					textAlign = TextAlign.Center,
				)
			}
			// День цикла — маленьким числом у верхнего края числа, как степень; в дни месячных красное. У выбранного дня число
			// стоит на своей плашке с ободком цвета фона: белое на цвете круга, а в дни месячных — белое на красном
			val cycleNumber = cycleDay?.invoke(date)
			if (cycleNumber != null) {
				val flow = date in flowDays
				val badge = when {
					isSelected && flow -> colors.error
					isSelected -> colors.primary
					else -> Color.Transparent
				}
				val numberColor = when {
					isSelected && flow -> colors.onError
					isSelected -> colors.onPrimary
					flow -> colors.error
					else -> colors.onSurfaceVariant
				}
				Text(
					cycleNumber.toString(),
					fontSize = 9.sp,
					lineHeight = 10.sp,
					style = androidx.compose.ui.text.TextStyle(lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center, androidx.compose.ui.text.style.LineHeightStyle.Trim.Both)),
					fontWeight = if (flow) FontWeight.Bold else FontWeight.Normal,
					color = numberColor.copy(alpha = if (isFuture && !isSelected) 0.45f else 1f),
					maxLines = 1,
					softWrap = false,
					modifier = Modifier
						.align(Alignment.TopStart)
						.offset(x = if (isSelected) circle - 10.dp else circle - 4.dp, y = (-1).dp)
						.then(if (isSelected) Modifier.border(1.5.dp, colors.surface, CircleShape).background(badge, CircleShape).padding(horizontal = 3.dp, vertical = 2.dp) else Modifier),
				)
			}
		}
		// Место под значки занято всегда: высота клеток не прыгает от того, что у дня есть отметки
		if (reserveMarks) Row(Modifier.height(markSize + 2.dp).padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(1.dp), verticalAlignment = Alignment.CenterVertically) {
			marks.take(MAX_MARKS).forEach { key ->
				val category = Symptoms.find(key)?.category
				Icon(symptomIcon(key), contentDescription = null, tint = if (category != null) symptomCategoryColor(category) else colors.onSurfaceVariant, modifier = Modifier.size(markSize))
			}
		}
	}
}
