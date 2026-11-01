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
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.PrimaryTabRow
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
import androidx.compose.ui.unit.sp
import com.example.openhealth.R
import com.example.openhealth.data.HealthRepository
import com.example.openhealth.domain.DayCount
import com.example.openhealth.domain.DayMark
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
import com.example.openhealth.ui.common.TooltipIconButton
import com.example.openhealth.ui.common.formatDate
import com.example.openhealth.ui.common.formatTime
import com.example.openhealth.ui.common.startOfDayMillis
import com.example.openhealth.ui.common.toLocalDateTime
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
			repository.observeSchedules(id),
			repository.observeNightThreshold(),
		) { events, _, threshold -> events to threshold }.mapLatest { (events, threshold) ->
			val doses = repository.plannedDoses(from, to).filter { it.medicationId == id }
			val planOverview = PeriodOverview.medications(doses, from, to, LocalDateTime.now(), threshold).firstOrNull()
				?: MedicationOverview(id, generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }.map { it to DayMark.NONE }.toList(), 0, 0, 0)
			val manual = events.filter { it.scheduleId == null && it.medicationId == id && it.status == DoseStatus.TAKEN && !it.deleted }
			val overview = PeriodOverview.withManual(planOverview, id, from, to, manual.map { it.takenAt.toLocalDateTime() })!!
			MonthData(overview, doses, emptyList(), manual)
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
	onDismiss: () -> Unit,
	onSetDayTaken: (medicationId: String, day: LocalDate, taken: Boolean) -> Unit,
	onSetSlotTaken: (medicationId: String, scheduleId: String, moment: LocalDateTime, taken: Boolean) -> Unit,
	onAddRecord: (type: RecordType, day: LocalDate) -> Unit,
	onAddManualDose: (medicationId: String, day: LocalDate, time: LocalTime) -> Unit,
	onDeleteManualDose: (DoseEvent) -> Unit,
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
		Column(
			Modifier.navigationBarsPadding().padding(bottom = 16.dp).verticalScroll(rememberScrollState()),
			verticalArrangement = Arrangement.spacedBy(12.dp),
		) {
			// Боковой отступ — у каждого блока отдельно, а страницы месяцев идут на всю ширину листа и обрезаются у его края
			val side = Modifier.padding(horizontal = 20.dp)
			Text(title, style = MaterialTheme.typography.headlineSmall, modifier = side)
			PrimaryTabRow(selectedTabIndex = tab, containerColor = Color.Transparent) {
				Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text(stringResource(R.string.calendar_tab_calendar)) })
				Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text(stringResource(R.string.calendar_tab_list)) })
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
					ItemHistoryList(repository, target, side.then(height))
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
							onSetSlotTaken = { scheduleId, moment, taken -> onSetSlotTaken(id, scheduleId, moment, taken) },
							onAddRecord = { if (target is CalendarTarget.OfMeasurement) onAddRecord(target.type, day) },
							onAddManualDose = { time -> onAddManualDose(id, day, time) },
							onDeleteManualDose = onDeleteManualDose,
						)
					}
					}
				}
			}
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
	Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
		val summary = loaded?.overview?.let { overview ->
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

/** Клетка дня: число месяца и отметка. При нескольких приёмах над маленькой галочкой — «выполнено/всего». */
@Composable
private fun CalendarDay(date: LocalDate, mark: DayMark, count: DayCount?, selected: Boolean, isToday: Boolean, enabled: Boolean, onClick: () -> Unit) {
	val colors = MaterialTheme.colorScheme
	val container = when (mark) {
		DayMark.TAKEN -> colors.primaryContainer
		DayMark.MISSED -> colors.errorContainer
		DayMark.PARTIAL -> colors.secondaryContainer
		else -> colors.surfaceContainer
	}
	val tint = when (mark) {
		DayMark.TAKEN -> SuccessGreen
		DayMark.MISSED, DayMark.PARTIAL -> colors.error
		else -> colors.onSurfaceVariant
	}
	Column(
		Modifier
			.fillMaxWidth()
			.aspectRatio(0.8f)
			.clip(MaterialTheme.shapes.medium)
			.background(container)
			.then(if (selected) Modifier.border(2.dp, colors.primary, MaterialTheme.shapes.medium) else if (isToday) Modifier.border(1.dp, colors.outline, MaterialTheme.shapes.medium) else Modifier)
			.clickable(enabled = enabled, onClick = onClick)
			.padding(vertical = 4.dp),
		horizontalAlignment = Alignment.CenterHorizontally,
		verticalArrangement = Arrangement.Center,
	) {
		Text(date.dayOfMonth.toString(), style = MaterialTheme.typography.labelMedium, color = colors.onSurface)
		val many = (count?.planned ?: 0) > 1
		if (many && mark != DayMark.NONE) {
			Text("${count!!.done}/${count.planned}", fontSize = 11.sp, lineHeight = 12.sp, color = tint, maxLines = 1)
		}
		when (mark) {
			DayMark.TAKEN -> Icon(Icons.Default.Check, contentDescription = null, tint = tint, modifier = Modifier.size(if (many) 20.dp else 22.dp))
			DayMark.MISSED -> Icon(Icons.Default.Close, contentDescription = null, tint = tint, modifier = Modifier.size(if (many) 20.dp else 22.dp))
			DayMark.PARTIAL -> Icon(Icons.Default.Check, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
			DayMark.PENDING -> Box(Modifier.size(10.dp).border(1.5.dp, colors.outline, androidx.compose.foundation.shape.CircleShape))
			DayMark.NONE -> Unit
		}
	}
}

/** Подробности выбранного дня: приёмы с галочками или записи и кнопка «Добавить запись». */
@Composable
private fun DayDetails(
	modifier: Modifier,
	day: LocalDate,
	target: CalendarTarget,
	data: MonthData?,
	onSetDayTaken: (Boolean) -> Unit,
	onSetSlotTaken: (scheduleId: String, moment: LocalDateTime, taken: Boolean) -> Unit,
	onAddRecord: () -> Unit,
	onAddManualDose: (LocalTime) -> Unit,
	onDeleteManualDose: (DoseEvent) -> Unit,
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
						val taken = dose.status == DoseStatus.TAKEN
						Row(
							Modifier.fillMaxWidth().clickable { onSetSlotTaken(dose.scheduleId, dose.moment, !taken) },
							verticalAlignment = Alignment.CenterVertically,
						) {
							Checkbox(checked = taken, onCheckedChange = { onSetSlotTaken(dose.scheduleId, dose.moment, it) })
							Text(formatTime(dose.moment.toLocalTime()), style = MaterialTheme.typography.titleMedium)
							Spacer(Modifier.width(12.dp))
							Text(
								when (dose.status) {
									DoseStatus.TAKEN -> stringResource(R.string.calendar_taken)
									DoseStatus.SKIPPED -> stringResource(R.string.dose_skipped)
									DoseStatus.MISSED -> stringResource(R.string.dose_missed)
									else -> ""
								},
								style = MaterialTheme.typography.bodyMedium,
								color = if (taken) SuccessGreen else colors.error,
							)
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
						Text(formatTime(event.takenAt.toLocalDateTime().toLocalTime()), style = MaterialTheme.typography.titleMedium)
						Spacer(Modifier.width(12.dp))
						Text(stringResource(R.string.calendar_manual), style = MaterialTheme.typography.bodyMedium, color = SuccessGreen, modifier = Modifier.weight(1f))
						TooltipIconButton(stringResource(R.string.delete), Icons.Default.Close, { onDeleteManualDose(event) })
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
						Text(formatRecordValues(target.type.fields, record.values, yes, no), style = MaterialTheme.typography.bodyLarge, color = colors.primary)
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

/** Одна строка списка: слева подпись (статус приёма или значения записи), справа время и отметка. */
private class HistoryRow(val time: LocalTime, val label: String, val status: DoseStatus?)

/**
 * Вкладка «Список»: события препарата или записи измерения по дням, новые сверху; месяцы подгружаются по кнопке.
 * Высоту задаёт [modifier] (как у календаря), список прокручивается внутри неё — так окно не меняет размер,
 * пока месяцы грузятся и пока список растёт.
 */
@Composable
private fun ItemHistoryList(repository: HealthRepository, target: CalendarTarget, modifier: Modifier) {
	var months by rememberSaveable { mutableIntStateOf(2) }
	val current = YearMonth.now()
	Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
		repeat(months) { i -> HistoryMonth(repository, target, current.minusMonths(i.toLong())) }
		if (months <= HISTORY_MONTHS) {
			OutlinedButton(shapes = ButtonDefaults.shapes(), onClick = { months += 2 }) { Text(stringResource(R.string.calendar_list_more)) }
		}
	}
}

@Composable
private fun HistoryMonth(repository: HealthRepository, target: CalendarTarget, month: YearMonth) {
	val id = target.id()
	val data by remember(repository, id, month) { monthFlow(repository, target, month) }.collectAsState(initial = null)
	val loaded = data ?: return
	val colors = MaterialTheme.colorScheme
	val now = LocalDateTime.now()
	val taken = stringResource(R.string.calendar_taken)
	val skipped = stringResource(R.string.dose_skipped)
	val missed = stringResource(R.string.dose_missed)
	val manual = stringResource(R.string.calendar_manual)
	val yes = stringResource(R.string.yes)
	val no = stringResource(R.string.no)
	// Плановые приёмы без исхода (ещё впереди) в историю не попадают
	val rows: List<Pair<LocalDateTime, HistoryRow>> = when (target) {
		is CalendarTarget.OfMedication ->
			loaded.doses.filter { it.status == DoseStatus.TAKEN || it.status == DoseStatus.SKIPPED || it.status == DoseStatus.MISSED }
				.map { it.moment to HistoryRow(it.moment.toLocalTime(), when (it.status) { DoseStatus.TAKEN -> taken; DoseStatus.SKIPPED -> skipped; else -> missed }, it.status) } +
				loaded.manual.map { val at = it.takenAt.toLocalDateTime(); at to HistoryRow(at.toLocalTime(), manual, DoseStatus.TAKEN) }
		is CalendarTarget.OfMeasurement -> loaded.records.map {
			val at = it.recordedAt.toLocalDateTime()
			at to HistoryRow(at.toLocalTime(), formatRecordValues(target.type.fields, it.values, yes, no), null)
		}
	}.filter { !it.first.isAfter(now) }
	val byDay = rows.groupBy { it.first.toLocalDate() }.toSortedMap(compareByDescending { it })
	if (byDay.isEmpty() && month == YearMonth.now()) {
		Text(stringResource(R.string.calendar_list_empty), color = colors.onSurfaceVariant)
	}
	byDay.forEach { (day, items) ->
		Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
			Text(formatDate(day), style = MaterialTheme.typography.titleSmall, color = colors.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
			Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(colors.surfaceContainer)) {
				items.sortedByDescending { it.first }.forEachIndexed { index, (_, row) ->
					if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = colors.outlineVariant)
					Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
						Text(row.label, style = MaterialTheme.typography.bodyLarge, color = colors.onSurface, modifier = Modifier.weight(1f))
						Text(formatTime(row.time), style = MaterialTheme.typography.titleMedium, color = if (row.status == null) colors.primary else colors.onSurfaceVariant)
						row.status?.let { status ->
							val icon: ImageVector = if (status == DoseStatus.TAKEN) Icons.Outlined.CheckCircle else Icons.Outlined.Cancel
							val tint = when (status) {
								DoseStatus.TAKEN -> SuccessGreen
								DoseStatus.MISSED -> colors.error
								else -> colors.onSurfaceVariant
							}
							Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.padding(start = 12.dp).size(28.dp))
						}
					}
				}
			}
		}
	}
}
