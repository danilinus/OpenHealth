@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.profile

import kotlin.math.roundToInt
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.draw.drawBehind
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
	onEditDose: (DoseEvent) -> Unit,
	onDeleteDose: (DoseEvent) -> Unit,
	onEditRecord: (RecordEntry) -> Unit,
	onDeleteRecord: (RecordEntry) -> Unit,
	/** Виды, по которым сегодня пора сделать запись (напоминания о записи). */
	dueRecords: List<RecordType>? = null,
	onRecordDue: (RecordType) -> Unit = {},
	/** Ночной порог профиля: приём без отметки после него считается пропущенным. */
	nightThreshold: LocalTime? = null,
) {
	if (plan == null || day == null || today == null || records == null) {
		LoadingPane(padding)
		return
	}
	val manualDoses = manual.orEmpty()
	val due = if (day == today) dueRecords.orEmpty() else emptyList()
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
			DateStrip(selected = day, today = today, onSelect = onSelectDay)
			LazyColumn(
				Modifier.fillMaxSize(),
				contentPadding = listPadding(PaddingValues(bottom = padding.calculateBottomPadding())),
				verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
			) {
				if (items.isEmpty() && manualDoses.isEmpty() && records.isEmpty() && due.isEmpty()) {
					item(key = "empty") {
						EmptyState(
							icon = Icons.Default.Event,
							title = stringResource(if (day == today) R.string.today_empty_title else R.string.day_empty_title),
							text = stringResource(if (day == today) R.string.today_empty_text else R.string.day_empty_text),
						)
					}
				}
				if (due.isNotEmpty()) {
					item(key = "due") { SectionHeader(stringResource(R.string.today_records_due)) }
					itemsIndexed(due, key = { _, type -> "due-${type.id}" }) { index, type ->
						DueRecordRow(type, index, due.size, onRecordDue, Modifier.animateItem())
					}
				}
				doseGroup(R.string.today_due_now, "active", active, canMark, onMark, onOpenDose)
				doseGroup(if (day == today) R.string.today_later else R.string.today_planned, "later", later, canMark, onMark, onOpenDose)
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
private fun DateStrip(selected: LocalDate, today: LocalDate, onSelect: (LocalDate) -> Unit) {
	val colors = MaterialTheme.colorScheme
	val haptics = rememberHaptics()
	val first = remember(today) { today.minusDays(STRIP_DAYS_BACK) }
	val count = (STRIP_DAYS_BACK + STRIP_DAYS_FORWARD + 1).toInt()
	val selectedIndex = ChronoUnit.DAYS.between(first, selected).toInt().coerceIn(0, count - 1)
	val state = rememberLazyListState(initialFirstVisibleItemIndex = (selectedIndex - 3).coerceAtLeast(0))
	// Выбор дня вне видимой части (например, «Сегодня») прокручивает к нему
	LaunchedEffect(selectedIndex) {
		val visible = state.layoutInfo.visibleItemsInfo
		if (visible.none { it.index == selectedIndex }) state.animateScrollToItem((selectedIndex - 3).coerceAtLeast(0))
	}
	val title = selected.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault()))
		.replaceFirstChar { it.titlecase(Locale.getDefault()) }
	Column(Modifier.fillMaxWidth()) {
		Row(
			Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp).height(40.dp),
			verticalAlignment = Alignment.CenterVertically,
		) {
			Text(title, style = MaterialTheme.typography.titleMediumEmphasized, modifier = Modifier.weight(1f))
			if (selected != today) {
				TextButton(onClick = { haptics.tick(); onSelect(today) }, shapes = ButtonDefaults.shapes()) {
					Text(stringResource(R.string.day_today))
				}
			}
		}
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
) {
	if (items.isEmpty()) return
	item(key = "group-$key") { SectionHeader(stringResource(title), modifier = Modifier.animateItem()) }
	itemsIndexed(items, key = { _, item -> item.key }) { index, item ->
		DoseCard(item, index, items.size, canMark, onMark, onOpen, Modifier.animateItem())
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
	val time = formatTime(DoseActions.displayAt(dose.plannedAt, snoozedUntil).toLocalDateTime().toLocalTime())
	val amount = dose.event?.dosage?.takeIf { state == DoseState.TAKEN } ?: dose.schedule.dosage
	val dosage = "${formatAmount(amount)} ${stringResource(doseUnitRes(dose.schedule.dosageUnit))}"
	val timing = dose.schedule.timingNote.takeIf { it != TimingNote.BY_TIME }?.let {
		if (it == TimingNote.OTHER) dose.schedule.note.takeIf { n -> n.isNotBlank() } else stringResource(timingLabel(it))
	}
	val stateText = when (state) {
		DoseState.TAKEN -> stringResource(R.string.dose_taken, formatTime(dose.event!!.takenAt.toLocalDateTime().toLocalTime()))
		DoseState.SNOOZED -> stringResource(R.string.dose_snoozed_until, time)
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
		DoseState.TAKEN -> colors.primary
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
 * Чекбокс приёма. Ожидает — ровный круг с обводкой. Принято — форма плавно становится скруглённым квадратом,
 * заливается основным цветом, а галочка прорисовывается линией; при отметке чекбокс коротко «подпрыгивает».
 * Пропущено — тот же квадрат цвета ошибки с крестиком. Под пальцем чекбокс сжимается, нажатие — тактильный отклик.
 */
@Composable
private fun DoseCheckbox(status: DoseStatus?, onClick: () -> Unit) {
	val colors = MaterialTheme.colorScheme
	val haptics = rememberHaptics()
	val label = stringResource(if (status == DoseStatus.TAKEN) R.string.dose_reset else R.string.dose_take)
	val taken = status == DoseStatus.TAKEN
	val skipped = status == DoseStatus.SKIPPED || status == DoseStatus.MISSED
	val marked = taken || skipped
	// Скругление в процентах: 50 — круг, 30 — скруглённый квадрат
	val corner by animateFloatAsState(if (marked) 30f else 50f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow), label = "dose checkbox corner")
	val fill by animateColorAsState(
		when {
			taken -> colors.primary
			skipped -> colors.errorContainer
			else -> colors.surface.copy(alpha = 0f)
		},
		Motion.effects(),
		label = "dose checkbox fill",
	)
	val ring by animateColorAsState(if (marked) fill else colors.outline, Motion.effects(), label = "dose checkbox ring")
	val check by animateFloatAsState(if (taken) 1f else 0f, tween(durationMillis = 260, delayMillis = if (taken) 60 else 0), label = "dose checkbox check")
	val interaction = remember { MutableInteractionSource() }
	val pressed by interaction.collectIsPressedAsState()
	val press by animateFloatAsState(if (pressed) 0.86f else 1f, Motion.spatialFast(), label = "dose checkbox press")
	// Отскок при отметке: коротко увеличиваемся и возвращаемся пружиной
	val pop = remember { Animatable(1f) }
	LaunchedEffect(marked) {
		if (marked) {
			pop.snapTo(0.8f)
			pop.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = Spring.StiffnessMedium))
		}
	}
	val shape = RoundedCornerShape(corner.roundToInt())
	val checkColor = colors.onPrimary
	val checkPath = remember { Path() }
	val segment = remember { Path() }
	val measure = remember { PathMeasure() }
	Box(
		Modifier
			.size(46.dp)
			.graphicsLayer {
				val s = press * pop.value
				scaleX = s
				scaleY = s
			}
			.clip(shape)
			.background(fill)
			.border(2.dp, ring, shape)
			.clickable(interactionSource = interaction, indication = null, role = Role.Checkbox) { haptics.confirm(); onClick() }
			.semantics { contentDescription = label }
			.drawBehind {
				if (check <= 0f) return@drawBehind
				// Галочка в долях размера: короткое плечо вниз, длинное вверх; рисуется частью по прогрессу
				checkPath.reset()
				checkPath.moveTo(size.width * 0.27f, size.height * 0.52f)
				checkPath.lineTo(size.width * 0.43f, size.height * 0.68f)
				checkPath.lineTo(size.width * 0.74f, size.height * 0.36f)
				measure.setPath(checkPath, false)
				segment.reset()
				measure.getSegment(0f, measure.length * check, segment, true)
				drawPath(segment, checkColor, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
			},
		contentAlignment = Alignment.Center,
	) {
		AnimatedVisibility(visible = skipped, enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut()) {
			Icon(Icons.Rounded.Close, contentDescription = null, tint = colors.onErrorContainer, modifier = Modifier.size(24.dp))
		}
	}
}

/** Напоминание о записи: касание открывает ввод значения вида. */
@Composable
private fun DueRecordRow(type: RecordType, index: Int, count: Int, onOpen: (RecordType) -> Unit, modifier: Modifier) {
	SegmentedListItem(
		onClick = { onOpen(type) },
		shapes = ListItemDefaults.segmentedShapes(index, count),
		colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
		modifier = modifier,
		leadingContent = { ItemIcon(recordIcon(type)) },
		supportingContent = {
			Text(stringResource(R.string.today_record_due_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onTertiaryContainer)
		},
	) {
		Text(type.name, style = MaterialTheme.typography.titleMediumEmphasized, color = MaterialTheme.colorScheme.onTertiaryContainer)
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
