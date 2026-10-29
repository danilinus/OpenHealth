@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalCoroutinesApi::class)

package com.example.openhealth.ui.summary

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
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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

/**
 * Подробный календарь препарата или измерения по месяцам. В клетке дня — отметка, а если приёмов в день несколько,
 * над маленькой галочкой число «выполнено/всего». Касание дня открывает его подробности (приёмы с отметками или записи);
 * «Быстрая отметка» превращает касание в отметку всего дня — так прошлые дни переносятся с бумажного листка.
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
	val id = when (target) {
		is CalendarTarget.OfMedication -> target.medication.id
		is CalendarTarget.OfMeasurement -> target.type.id
	}
	val title = when (target) {
		is CalendarTarget.OfMedication -> target.medication.name
		is CalendarTarget.OfMeasurement -> target.type.name
	}
	var monthStart by rememberSaveable { mutableLongStateOf(YearMonth.now().atDay(1).toEpochDay()) }
	var selected by remember { mutableStateOf<LocalDate?>(null) }
	var quick by rememberSaveable { mutableStateOf(false) }
	val month = YearMonth.from(LocalDate.ofEpochDay(monthStart))
	val from = month.atDay(1)
	val to = month.atEndOfMonth()
	val today = LocalDate.now()

	val flow = remember(repository, id, monthStart) {
		val fromMillis = from.startOfDayMillis()
		val toMillis = to.plusDays(1).startOfDayMillis()
		when (target) {
			is CalendarTarget.OfMedication -> combine(
				repository.observeDoseEvents(fromMillis, toMillis),
				repository.observeSchedules(id),
				repository.observeNightThreshold(),
			) { events, _, threshold -> events to threshold }.mapLatest { (events, threshold) ->
				val doses = repository.plannedDoses(from, to).filter { it.medicationId == id }
				val overview = PeriodOverview.medications(doses, from, to, LocalDateTime.now(), threshold).firstOrNull()
					?: PeriodOverview.medications(emptyList(), from, to, LocalDateTime.now(), threshold).firstOrNull()
					?: MedicationOverview(id, generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }.map { it to DayMark.NONE }.toList(), 0, 0, 0)
				val manual = events.filter { it.scheduleId == null && it.medicationId == id && it.status == DoseStatus.TAKEN && !it.deleted }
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
	val data by flow.collectAsState(initial = null)

	ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
		Column(
			Modifier.navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp).verticalScroll(rememberScrollState()),
			verticalArrangement = Arrangement.spacedBy(12.dp),
		) {
			Text(title, style = MaterialTheme.typography.headlineSmall)
			Row(verticalAlignment = Alignment.CenterVertically) {
				TooltipIconButton(stringResource(R.string.summary_prev), Icons.Rounded.ChevronLeft, { monthStart = month.minusMonths(1).atDay(1).toEpochDay(); selected = null })
				Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
					Text(
						month.month.getDisplayName(TextStyle.FULL_STANDALONE, Locale.getDefault()).replaceFirstChar { it.titlecase(Locale.getDefault()) } + " " + month.year,
						style = MaterialTheme.typography.titleMediumEmphasized,
					)
				}
				TooltipIconButton(
					stringResource(R.string.summary_next),
					Icons.Rounded.ChevronRight,
					{ monthStart = month.plusMonths(1).atDay(1).toEpochDay(); selected = null },
					enabled = month.isBefore(YearMonth.from(today)),
				)
			}
			val loaded = data
			if (loaded != null) {
				val overview = loaded.overview
				Text(
					stringResource(R.string.summary_taken_of, overview.taken, overview.planned) +
						if (overview.failed > 0) " · " + stringResource(R.string.summary_missed_count, overview.failed) else "",
					style = MaterialTheme.typography.bodyMedium,
					color = MaterialTheme.colorScheme.onSurfaceVariant,
				)
			}
			// Быстрая отметка: для препарата касание отмечает день целиком, для измерения сразу открывает ввод записи
			FilterChip(
				selected = quick,
				onClick = { quick = !quick },
				label = { Text(stringResource(R.string.calendar_quick)) },
			)
			WeekdayHeader()
			val baseMarks = loaded?.overview?.days?.toMap().orEmpty()
			val manualByDay = loaded?.manual.orEmpty().groupBy { it.takenAt.toLocalDateTime().toLocalDate() }
			// День без плана, но с разовым приёмом, считается выполненным
			val manualOnly = manualByDay.filterKeys { (baseMarks[it] ?: DayMark.NONE) == DayMark.NONE }
			val marks = baseMarks + manualOnly.mapValues { DayMark.TAKEN }
			val counts = (loaded?.overview?.counts.orEmpty()) + manualOnly.mapValues { DayCount(it.value.size, it.value.size) }
			val blanks = from.dayOfWeek.value - 1
			val cells: List<LocalDate?> = List(blanks) { null } + generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }.toList()
			cells.chunked(7).forEach { week ->
				Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
					week.forEach { date ->
						Box(Modifier.weight(1f)) {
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
											else -> selected = if (selected == date) null else date
										}
									},
								)
							}
						}
					}
					repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
				}
			}
			selected?.let { day ->
				DayDetails(
					day = day,
					target = target,
					data = loaded,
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

@Composable
private fun WeekdayHeader() {
	Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
		(1..7).forEach { n ->
			Text(
				java.time.DayOfWeek.of(n).getDisplayName(TextStyle.SHORT, Locale.getDefault()),
				style = MaterialTheme.typography.labelSmall,
				color = MaterialTheme.colorScheme.onSurfaceVariant,
				textAlign = TextAlign.Center,
				modifier = Modifier.weight(1f),
			)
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
			Text("${count!!.done}/${count.planned}", fontSize = 9.sp, color = tint, maxLines = 1)
		}
		when (mark) {
			DayMark.TAKEN -> Icon(Icons.Default.Check, contentDescription = null, tint = tint, modifier = Modifier.size(if (many) 12.dp else 18.dp))
			DayMark.MISSED -> Icon(Icons.Default.Close, contentDescription = null, tint = tint, modifier = Modifier.size(if (many) 12.dp else 18.dp))
			DayMark.PARTIAL -> Icon(Icons.Default.Check, contentDescription = null, tint = tint, modifier = Modifier.size(12.dp))
			DayMark.PENDING -> Box(Modifier.size(10.dp).border(1.5.dp, colors.outline, androidx.compose.foundation.shape.CircleShape))
			DayMark.NONE -> Unit
		}
	}
}

/** Подробности выбранного дня: приёмы с галочками или записи и кнопка «Добавить запись». */
@Composable
private fun DayDetails(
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
		Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(colors.surfaceContainer).padding(16.dp),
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
