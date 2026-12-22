@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalCoroutinesApi::class)

package com.example.openhealth.ui.summary

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MotionScheme
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import com.example.openhealth.ui.common.TimelineEntry
import com.example.openhealth.ui.common.timelineDays
import com.example.openhealth.ui.profile.recordIcon
import kotlinx.coroutines.launch
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.pager.HorizontalPager
import com.example.openhealth.ui.common.MonthTitleBar
import com.example.openhealth.ui.common.WeekdayHeader
import com.example.openhealth.ui.common.monthCells
import com.example.openhealth.ui.common.pageMonth
import com.example.openhealth.ui.common.rememberMonthPagerState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import com.example.openhealth.ui.common.DoseMark
import com.example.openhealth.ui.common.DoseStatusSelector
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.example.openhealth.R
import com.example.openhealth.data.HealthRepository
import com.example.openhealth.domain.DayCount
import com.example.openhealth.domain.DayMark
import com.example.openhealth.domain.SlotDose
import com.example.openhealth.domain.UnusualDoses
import com.example.openhealth.domain.DoseActions
import com.example.openhealth.domain.DoseEvent
import com.example.openhealth.domain.DoseStatus
import com.example.openhealth.ui.common.TimeDialog
import java.time.LocalTime
import com.example.openhealth.domain.MedicationOverview
import com.example.openhealth.domain.Medication
import com.example.openhealth.domain.PeriodOverview
import com.example.openhealth.domain.PlannedDose
import com.example.openhealth.domain.RecordEntry
import com.example.openhealth.domain.RecordType
import com.example.openhealth.ui.common.MenuAction
import com.example.openhealth.ui.common.RowActions
import com.example.openhealth.ui.common.TooltipIconButton
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import com.example.openhealth.domain.Schedule
import com.example.openhealth.ui.common.formatAmount
import com.example.openhealth.ui.common.formatDate
import com.example.openhealth.ui.profile.doseUnitRes
import com.example.openhealth.ui.common.formatTime
import com.example.openhealth.ui.common.startOfDayMillis
import com.example.openhealth.ui.common.toLocalDateTime
import com.example.openhealth.ui.profile.recordDetail
import com.example.openhealth.ui.profile.formatRecordValues
import com.example.openhealth.ui.theme.SuccessGreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

/** Что показывает календарь: препарат (приёмы по графикам) или измерение (записи и графики измерений). */
sealed interface CalendarTarget {
	data class OfMedication(val medication: Medication) : CalendarTarget
	data class OfMeasurement(val type: RecordType) : CalendarTarget
}

/** Данные месяца: сводка по дням, плановые приёмы (для препарата) и записи (для измерения). */
/** [manual] — разовые приёмы препарата вне графика (отметки «выпил» без графика). */
private class MonthData(
	val overview: MedicationOverview,
	val doses: List<PlannedDose>,
	val records: List<RecordEntry>,
	val manual: List<DoseEvent> = emptyList(),
	/** Отметки приёмов по графику: график и плановый момент → отметка (доза, время, заметка). */
	val marks: Map<Pair<String, LocalDateTime>, DoseEvent> = emptyMap(),
	/** Графики препарата: доза и её единица, если в отметке их нет. */
	val schedules: Map<String, Schedule> = emptyMap(),
)

/** За сколько месяцев назад можно листать календарь. */
private const val HISTORY_MONTHS = 36L

private fun CalendarTarget.id(): String = when (this) {
	is CalendarTarget.OfMedication -> medication.id
	is CalendarTarget.OfMeasurement -> type.id
}

/** Поток данных месяца [month] для препарата или измерения. */
private fun monthFlow(repository: HealthRepository, target: CalendarTarget, month: YearMonth): Flow<MonthData> {
	val id = target.id()
	val from = month.atDay(1)
	val to = month.atEndOfMonth()
	val fromMillis = from.startOfDayMillis()
	val toMillis = to.plusDays(1).startOfDayMillis()
	return when (target) {
		is CalendarTarget.OfMedication -> combine(
			repository.observeDoseEvents(fromMillis, toMillis),
			repository.observeSchedules(),
			repository.observeNightThreshold(),
		) { events, schedules, threshold -> Triple(events, schedules, threshold) }.mapLatest { (events, schedules, threshold) ->
			val unscheduled = DoseActions.unscheduledTaken(events, schedules)
			val doses = repository.plannedDoses(from, to).filter { it.medicationId == id }
			val planOverview = PeriodOverview.medications(doses, from, to, LocalDateTime.now(), threshold).firstOrNull()
				?: MedicationOverview(id, generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }.map { it to DayMark.NONE }.toList(), 0, 0, 0)
			val manual = unscheduled.filter { it.medicationId == id }
			val overview = PeriodOverview.withManual(planOverview, id, from, to, manual.map { it.takenAt.toLocalDateTime() })!!
			val marks = events.mapNotNull { e -> e.scheduleId?.let { s -> e.plannedAt?.let { (s to it.toLocalDateTime()) to e } } }.toMap()
			MonthData(overview, doses, emptyList(), manual, marks, schedules.filter { it.medicationId == id }.associateBy { it.id })
		}
		is CalendarTarget.OfMeasurement -> combine(
			repository.observeRecords(id, fromMillis, toMillis),
			repository.observeMeasurementSchedules(id),
			repository.observeNightThreshold(),
		) { records, schedules, threshold -> Triple(records, schedules, threshold) }.mapLatest { (records, schedules, threshold) ->
			val overview = PeriodOverview.measurement(id, schedules, records.map { it.recordedAt.toLocalDateTime() }, from, to, LocalDateTime.now(), threshold)
			MonthData(overview, emptyList(), records)
		}
	}.flowOn(Dispatchers.Default)
}

/**
 * Подробный календарь препарата или измерения: месяцы листаются свайпом влево и вправо (или стрелками). В клетке дня —
 * отметка, а если приёмов в день несколько, над маленькой галочкой число «выполнено/всего». Касание дня открывает его
 * подробности (приёмы с отметками или записи); «Быстрая отметка» превращает касание в отметку всего дня — так прошлые
 * дни переносятся с бумажного листка.
 */
@Composable
fun ItemCalendarSheet(
	repository: HealthRepository,
	target: CalendarTarget,
	/** Подсказки («Отметка удалена» — «Отменить») показываются поверх листа, сверху. */
	snackbar: SnackbarHostState,
	onDismiss: () -> Unit,
	onSetDayTaken: (medicationId: String, day: LocalDate, taken: Boolean) -> Unit,
	onSetSlotMark: (medicationId: String, scheduleId: String, moment: LocalDateTime, mark: DoseMark) -> Unit,
	onAddRecord: (type: RecordType, day: LocalDate) -> Unit,
	onAddManualDose: (medicationId: String, day: LocalDate, time: LocalTime) -> Unit,
	onDeleteManualDose: (DoseEvent) -> Unit,
	onEditManualDose: (DoseEvent) -> Unit,
	/** Правка приёма по графику: доза, время, заметка. */
	onEditSlot: (medicationId: String, scheduleId: String, moment: LocalDateTime) -> Unit,
	onEditRecord: (RecordEntry) -> Unit,
	onDeleteRecord: (RecordEntry) -> Unit,
) {
	val id = target.id()
	val title = when (target) {
		is CalendarTarget.OfMedication -> target.medication.name
		is CalendarTarget.OfMeasurement -> target.type.name
	}
	val today = LocalDate.now()
	val first = YearMonth.from(today).minusMonths(HISTORY_MONTHS)
	val pager = rememberMonthPagerState(YearMonth.from(today), first, YearMonth.from(today))
	var selected by remember { mutableStateOf<LocalDate?>(null) }
	var quick by rememberSaveable { mutableStateOf(false) }
	var tab by rememberSaveable { mutableIntStateOf(0) }
	val historyState = rememberLazyListState()
	val scope = rememberCoroutineScope()
	// Подробности выбранного дня читаются по его месяцу, даже если страница уже перелистана
	val detailMonth = selected?.let { YearMonth.from(it) }
	val detail by remember(repository, id, detailMonth) { detailMonth?.let { monthFlow(repository, target, it) } ?: flowOf(null) }.collectAsState(initial = null)

	// Высота вкладки «Календарь» (в пикселях): «Список» занимает ровно столько же и прокручивается внутри,
	// поэтому переключение вкладок не меняет высоту окна
	var calendarHeight by remember { mutableIntStateOf(0) }
	val density = LocalDensity.current
	val appMotion = MaterialTheme.motionScheme
	// Лист высокий, почти во весь экран: выразительная пружина при открытии забрасывает его выше итогового места,
	// и он заметно оседает обратно. Для самого листа — стандартная схема движения без отскока, содержимому — общая.
	MaterialTheme(motionScheme = MotionScheme.standard()) {
	ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
	MaterialTheme(motionScheme = appMotion) {
		Box {
		Column(
			Modifier.navigationBarsPadding().padding(bottom = 16.dp).verticalScroll(rememberScrollState()),
			verticalArrangement = Arrangement.spacedBy(12.dp),
		) {
			// Боковой отступ — у каждого блока отдельно, а страницы месяцев идут на всю ширину листа и обрезаются у его края
			val side = Modifier.padding(horizontal = 20.dp)
			Text(title, style = MaterialTheme.typography.headlineSmall, modifier = side)
			PrimaryTabRow(selectedTabIndex = tab, containerColor = Color.Transparent) {
				Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text(stringResource(R.string.calendar_tab_calendar)) })
				// Повторное нажатие на «Список» возвращает его в начало
				Tab(selected = tab == 1, onClick = { if (tab == 1) scope.launch { historyState.animateScrollToItem(0) } else tab = 1 }, text = { Text(stringResource(R.string.calendar_tab_list)) })
			}
			AnimatedContent(
				targetState = tab,
				transitionSpec = {
					val dir = if (targetState > initialState) 1 else -1
					(fadeIn(tween(220, delayMillis = 90)) + slideInHorizontally(tween(320)) { it / 6 * dir })
						.togetherWith(fadeOut(tween(90)) + slideOutHorizontally(tween(320)) { -it / 6 * dir })
						.using(SizeTransform(clip = false))
				},
				label = "calendarTab",
			) { page ->
				if (page == 1) {
					// Пока высота календаря неизвестна (вкладка восстановлена сразу на «Списке») — запасная постоянная высота
					val height = Modifier.height(if (calendarHeight > 0) with(density) { calendarHeight.toDp() } else 480.dp)
					ItemHistoryList(repository, target, side.then(height), historyState)
				} else {
					// Высота календаря постоянна (сетка всегда 6 недель); меняется только при показе подробностей дня —
					// тогда плавно, чтобы лист не прыгал
					Column(
						Modifier.onSizeChanged { calendarHeight = it.height }.animateContentSize(tween(300)),
						verticalArrangement = Arrangement.spacedBy(12.dp),
					) {
					MonthTitleBar(pager, first, side)
					// Быстрая отметка: для препарата касание отмечает день целиком, для измерения сразу открывает ввод записи
					FilterChip(selected = quick, onClick = { quick = !quick }, label = { Text(stringResource(R.string.calendar_quick)) }, modifier = side)
					WeekdayHeader(side)
					HorizontalPager(pager, Modifier.fillMaxWidth(), pageSpacing = 16.dp, verticalAlignment = Alignment.Top) { page ->
						ItemMonthPage(
							repository = repository,
							target = target,
							month = pageMonth(first, page),
							today = today,
							selected = selected,
							quick = quick,
							onSelect = { selected = it },
							onSetDayTaken = onSetDayTaken,
							onAddRecord = onAddRecord,
							onAddManualDose = onAddManualDose,
							onDeleteManualDose = onDeleteManualDose,
							modifier = side,
						)
					}
					selected?.let { day ->
						DayDetails(
							modifier = side,
							day = day,
							target = target,
							data = detail,
							onSetDayTaken = { taken -> onSetDayTaken(id, day, taken) },
							onSetSlotMark = { scheduleId, moment, mark -> onSetSlotMark(id, scheduleId, moment, mark) },
							onAddRecord = { if (target is CalendarTarget.OfMeasurement) onAddRecord(target.type, day) },
							onAddManualDose = { time -> onAddManualDose(id, day, time) },
							onDeleteManualDose = onDeleteManualDose,
							onEditManualDose = onEditManualDose,
							onEditSlot = { scheduleId, moment -> onEditSlot(id, scheduleId, moment) },
							onEditRecord = onEditRecord,
							onDeleteRecord = onDeleteRecord,
						)
					}
					}
				}
			}
		}
		SnackbarHost(snackbar, Modifier.align(Alignment.TopCenter))
		}
	}
	}
	}
}

/** Страница месяца: итог за месяц и сетка дней (всегда 6 недель, чтобы страницы были одной высоты). */
@Composable
private fun ItemMonthPage(
	repository: HealthRepository,
	target: CalendarTarget,
	month: YearMonth,
	today: LocalDate,
	selected: LocalDate?,
	quick: Boolean,
	onSelect: (LocalDate?) -> Unit,
	onSetDayTaken: (medicationId: String, day: LocalDate, taken: Boolean) -> Unit,
	onAddRecord: (type: RecordType, day: LocalDate) -> Unit,
	onAddManualDose: (medicationId: String, day: LocalDate, time: LocalTime) -> Unit,
	onDeleteManualDose: (DoseEvent) -> Unit,
	modifier: Modifier = Modifier,
) {
	val id = target.id()
	val data by remember(repository, id, month) { monthFlow(repository, target, month) }.collectAsState(initial = null)
	val loaded = data
	// Сводка уже учитывает разовые приёмы: день без плана, но с таким приёмом, выполнен
	val marks = loaded?.overview?.days?.toMap().orEmpty()
	val manualByDay = loaded?.manual.orEmpty().groupBy { it.takenAt.toLocalDateTime().toLocalDate() }
	val counts = loaded?.overview?.counts.orEmpty()
	// Дни с дозой не как обычно; пропущенные приёмы не считаются — в них ничего не принято
	val unusual = remember(loaded) {
		UnusualDoses.byDay(
			loaded?.doses.orEmpty().filter { it.status != DoseStatus.SKIPPED && it.status != DoseStatus.MISSED }.mapNotNull { dose ->
				val planned = loaded?.schedules?.get(dose.scheduleId)?.dosage ?: return@mapNotNull null
				SlotDose(dose.moment.toLocalDate(), dose.scheduleId, loaded.marks[dose.scheduleId to dose.moment]?.dosage ?: planned, planned)
			},
		)
	}
	val unit = (target as? CalendarTarget.OfMedication)?.let { t -> stringResource(doseUnitRes(loaded?.schedules?.values?.firstOrNull()?.dosageUnit ?: t.medication.unit)) }.orEmpty()
	Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
		val summary = loaded?.overview?.takeIf { it.planned > 0 }?.let { overview ->
			stringResource(R.string.summary_taken_of, overview.taken, overview.planned) +
				if (overview.failed > 0) " · " + stringResource(R.string.summary_missed_count, overview.failed) else ""
		} ?: " "
		Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
		Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
			monthCells(month).chunked(7).forEach { week ->
				Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
					week.forEach { date ->
						Box(Modifier.weight(1f).aspectRatio(0.8f)) {
							if (date != null) {
								CalendarDay(
									date = date,
									mark = marks[date] ?: DayMark.NONE,
									count = counts[date],
									dose = unusual[date]?.let { formatAmount(it) + " " + unit },
									selected = date == selected,
									isToday = date == today,
									enabled = !date.isAfter(today),
									onClick = {
										when {
											quick && target is CalendarTarget.OfMedication -> when {
												// есть приёмы по графику — отмечается весь день; иначе — разовый приём (повторное касание его убирает)
												loaded?.doses.orEmpty().any { it.moment.toLocalDate() == date } ->
													onSetDayTaken(id, date, (marks[date] ?: DayMark.NONE) != DayMark.TAKEN)
												manualByDay[date] != null -> manualByDay.getValue(date).forEach(onDeleteManualDose)
												else -> onAddManualDose(id, date, LocalTime.NOON)
											}
											quick && target is CalendarTarget.OfMeasurement -> onAddRecord(target.type, date)
											else -> onSelect(if (selected == date) null else date)
										}
									},
								)
							}
						}
					}
				}
			}
		}
	}
}

/**
 * Клетка дня: число месяца и отметка. План виден сразу: принятый день залит, день, когда приём ещё предстоит, —
 * подкрашен и обведён цветом темы, а день без приёма остаётся без фона, с приглушённым числом. При нескольких приёмах над маленькой
 * галочкой — «выполнено/всего». [dose] — доза, если она не как в остальные дни: клетка другого цвета, доза подписана. */
@Composable
private fun CalendarDay(date: LocalDate, mark: DayMark, count: DayCount?, dose: String?, selected: Boolean, isToday: Boolean, enabled: Boolean, onClick: () -> Unit) {
	val colors = MaterialTheme.colorScheme
	val container = when (mark) {
		DayMark.TAKEN -> if (dose != null) colors.tertiaryContainer else colors.primaryContainer
		DayMark.MISSED, DayMark.SKIPPED -> colors.surfaceContainerHighest
		DayMark.PARTIAL -> colors.secondaryContainer
		DayMark.PENDING -> (if (dose != null) colors.tertiaryContainer else colors.primaryContainer).copy(alpha = 0.35f)
		DayMark.NONE -> Color.Transparent
	}
	val frame = when {
		selected -> 2.dp to colors.primary
		isToday -> 2.dp to colors.outline
		mark == DayMark.PENDING -> 1.5.dp to colors.primary.copy(alpha = 0.55f)
		else -> null
	}
	val tint = when (mark) {
		DayMark.TAKEN -> SuccessGreen
		DayMark.MISSED, DayMark.SKIPPED -> colors.onSurfaceVariant
		DayMark.PARTIAL -> colors.error
		else -> colors.onSurfaceVariant
	}
	Column(
		Modifier
			.fillMaxWidth()
			.aspectRatio(0.8f)
			.clip(MaterialTheme.shapes.medium)
			.background(container)
			.then(frame?.let { (width, color) -> Modifier.border(width, color, MaterialTheme.shapes.medium) } ?: Modifier)
			.clickable(enabled = enabled, onClick = onClick)
			.padding(vertical = 4.dp),
		horizontalAlignment = Alignment.CenterHorizontally,
		verticalArrangement = Arrangement.Center,
	) {
		Text(
			date.dayOfMonth.toString(),
			style = MaterialTheme.typography.labelMedium,
			color = if (mark == DayMark.NONE && !isToday && !selected) colors.onSurfaceVariant.copy(alpha = 0.6f) else colors.onSurface,
		)
		val many = (count?.planned ?: 0) > 1
		// С подписью дозы в клетке три строки: значок меньше, чтобы они вошли и при крупном шрифте
		val icon = if (dose != null) 16.dp else if (many) 20.dp else 22.dp
		if (many && mark != DayMark.NONE) {
			Text("${count!!.done}/${count.planned}", fontSize = 11.sp, lineHeight = 12.sp, color = tint, maxLines = 1)
		}
		when (mark) {
			DayMark.TAKEN -> {
				// Сделано несколько раз при одном плановом (или без плана): число сбоку от галочки
				val repeats = count?.repeats ?: 0
				Row(verticalAlignment = Alignment.CenterVertically) {
					Icon(Icons.Default.Check, contentDescription = null, tint = tint, modifier = Modifier.size(icon))
					if (repeats > 1) Text("×$repeats", fontSize = 11.sp, lineHeight = 12.sp, color = tint, maxLines = 1, softWrap = false)
				}
			}
			DayMark.MISSED -> com.example.openhealth.ui.common.MissedMark(tint, icon)
			DayMark.SKIPPED -> Icon(Icons.Default.Close, contentDescription = null, tint = tint, modifier = Modifier.size(icon))
			DayMark.PARTIAL -> Icon(Icons.Default.Check, contentDescription = null, tint = tint, modifier = Modifier.size(if (dose != null) icon else 20.dp))
			DayMark.PENDING -> Box(
				Modifier.padding(vertical = if (dose != null) 2.dp else 5.dp).size(12.dp).border(2.dp, colors.primary, androidx.compose.foundation.shape.CircleShape),
			)
			DayMark.NONE -> Unit
		}
		// При нескольких приёмах в день места под дозу нет: день выделен цветом, доза — в подробностях
		if (dose != null && !many) {
			Text(dose, fontSize = 10.sp, lineHeight = 11.sp, fontWeight = FontWeight.Medium, color = colors.onTertiaryContainer, maxLines = 1, overflow = TextOverflow.Ellipsis)
		}
	}
}

/** Меню «⋮» строки дня: изменить или удалить запись либо разовый приём. */
@Composable
private fun EntryActions(onEdit: () -> Unit, onDelete: () -> Unit) {
	var open by remember { mutableStateOf(false) }
	RowActions(
		groups = listOf(
			listOf(MenuAction(stringResource(R.string.edit), Icons.Default.Edit) { onEdit() }),
			listOf(MenuAction(stringResource(R.string.delete), Icons.Default.Delete, destructive = true) { onDelete() }),
		),
		open = open,
		onOpenChange = { open = it },
	)
}

/** Подробности выбранного дня: приёмы с галочками или записи и кнопка «Добавить запись». */
@Composable
private fun DayDetails(
	modifier: Modifier,
	day: LocalDate,
	target: CalendarTarget,
	data: MonthData?,
	onSetDayTaken: (Boolean) -> Unit,
	onSetSlotMark: (scheduleId: String, moment: LocalDateTime, mark: DoseMark) -> Unit,
	onAddRecord: () -> Unit,
	onAddManualDose: (LocalTime) -> Unit,
	onDeleteManualDose: (DoseEvent) -> Unit,
	onEditManualDose: (DoseEvent) -> Unit,
	onEditSlot: (scheduleId: String, moment: LocalDateTime) -> Unit,
	onEditRecord: (RecordEntry) -> Unit,
	onDeleteRecord: (RecordEntry) -> Unit,
) {
	val colors = MaterialTheme.colorScheme
	var addingTime by remember { mutableStateOf(false) }
	Column(
		modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(colors.surfaceContainer).padding(16.dp),
		verticalArrangement = Arrangement.spacedBy(8.dp),
	) {
		Text(formatDate(day), style = MaterialTheme.typography.titleMediumEmphasized)
		when (target) {
			is CalendarTarget.OfMedication -> {
				val doses = data?.doses.orEmpty().filter { it.moment.toLocalDate() == day }.sortedBy { it.moment }
				if (doses.isEmpty()) {
					Text(stringResource(R.string.calendar_no_doses), color = colors.onSurfaceVariant)
				} else {
					doses.forEach { dose ->
						val mark = DoseMark.of(dose.status)
						val event = data?.marks?.get(dose.scheduleId to dose.moment)
						val schedule = data?.schedules?.get(dose.scheduleId)
						Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
							// Касание приёма — правка: другая доза, время, заметка
							Column(
								Modifier.weight(1f).clip(MaterialTheme.shapes.small)
									.clickable(onClickLabel = stringResource(R.string.edit)) { onEditSlot(dose.scheduleId, dose.moment) }
									.padding(end = 8.dp, top = 4.dp, bottom = 4.dp),
							) {
								Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
									Text(formatTime(dose.moment.toLocalTime()), style = MaterialTheme.typography.titleMedium)
									Icon(Icons.Default.Edit, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(14.dp))
								}
								Text(
									stringResource(
										when (mark) {
											DoseMark.TAKEN -> R.string.calendar_taken
											DoseMark.SKIPPED -> R.string.dose_skipped
											DoseMark.UNKNOWN -> R.string.calendar_unknown
										},
									),
									style = MaterialTheme.typography.bodyMedium,
									color = when (mark) {
										DoseMark.TAKEN -> SuccessGreen
										DoseMark.SKIPPED -> colors.error
										DoseMark.UNKNOWN -> colors.onSurfaceVariant
									},
								)
								// Доза этого дня, фактическое время, если принято не по плану, и заметка
								val amount = (event?.dosage ?: schedule?.dosage)?.let { formatAmount(it) + " " + stringResource(doseUnitRes(schedule?.dosageUnit ?: target.medication.unit)) }
								val takenAt = event?.takeIf { mark == DoseMark.TAKEN }?.takenAt?.toLocalDateTime()?.toLocalTime()?.let(::formatTime)
									?.takeIf { it != formatTime(dose.moment.toLocalTime()) }?.let { stringResource(R.string.calendar_taken_at, it) }
								Text(
									listOfNotNull(amount, takenAt, event?.note?.takeIf { it.isNotBlank() }).joinToString(" · "),
									style = MaterialTheme.typography.bodySmall,
									color = colors.onSurfaceVariant,
								)
							}
							DoseStatusSelector(mark = mark, onMarkChange = { onSetSlotMark(dose.scheduleId, dose.moment, it) })
						}
					}
					Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
						Button(shapes = ButtonDefaults.shapes(), onClick = { onSetDayTaken(true) }) { Text(stringResource(R.string.calendar_day_all)) }
						OutlinedButton(shapes = ButtonDefaults.shapes(), onClick = { onSetDayTaken(false) }) { Text(stringResource(R.string.calendar_day_reset)) }
					}
				}
				// Разовые приёмы вне графика: можно внести за любой день, в том числе старый
				val manual = data?.manual.orEmpty().filter { it.takenAt.toLocalDateTime().toLocalDate() == day }.sortedBy { it.takenAt }
				manual.forEach { event ->
					Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
						Row(
							Modifier.weight(1f).clip(MaterialTheme.shapes.small).clickable(onClickLabel = stringResource(R.string.edit)) { onEditManualDose(event) }.padding(vertical = 4.dp),
							verticalAlignment = Alignment.CenterVertically,
						) {
							Text(formatTime(event.takenAt.toLocalDateTime().toLocalTime()), style = MaterialTheme.typography.titleMedium)
							Spacer(Modifier.width(12.dp))
							Column {
								Text(stringResource(R.string.calendar_manual), style = MaterialTheme.typography.bodyMedium, color = SuccessGreen)
								val details = listOfNotNull(event.dosage?.let { formatAmount(it) + " " + stringResource(doseUnitRes(target.medication.unit)) }, event.note.takeIf { it.isNotBlank() })
								if (details.isNotEmpty()) Text(details.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
							}
						}
						EntryActions(onEdit = { onEditManualDose(event) }, onDelete = { onDeleteManualDose(event) })
					}
				}
				OutlinedButton(shapes = ButtonDefaults.shapes(), onClick = { addingTime = true }) { Text(stringResource(R.string.calendar_add_manual)) }
			}
			is CalendarTarget.OfMeasurement -> {
				val records = data?.records.orEmpty().filter { it.recordedAt.toLocalDateTime().toLocalDate() == day }.sortedBy { it.recordedAt }
				val yes = stringResource(R.string.yes)
				val no = stringResource(R.string.no)
				records.forEach { record ->
					Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
						Text(formatTime(record.recordedAt.toLocalDateTime().toLocalTime()), style = MaterialTheme.typography.titleMedium)
						Text(recordDetail(target.type, record, yes, no), style = MaterialTheme.typography.bodyLarge, color = colors.primary, modifier = Modifier.weight(1f))
						EntryActions(onEdit = { onEditRecord(record) }, onDelete = { onDeleteRecord(record) })
					}
				}
				if (records.isEmpty()) Text(stringResource(R.string.calendar_no_records), color = colors.onSurfaceVariant)
				Button(shapes = ButtonDefaults.shapes(), onClick = onAddRecord) { Text(stringResource(R.string.calendar_add_record)) }
			}
		}
	}
	if (addingTime) {
		TimeDialog(
			initial = if (day == LocalDate.now()) LocalTime.now().withSecond(0).withNano(0) else LocalTime.NOON,
			onConfirm = { time -> onAddManualDose(time); addingTime = false },
			onDismiss = { addingTime = false },
		)
	}
}

/**
 * Вкладка «Список»: события препарата или записи измерения по дням в виде ленты времени, новые сверху. Месяцы подгружаются
 * сами, когда прокрутка подходит к концу. Высоту задаёт [modifier] (как у календаря), список прокручивается внутри неё —
 * так окно не меняет размер, пока месяцы грузятся и пока список растёт. [state] нужен, чтобы вкладка возвращалась наверх.
 */
@Composable
internal fun ItemHistoryList(
	repository: HealthRepository,
	target: CalendarTarget,
	modifier: Modifier,
	state: LazyListState,
	/** Какие записи показывать (по умолчанию все). */
	filter: (RecordEntry) -> Boolean = { true },
) {
	var months by rememberSaveable { mutableIntStateOf(2) }
	val id = target.id()
	val taken = stringResource(R.string.calendar_taken)
	val skipped = stringResource(R.string.dose_skipped)
	val missed = stringResource(R.string.dose_missed)
	val manual = stringResource(R.string.calendar_manual)
	val yes = stringResource(R.string.yes)
	val no = stringResource(R.string.no)
	val flow = remember(repository, id, months) {
		val current = YearMonth.now()
		combine((0 until months).map { monthFlow(repository, target, current.minusMonths(it.toLong())) }) { it.toList() }
	}
	// Пока подгружается больше месяцев, на экране остаётся прежнее содержимое: список не мигает
	var days by remember { mutableStateOf<List<Pair<LocalDate, List<TimelineEntry>>>?>(null) }
	LaunchedEffect(flow) {
		flow.collect { loaded ->
			val now = LocalDateTime.now()
			val entries = loaded.flatMap { data ->
				when (target) {
					is CalendarTarget.OfMedication ->
						data.doses.filter { it.status == DoseStatus.TAKEN || it.status == DoseStatus.SKIPPED || it.status == DoseStatus.MISSED }
							.map { TimelineEntry(it.moment, null, when (it.status) { DoseStatus.TAKEN -> taken; DoseStatus.SKIPPED -> skipped; else -> missed }, it.status) } +
							data.manual.map { TimelineEntry(it.takenAt.toLocalDateTime(), null, manual, DoseStatus.TAKEN) }
					is CalendarTarget.OfMeasurement -> data.records.filter(filter).map {
						TimelineEntry(it.recordedAt.toLocalDateTime(), null, recordDetail(target.type, it, yes, no), null, icon = recordIcon(target.type), fromHealthConnect = it.fromHealthConnect)
					}
				}
			}.filter { !it.at.isAfter(now) }
			days = entries.groupBy { it.at.toLocalDate() }.toSortedMap(compareByDescending { it }).map { (day, list) -> day to list.sortedByDescending { it.at } }
		}
	}
	LaunchedEffect(state) {
		snapshotFlow { state.layoutInfo.visibleItemsInfo.lastOrNull()?.index to state.layoutInfo.totalItemsCount }
			.collect { (last, total) -> if (last != null && total > 0 && last >= total - 4 && months <= HISTORY_MONTHS) months += 2 }
	}
	val loaded = days
	if (loaded != null && loaded.isEmpty() && months > HISTORY_MONTHS) {
		Text(stringResource(R.string.calendar_list_empty), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)
		return
	}
	LazyColumn(modifier, state = state, contentPadding = PaddingValues(bottom = 8.dp)) {
		if (loaded != null) timelineDays(loaded) { MaterialTheme.colorScheme.surfaceContainerLow }
	}
}
