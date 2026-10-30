@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.profile

import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Check
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.togetherWith
import androidx.compose.animation.scaleOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import java.time.temporal.ChronoUnit
import com.example.openhealth.domain.RecordEntry
import com.example.openhealth.domain.CycleInfo
import com.example.openhealth.domain.CyclePhase
import com.example.openhealth.domain.MeasurementSlot
import com.example.openhealth.domain.Symptom
import com.example.openhealth.domain.SymptomCategory
import androidx.compose.material.icons.filled.Sick
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.ui.res.pluralStringResource
import com.example.openhealth.domain.SymptomEntry
import com.example.openhealth.domain.Symptoms
import com.example.openhealth.ui.common.SymptomChip
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.ui.unit.sp
import androidx.compose.material3.IconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import java.time.YearMonth
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.filled.Add
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Event
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.domain.DoseActions
import com.example.openhealth.domain.DoseEvent
import com.example.openhealth.domain.DoseStatus
import com.example.openhealth.domain.DoseAttribution
import com.example.openhealth.domain.Medication
import com.example.openhealth.domain.RecordType
import com.example.openhealth.domain.TimingNote
import com.example.openhealth.ui.common.ActionIcons
import com.example.openhealth.ui.common.ContentWidth
import com.example.openhealth.ui.common.EmptyState
import com.example.openhealth.ui.common.ItemIcon
import com.example.openhealth.ui.common.LoadingPane
import com.example.openhealth.ui.common.MedicationIcon
import com.example.openhealth.ui.common.MenuAction
import com.example.openhealth.ui.common.RowActions
import com.example.openhealth.ui.common.SectionHeader
import com.example.openhealth.ui.common.formatAmount
import com.example.openhealth.ui.common.formatTime
import com.example.openhealth.ui.common.listPadding
import com.example.openhealth.ui.common.rememberHaptics
import com.example.openhealth.ui.common.rowColors
import com.example.openhealth.ui.common.toLocalDateTime
import com.example.openhealth.ui.theme.Motion
import com.example.openhealth.ui.theme.SuccessGreen
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Приём вместе с его состоянием на текущую минуту. */
private class DoseItem(val dose: PlannedDose, val state: DoseState) {
	val key = "${dose.schedule.id}@${dose.plannedAt}"
}

/**
 * Вкладка «Дневник»: сверху лента дат, ниже — выбранный день: приёмы по группам «Пора принять»,
 * «Позже» и свёрнутые «Выполненные», отметки вне графика и записи дня (вес, давление…). Для сегодняшнего дня —
 * ещё и записи, которые пора внести. Состояния считаются от [now] (раз в минуту), поэтому просрочка появляется сама.
 * В будущие дни приём отметить нельзя — только посмотреть план.
 */
@Composable
fun TodayTab(
	plan: List<PlannedDose>?,
	manual: List<DoseEvent>?,
	records: List<RecordEntry>?,
	recordTypes: Map<String, RecordType>,
	medications: Map<String, Medication>,
	padding: PaddingValues,
	now: LocalDateTime,
	/** Выбранный день и логический «сегодня» (до ночного порога — ещё вчера). */
	day: LocalDate?,
	today: LocalDate?,
	onSelectDay: (LocalDate) -> Unit,
	onMark: (PlannedDose, DoseStatus?) -> Unit,
	onOpenDose: (PlannedDose) -> Unit,
	/** Открыть окно подтверждения сразу для нескольких приёмов (объединённая карточка). */
	onOpenGroup: (List<PlannedDose>) -> Unit = {},
	onEditDose: (DoseEvent) -> Unit,
	onDeleteDose: (DoseEvent) -> Unit,
	onEditRecord: (RecordEntry) -> Unit,
	onDeleteRecord: (RecordEntry) -> Unit,
	/** Плановые измерения дня (графики измерений): пока записи нет, они ждут внесения. */
	measurementSlots: List<MeasurementSlot>? = null,
	onOpenMeasurement: (MeasurementSlot) -> Unit = {},
	/** Симптомы дня и открытие выбора симптомов. */
	symptoms: List<SymptomEntry> = emptyList(),
	/** Открыть выбор отметок; ключ — прокрутить список к этой отметке, `null` — просто открыть. */
	onOpenMark: (String?) -> Unit = {},
	/** Цикл (для женских профилей): состояние на сегодня, календарь месячных и номер дня цикла для ленты дат. */
	showCycle: Boolean = false,
	cycle: CycleInfo? = null,
	onOpenCycle: () -> Unit = {},
	cycleDay: ((LocalDate) -> Int?)? = null,
	/** Ночной порог профиля: приём без отметки после него считается пропущенным. */
	nightThreshold: LocalTime? = null,
) {
	if (plan == null || day == null || today == null || records == null) {
		LoadingPane(padding)
		return
	}
	val manualDoses = manual.orEmpty()
	val slots = measurementSlots.orEmpty()
	var showDone by rememberSaveable { mutableStateOf(false) }
	val cutoff = nightThreshold ?: DoseAttribution.DEFAULT_THRESHOLD
	val canMark = !day.isAfter(today)
	val items = remember(plan, now, cutoff) {
		plan.map { DoseItem(it, DoseLogic.state(it.event, it.plannedAt.toLocalDateTime(), now, cutoff)) }
	}
	val active = items.filter { it.state == DoseState.DUE || it.state == DoseState.SNOOZED }
	val later = items.filter { it.state == DoseState.UPCOMING }
	val done = items.filter { !DoseLogic.isOpen(it.state) }
	ContentWidth {
		Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
			DateStrip(selected = day, today = today, onSelect = onSelectDay, cycleDay = cycleDay)
			LazyColumn(
				Modifier.fillMaxSize(),
				contentPadding = listPadding(PaddingValues(bottom = padding.calculateBottomPadding())),
				verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
			) {
				if (items.isEmpty() && manualDoses.isEmpty() && records.isEmpty() && slots.isEmpty() && symptoms.isEmpty()) {
					item(key = "empty") {
						EmptyState(
							icon = Icons.Default.Event,
							title = stringResource(if (day == today) R.string.today_empty_title else R.string.day_empty_title),
							text = stringResource(if (day == today) R.string.today_empty_text else R.string.day_empty_text),
						)
					}
				}
				doseGroup(R.string.today_due_now, "active", active, canMark, onMark, onOpenDose, onOpenGroup)
				doseGroup(if (day == today) R.string.today_later else R.string.today_planned, "later", later, canMark, onMark, onOpenDose, onOpenGroup)
				if (done.isNotEmpty()) {
					item(key = "done-toggle") {
						DoneToggle(count = done.size, open = showDone, onToggle = { showDone = !showDone }, modifier = Modifier.animateItem())
					}
					if (showDone) {
						itemsIndexed(done, key = { _, item -> item.key }) { index, item ->
							DoseCard(item, index, done.size, canMark, onMark, onOpenDose, Modifier.animateItem())
						}
					}
				}
				if (slots.isNotEmpty()) {
					item(key = "measurements") { SectionHeader(stringResource(R.string.today_measurements), Modifier.animateItem()) }
					itemsIndexed(slots, key = { _, slot -> "slot-${slot.scheduleId}-${slot.moment}" }) { index, slot ->
						MeasurementRow(slot, recordTypes[slot.typeId], index, slots.size, now, canMark, onOpenMeasurement, Modifier.animateItem())
					}
				}
				if (manualDoses.isNotEmpty()) {
					item(key = "manual") { SectionHeader(stringResource(R.string.today_manual)) }
					itemsIndexed(manualDoses, key = { _, event -> event.id }) { index, event ->
						ManualDoseRow(
							event = event,
							medication = medications[event.medicationId],
							index = index,
							count = manualDoses.size,
							onEdit = onEditDose,
							onDelete = onDeleteDose,
							modifier = Modifier.animateItem(),
						)
					}
				}
				item(key = "symptoms") {
	SymptomsSection(symptoms, canMark, onOpenMark, if (showCycle) cycle else null, showCycle, onOpenCycle, Modifier.animateItem())
}
				if (records.isNotEmpty()) {
					item(key = "records") {
						SectionHeader(stringResource(R.string.section_records))
					}
					itemsIndexed(records, key = { _, r -> "rec-${r.id}" }) { index, record ->
						RecordRow(
							record = record,
							type = recordTypes[record.typeId],
							index = index,
							count = records.size,
							onEdit = onEditRecord,
							onDelete = onDeleteRecord,
							modifier = Modifier.animateItem(),
						)
					}
				}
			}
		}
	}
}

/** Сколько дней назад и вперёд от сегодняшнего показывает лента дат. */
private const val STRIP_DAYS_BACK = 365L
private const val STRIP_DAYS_FORWARD = 60L

/**
 * Лента дат: день недели и число в кружке. Выбранный день — заливка, сегодняшний — обводка. Над лентой — выбранная
 * дата словами и кнопка «Сегодня», если выбран другой день. Лента прокручивается к выбранному дню.
 */
@Composable
private fun DateStrip(selected: LocalDate, today: LocalDate, onSelect: (LocalDate) -> Unit, cycleDay: ((LocalDate) -> Int?)? = null) {
	val colors = MaterialTheme.colorScheme
	val haptics = rememberHaptics()
	val first = remember(today) { today.minusDays(STRIP_DAYS_BACK) }
	val count = (STRIP_DAYS_BACK + STRIP_DAYS_FORWARD + 1).toInt()
	val selectedIndex = ChronoUnit.DAYS.between(first, selected).toInt().coerceIn(0, count - 1)
	val state = rememberLazyListState(initialFirstVisibleItemIndex = (selectedIndex - 3).coerceAtLeast(0))
	// Выбор дня вне видимой части (например, «Сегодня») прокручивает к нему; при открытии лента уже стоит на месте
	var firstRun by remember { mutableStateOf(true) }
	LaunchedEffect(selectedIndex) {
		if (firstRun) { firstRun = false; return@LaunchedEffect }
		val visible = state.layoutInfo.visibleItemsInfo
		if (visible.none { it.index == selectedIndex }) state.animateScrollToItem((selectedIndex - 3).coerceAtLeast(0))
	}
	val scope = rememberCoroutineScope()
	var expanded by rememberSaveable { mutableStateOf(false) }
	val todayIndex = ChronoUnit.DAYS.between(first, today).toInt().coerceIn(0, count - 1)
	// Сегодня вне видимой части ленты (её далеко прокрутили): появляется кнопка «Сегодня»
	val todayVisible by remember { derivedStateOf { state.layoutInfo.visibleItemsInfo.any { it.index == todayIndex } } }
	val title = selected.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault()))
		.replaceFirstChar { it.titlecase(Locale.getDefault()) }
	Column(Modifier.fillMaxWidth()) {
		Row(
			Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp).height(40.dp),
			verticalAlignment = Alignment.CenterVertically,
		) {
			Text(title, style = MaterialTheme.typography.titleMediumEmphasized, modifier = Modifier.weight(1f))
			if (selected != today || !todayVisible) {
				TextButton(
					onClick = {
						haptics.tick()
						onSelect(today)
						scope.launch { state.animateScrollToItem((todayIndex - 3).coerceAtLeast(0)) }
					},
					shapes = ButtonDefaults.shapes(),
				) {
					Text(stringResource(R.string.day_today))
				}
			}
			IconButton(onClick = { haptics.tick(); expanded = !expanded }) {
				Icon(
					if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
					contentDescription = stringResource(if (expanded) R.string.day_calendar_collapse else R.string.day_calendar_expand),
				)
			}
		}
if (expanded) {
	MonthGrid(selected, today, cycleDay, onPick = { onSelect(it); expanded = false })
} else {
			LazyRow(
				state = state,
				contentPadding = PaddingValues(horizontal = 12.dp),
				horizontalArrangement = Arrangement.spacedBy(4.dp),
				modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
			) {
				items(count, key = { it }) { index ->
					val date = first.plusDays(index.toLong())
					val isSelected = date == selected
					val isToday = date == today
					Column(
						Modifier
							.width(48.dp)
							.clip(MaterialTheme.shapes.large)
							.clickable { haptics.tick(); onSelect(date) }
							.padding(vertical = 6.dp),
						horizontalAlignment = Alignment.CenterHorizontally,
						verticalArrangement = Arrangement.spacedBy(4.dp),
					) {
						Text(
							date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
							style = MaterialTheme.typography.labelMedium,
							color = if (isSelected || isToday) colors.primary else colors.onSurfaceVariant,
						)
						Box(
							Modifier
								.size(38.dp)
								.clip(CircleShape)
								.background(if (isSelected) colors.primary else colors.surface.copy(alpha = 0f))
								.then(if (isToday && !isSelected) Modifier.border(2.dp, colors.primary, CircleShape) else Modifier),
							contentAlignment = Alignment.Center,
						) {
							Text(
								date.dayOfMonth.toString(),
								style = MaterialTheme.typography.titleMedium,
								color = when {
									isSelected -> colors.onPrimary
									date.isAfter(today) -> colors.onSurfaceVariant
									else -> colors.onSurface
								},
							)
						}
						// Женский профиль: под числом — номер дня цикла, совсем мелко
						if (cycleDay != null) {
							Text(
								cycleDay(date)?.toString().orEmpty().ifEmpty { " " },
								fontSize = 9.sp,
								lineHeight = 10.sp,
								color = colors.tertiary,
								maxLines = 1,
							)
						}
					}
				}
}
		}
	}
}

/** Группа карточек с заголовком; пустая группа не показывается. */
private fun LazyListScope.doseGroup(
	title: Int,
	key: String,
	items: List<DoseItem>,
	canMark: Boolean,
	onMark: (PlannedDose, DoseStatus?) -> Unit,
	onOpen: (PlannedDose) -> Unit,
	onOpenGroup: (List<PlannedDose>) -> Unit,
) {
	if (items.isEmpty()) return
	// Приёмы, которые отмечаются разом (наступившие; одно время), — одной карточкой
	val groups = items.groupBy { DoseLogic.groupKey(it.state, it.dose.plannedAt, it.dose.event?.snoozedUntil) }.values.toList()
	item(key = "group-$key") { SectionHeader(stringResource(title), modifier = Modifier.animateItem()) }
	itemsIndexed(groups, key = { _, group -> group.joinToString("+") { it.key } }) { index, group ->
		if (group.size == 1) {
			DoseCard(group.first(), index, groups.size, canMark, onMark, onOpen, Modifier.animateItem())
		} else {
			DoseGroupCard(group, canMark, onMark, onOpenGroup, Modifier.animateItem())
		}
	}
}

/**
 * Объединённая карточка: несколько лекарств, приём которых отмечается разом. Строки — лекарство, плановое время и доза;
 * круг справа подтверждает все, касание карточки открывает окно, где можно снять галочки, перенести или пропустить.
 */
@Composable
private fun DoseGroupCard(
	group: List<DoseItem>,
	canMark: Boolean,
	onMark: (PlannedDose, DoseStatus?) -> Unit,
	onOpenGroup: (List<PlannedDose>) -> Unit,
	modifier: Modifier,
) {
	val colors = MaterialTheme.colorScheme
	val state = group.first().state
	val container = if (state == DoseState.DUE) lerp(colors.surfaceContainer, colors.errorContainer, 0.55f) else colors.surfaceContainer
	val stateText = when (state) {
		DoseState.DUE -> stringResource(R.string.dose_due)
		DoseState.SNOOZED -> group.first().dose.event?.snoozedUntil?.let { stringResource(R.string.dose_snoozed_until, formatTime(it.toLocalDateTime().toLocalTime())) }
		else -> null
	}
	Surface(
		onClick = { if (canMark) onOpenGroup(group.map { it.dose }) },
		shape = MaterialTheme.shapes.large,
		color = container,
		modifier = modifier.fillMaxWidth().padding(vertical = 2.dp),
	) {
		Row(Modifier.padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
			Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
				group.forEach { item ->
					val dose = item.dose
					Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
						MedicationIcon(dose.medication, size = 40.dp)
						Column {
							Text(dose.medication.name, style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
							Text(
								formatTime(dose.plannedAt.toLocalDateTime().toLocalTime()) + " · " + formatAmount(dose.schedule.dosage) + " " + stringResource(doseUnitRes(dose.schedule.dosageUnit)),
								style = MaterialTheme.typography.bodyMedium,
								color = colors.onSurfaceVariant,
								maxLines = 1,
								overflow = TextOverflow.Ellipsis,
							)
						}
					}
				}
				if (stateText != null) Text(stateText, style = MaterialTheme.typography.labelLarge, color = if (state == DoseState.DUE) colors.error else colors.onSurfaceVariant)
			}
			if (canMark) DoseCheckbox(status = null, onClick = { group.forEach { onMark(it.dose, DoseStatus.TAKEN) } })
		}
	}
}

/** Переключатель «Выполненные · N»: свёрнут по умолчанию, чтобы список дня был коротким. */
@Composable
private fun DoneToggle(count: Int, open: Boolean, onToggle: () -> Unit, modifier: Modifier) {
	Row(
		modifier
			.fillMaxWidth()
			.padding(top = 8.dp)
			.clip(MaterialTheme.shapes.large)
			.clickable(onClick = onToggle)
			.padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
		verticalAlignment = Alignment.CenterVertically,
	) {
		Text(
			stringResource(R.string.today_show_done, count),
			style = MaterialTheme.typography.titleMediumEmphasized,
			color = MaterialTheme.colorScheme.primary,
			modifier = Modifier.weight(1f),
		)
		Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
	}
}

/**
 * Карточка приёма. «Пора принять» выделена контейнером ошибки, отложенный и предстоящий — спокойные.
 * Круг справа отмечает «принял» (повторное касание снимает отметку); касание карточки открывает страницу приёма.
 */
@Composable
private fun DoseCard(
	item: DoseItem,
	index: Int,
	count: Int,
	canMark: Boolean,
	onMark: (PlannedDose, DoseStatus?) -> Unit,
	onOpen: (PlannedDose) -> Unit,
	modifier: Modifier,
) {
	val colors = MaterialTheme.colorScheme
	val dose = item.dose
	val state = item.state
	val snoozedUntil = dose.event?.snoozedUntil.takeIf { state == DoseState.SNOOZED }
	// Первая строка — время по графику; куда отложено, сказано в строке состояния
	val time = formatTime(dose.plannedAt.toLocalDateTime().toLocalTime())
	val snoozedTime = snoozedUntil?.let { formatTime(it.toLocalDateTime().toLocalTime()) }
	val amount = dose.event?.dosage?.takeIf { state == DoseState.TAKEN } ?: dose.schedule.dosage
	val dosage = "${formatAmount(amount)} ${stringResource(doseUnitRes(dose.schedule.dosageUnit))}"
	val timing = dose.schedule.timingNote.takeIf { it != TimingNote.BY_TIME }?.let {
		if (it == TimingNote.OTHER) dose.schedule.note.takeIf { n -> n.isNotBlank() } else stringResource(timingLabel(it))
	}
	val stateText = when (state) {
		DoseState.TAKEN -> stringResource(R.string.dose_taken, formatTime(dose.event!!.takenAt.toLocalDateTime().toLocalTime()))
		DoseState.SNOOZED -> stringResource(R.string.dose_snoozed_until, snoozedTime ?: time)
		DoseState.SKIPPED -> stringResource(R.string.dose_skipped)
		DoseState.MISSED -> stringResource(R.string.dose_missed)
		DoseState.DUE -> stringResource(R.string.dose_due)
		DoseState.UPCOMING -> null
	}
	// «Пора принять» — тёплый оттенок ошибки, смешанный с фоном карточки: заметно, но не кричит (особенно в тёмной теме)
	val container = when (state) {
		DoseState.DUE -> lerp(colors.surfaceContainer, colors.errorContainer, 0.55f)
		else -> colors.surfaceContainer
	}
	val content = colors.onSurface
	val secondary = colors.onSurfaceVariant
	val stateColor = when (state) {
		DoseState.TAKEN -> SuccessGreen
		DoseState.SKIPPED, DoseState.MISSED -> colors.error
		DoseState.DUE -> colors.error
		else -> colors.onSurfaceVariant
	}
	val faded = state == DoseState.TAKEN || state == DoseState.SKIPPED || state == DoseState.MISSED
	SegmentedListItem(
		onClick = { if (canMark) onOpen(dose) },
		shapes = ListItemDefaults.segmentedShapes(index, count),
		colors = ListItemDefaults.segmentedColors(containerColor = container),
		modifier = modifier,
		leadingContent = { MedicationIcon(dose.medication, Modifier.graphicsLayer { alpha = if (faded) 0.6f else 1f }) },
		supportingContent = {
			Column {
				Text(
					listOfNotNull(time, dosage, timing).joinToString(" · "),
					style = MaterialTheme.typography.bodyMedium,
					color = secondary,
					maxLines = 1,
					overflow = TextOverflow.Ellipsis,
				)
				if (stateText != null) Text(stateText, style = MaterialTheme.typography.labelLarge, color = stateColor)
			}
		},
		trailingContent = {
			val checkStatus = when (state) {
				DoseState.TAKEN -> DoseStatus.TAKEN
				DoseState.SKIPPED, DoseState.MISSED -> DoseStatus.SKIPPED
				else -> null
			}
			// в будущий день отмечать нечего: только план
			if (canMark) DoseCheckbox(status = checkStatus, onClick = { onMark(dose, if (state == DoseState.TAKEN) null else DoseStatus.TAKEN) })
		},
	) {
		Text(
			dose.medication.name,
			style = MaterialTheme.typography.titleMediumEmphasized,
			color = content,
			maxLines = 1,
			overflow = TextOverflow.Ellipsis,
		)
	}
}

/**
 * Чекбокс приёма. Ожидает — небольшой круг с обводкой. Принято — обводка исчезает, остаётся галочка основного цвета,
 * которая прорисовывается линией; при отметке значок коротко «подпрыгивает». Пропущено — крестик цвета ошибки.
 * Отмеченное состояние без фона и рамки, чтобы не выглядеть кнопкой. Нажимаемая область крупнее значка.
 * Под пальцем значок сжимается, нажатие — тактильный отклик.
 */
@Composable
private fun DoseCheckbox(status: DoseStatus?, onClick: () -> Unit) {
	val colors = MaterialTheme.colorScheme
	val haptics = rememberHaptics()
	val label = stringResource(if (status == DoseStatus.TAKEN) R.string.dose_reset else R.string.dose_take)
	val taken = status == DoseStatus.TAKEN
	val skipped = status == DoseStatus.SKIPPED || status == DoseStatus.MISSED
	val marked = taken || skipped
	val ring by animateColorAsState(if (marked) colors.outline.copy(alpha = 0f) else colors.outline, Motion.effects(), label = "dose checkbox ring")
	val check by animateFloatAsState(if (taken) 1f else 0f, tween(durationMillis = 260, delayMillis = if (taken) 60 else 0), label = "dose checkbox check")
	val cross by animateFloatAsState(if (skipped) 1f else 0f, tween(durationMillis = 260, delayMillis = if (skipped) 60 else 0), label = "dose checkbox cross")
	val interaction = remember { MutableInteractionSource() }
	val pressed by interaction.collectIsPressedAsState()
	val press by animateFloatAsState(if (pressed) 0.86f else 1f, Motion.spatialFast(), label = "dose checkbox press")
	// Отскок при отметке: коротко уменьшаемся и возвращаемся пружиной
	val pop = remember { Animatable(1f) }
	LaunchedEffect(marked) {
		if (marked) {
			pop.snapTo(0.8f)
			pop.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = Spring.StiffnessMedium))
		}
	}
	val checkColor = SuccessGreen
	val crossColor = colors.error
	val checkPath = remember { Path() }
	val segment = remember { Path() }
	val measure = remember { PathMeasure() }
	Box(
		Modifier
			.size(40.dp)
			.clip(CircleShape)
			.clickable(interactionSource = interaction, indication = null, role = Role.Checkbox) { haptics.confirm(); onClick() }
			.semantics { contentDescription = label },
		contentAlignment = Alignment.Center,
	) {
		Box(
			Modifier
				.size(28.dp)
				.graphicsLayer {
					val s = press * pop.value
					scaleX = s
					scaleY = s
				}
				.border(2.dp, ring, CircleShape)
				.drawBehind {
					// Галочка и крестик одного размера (квадрат 20–80% стороны) и одной толщины; рисуются частью по прогрессу
					val stroke = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
					if (check > 0f) {
						checkPath.reset()
						checkPath.moveTo(size.width * 0.2f, size.height * 0.54f)
						checkPath.lineTo(size.width * 0.4f, size.height * 0.74f)
						checkPath.lineTo(size.width * 0.8f, size.height * 0.28f)
						measure.setPath(checkPath, false)
						segment.reset()
						measure.getSegment(0f, measure.length * check, segment, true)
						drawPath(segment, checkColor, style = stroke)
					}
					if (cross > 0f) {
						val w = size.width
						val h = size.height
						val w1 = Offset(w * 0.25f, h * 0.25f)
						val w2 = Offset(w * 0.75f, h * 0.75f)
						val w3 = Offset(w * 0.75f, h * 0.25f)
						val w4 = Offset(w * 0.25f, h * 0.75f)
						drawLine(crossColor, w1, androidx.compose.ui.geometry.lerp(w1, w2, cross), stroke.width, StrokeCap.Round)
						drawLine(crossColor, w3, androidx.compose.ui.geometry.lerp(w3, w4, cross), stroke.width, StrokeCap.Round)
					}
				},
			contentAlignment = Alignment.Center,
		) {}
	}
}

@Composable
private fun ManualDoseRow(
	event: DoseEvent,
	medication: Medication?,
	index: Int,
	count: Int,
	onEdit: (DoseEvent) -> Unit,
	onDelete: (DoseEvent) -> Unit,
	modifier: Modifier,
) {
	val haptics = rememberHaptics()
	var menu by remember { mutableStateOf(false) }
	val time = formatTime(event.takenAt.toLocalDateTime().toLocalTime())
	val unit = medication?.let { stringResource(doseUnitRes(it.unit)) }.orEmpty()
	val dosage = event.dosage?.let { listOf(formatAmount(it), unit).joinToString(" ").trim() }
	SegmentedListItem(
		onClick = { onEdit(event) },
		onLongClick = { haptics.longPress(); menu = true },
		onLongClickLabel = stringResource(R.string.actions),
		shapes = ListItemDefaults.segmentedShapes(index, count),
		colors = rowColors(),
		modifier = modifier,
		leadingContent = { if (medication != null) MedicationIcon(medication) else ItemIcon(ActionIcons.medication) },
		supportingContent = {
			Text(
				listOfNotNull(stringResource(R.string.dose_manual_at, time), dosage).joinToString(" · "),
				maxLines = 1,
				overflow = TextOverflow.Ellipsis,
			)
		},
		trailingContent = {
			RowActions(
				groups = listOf(
					listOf(MenuAction(stringResource(R.string.edit), Icons.Default.Edit) { onEdit(event) }),
					listOf(MenuAction(stringResource(R.string.delete), Icons.Default.Delete, destructive = true) { onDelete(event) }),
				),
				open = menu,
				onOpenChange = { menu = it },
			)
		},
	) {
		Text(medication?.name ?: stringResource(R.string.medication_deleted), style = MaterialTheme.typography.titleMediumEmphasized)
	}
}

/** Плановое измерение: время, название вида и состояние. Касание открывает ввод значения. */
@Composable
private fun MeasurementRow(
	slot: MeasurementSlot,
	type: RecordType?,
	index: Int,
	count: Int,
	now: LocalDateTime,
	canMark: Boolean,
	onOpen: (MeasurementSlot) -> Unit,
	modifier: Modifier,
) {
	val colors = MaterialTheme.colorScheme
	val due = !slot.done && !slot.moment.isAfter(now)
	val state = when {
		slot.done -> stringResource(R.string.measurement_done)
		due -> stringResource(R.string.measurement_due)
		else -> null
	}
	SegmentedListItem(
		onClick = { if (canMark && !slot.done) onOpen(slot) },
		shapes = ListItemDefaults.segmentedShapes(index, count),
		colors = ListItemDefaults.segmentedColors(containerColor = if (due) lerp(colors.surfaceContainer, colors.errorContainer, 0.55f) else colors.surfaceContainer),
		modifier = modifier,
		leadingContent = { if (type != null) ItemIcon(recordIcon(type)) else ItemIcon(Icons.Default.Event) },
		supportingContent = {
			Column {
				Text(formatTime(slot.moment.toLocalTime()), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
				if (state != null) Text(state, style = MaterialTheme.typography.labelLarge, color = if (slot.done) SuccessGreen else colors.error)
			}
		},
		trailingContent = {
			if (slot.done) Icon(Icons.Default.Check, contentDescription = null, tint = SuccessGreen)
			else if (canMark) Icon(Icons.Default.Add, contentDescription = stringResource(R.string.fab_add_record), tint = colors.primary)
		},
	) {
		Text(type?.name.orEmpty(), style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
	}
}

/**
 * Отметки дня внизу «Дневника»: карточка с заголовком и кнопкой «Добавить», капсулами отмеченного (касание открывает список
 * отметок, прокрученный к этой капсуле) и, для женского профиля, строкой цикла со входом в календарь месячных.
 */
@Composable
private fun SymptomsSection(
	symptoms: List<SymptomEntry>,
	canEdit: Boolean,
	onOpenMark: (String?) -> Unit,
	cycle: CycleInfo?,
	showCycle: Boolean,
	onOpenCycle: () -> Unit,
	modifier: Modifier,
) {
	val colors = MaterialTheme.colorScheme
	Surface(shape = MaterialTheme.shapes.extraLarge, color = colors.surfaceContainer, modifier = modifier.fillMaxWidth().padding(top = 12.dp)) {
		Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
			Row(verticalAlignment = Alignment.CenterVertically) {
				Text(stringResource(R.string.section_symptoms), style = MaterialTheme.typography.titleMediumEmphasized, modifier = Modifier.weight(1f))
				if (canEdit) {
					TextButton(onClick = { onOpenMark(null) }, shapes = ButtonDefaults.shapes()) {
						Icon(ActionIcons.add, contentDescription = null, modifier = Modifier.size(18.dp))
						Spacer(Modifier.width(6.dp))
						Text(stringResource(R.string.mark_add_short))
					}
				}
			}
			if (symptoms.isEmpty()) {
				Text(stringResource(R.string.marks_empty_hint), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
			} else {
				FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
					symptoms.forEach { entry ->
						val symptom = Symptoms.find(entry.key)
						SymptomChip(
							entry.key,
							selected = true,
							category = symptom?.category ?: SymptomCategory.GENERAL,
							// Касание открывает список отметок, прокрученный к этой капсуле; снять отметку можно там
							onClick = if (canEdit) ({ onOpenMark(entry.key) }) else null,
							count = entry.count,
						)
					}
				}
			}
			if (showCycle) {
				HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.5f))
				Row(
					Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(onClick = onOpenCycle).padding(vertical = 6.dp),
					verticalAlignment = Alignment.CenterVertically,
					horizontalArrangement = Arrangement.spacedBy(12.dp),
				) {
					Icon(Icons.Default.WaterDrop, contentDescription = null, tint = colors.error, modifier = Modifier.size(20.dp))
					Text(
						cycle?.let { cycleSummary(it) } ?: stringResource(R.string.cycle_start_hint),
						style = MaterialTheme.typography.bodyMedium,
						color = if (cycle == null) colors.onSurface else colors.onSurfaceVariant,
						modifier = Modifier.weight(1f),
					)
					Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = stringResource(R.string.cycle_open), tint = colors.onSurfaceVariant)
				}
			}
		}
	}
}

/** «День 12 · следующие месячные через 16 дн.» одной строкой. */
@Composable
private fun cycleSummary(cycle: CycleInfo): String {
	val next = when {
		cycle.daysUntilNext > 0 -> stringResource(R.string.cycle_next_in, cycle.daysUntilNext)
		cycle.daysUntilNext == 0 -> stringResource(R.string.cycle_next_today)
		else -> stringResource(R.string.cycle_late, -cycle.daysUntilNext)
	}
	return stringResource(R.string.cycle_day, cycle.day) + " · " + next
}

/** Месяц целиком под лентой: выбор дня касанием; для женского профиля мелким числом — день цикла. */
@Composable
private fun MonthGrid(selected: LocalDate, today: LocalDate, cycleDay: ((LocalDate) -> Int?)?, onPick: (LocalDate) -> Unit) {
	val colors = MaterialTheme.colorScheme
	var month by remember(selected) { mutableStateOf(YearMonth.from(selected)) }
	val from = month.atDay(1)
	val cells: List<LocalDate?> = List(from.dayOfWeek.value - 1) { null } + generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(month.atEndOfMonth()) }.toList()
	Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 8.dp)) {
		Row(verticalAlignment = Alignment.CenterVertically) {
			IconButton(onClick = { month = month.minusMonths(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = stringResource(R.string.summary_prev)) }
			Text(
				month.month.getDisplayName(TextStyle.FULL_STANDALONE, Locale.getDefault()).replaceFirstChar { it.titlecase(Locale.getDefault()) } + " " + month.year,
				style = MaterialTheme.typography.titleMediumEmphasized,
				textAlign = androidx.compose.ui.text.style.TextAlign.Center,
				modifier = Modifier.weight(1f),
			)
			IconButton(onClick = { month = month.plusMonths(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = stringResource(R.string.summary_next)) }
		}
		Row {
			(1..7).forEach { n ->
				Text(
					java.time.DayOfWeek.of(n).getDisplayName(TextStyle.SHORT, Locale.getDefault()),
					style = MaterialTheme.typography.labelSmall,
					color = colors.onSurfaceVariant,
					textAlign = androidx.compose.ui.text.style.TextAlign.Center,
					modifier = Modifier.weight(1f),
				)
			}
		}
		cells.chunked(7).forEach { week ->
			Row {
				week.forEach { date ->
					Box(Modifier.weight(1f).padding(2.dp), contentAlignment = Alignment.Center) {
						if (date != null) {
							val isSelected = date == selected
							Column(
								Modifier
									.fillMaxWidth()
									.clip(MaterialTheme.shapes.large)
									.background(if (isSelected) colors.primary else colors.surface.copy(alpha = 0f))
									.then(if (date == today && !isSelected) Modifier.border(2.dp, colors.primary, MaterialTheme.shapes.large) else Modifier)
									.clickable { onPick(date) }
									.padding(vertical = 4.dp),
								horizontalAlignment = Alignment.CenterHorizontally,
							) {
								Text(
									date.dayOfMonth.toString(),
									style = MaterialTheme.typography.titleSmall,
									color = if (isSelected) colors.onPrimary else if (date.isAfter(today)) colors.onSurfaceVariant else colors.onSurface,
								)
								if (cycleDay != null) {
									Text(
										cycleDay(date)?.toString().orEmpty().ifEmpty { " " },
										fontSize = 9.sp,
										lineHeight = 10.sp,
										color = if (isSelected) colors.onPrimary else colors.tertiary,
										maxLines = 1,
									)
								}
							}
						}
					}
				}
				repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
			}
		}
	}
}
