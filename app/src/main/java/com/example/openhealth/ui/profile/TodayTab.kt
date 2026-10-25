@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.profile

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import com.example.openhealth.ui.theme.Motion
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.domain.DoseActions
import com.example.openhealth.domain.DoseEvent
import com.example.openhealth.domain.MissedDoses
import java.time.LocalDateTime
import java.time.LocalTime
import com.example.openhealth.domain.DoseStatus
import com.example.openhealth.domain.Medication
import com.example.openhealth.domain.RecordType
import com.example.openhealth.ui.common.ActionIcons
import com.example.openhealth.ui.common.ContentWidth
import com.example.openhealth.ui.common.EmptyState
import com.example.openhealth.ui.common.ItemIcon
import com.example.openhealth.ui.common.LoadingPane
import com.example.openhealth.ui.common.MenuAction
import com.example.openhealth.ui.common.RowActions
import com.example.openhealth.ui.common.SectionHeader
import com.example.openhealth.ui.common.TooltipIconButton
import com.example.openhealth.ui.common.formatAmount
import com.example.openhealth.ui.common.formatTime
import com.example.openhealth.ui.common.listPadding
import com.example.openhealth.ui.common.rememberHaptics
import com.example.openhealth.ui.common.rowColors
import com.example.openhealth.ui.common.toLocalDateTime

/**
 * Вкладка «Сегодня»: прогресс дня, приёмы карточками с состоянием, выполненные — под переключателем,
 * записи, которые пора внести, и ручные отметки «выпил». Касание приёма открывает страницу приёма.
 */
@Composable
fun TodayTab(
	plan: List<PlannedDose>?,
	manual: List<DoseEvent>?,
	medications: Map<String, Medication>,
	padding: PaddingValues,
	onMark: (PlannedDose, DoseStatus?) -> Unit,
	onOpenDose: (PlannedDose) -> Unit,
	onEditDose: (DoseEvent) -> Unit,
	onDeleteDose: (DoseEvent) -> Unit,
	/** Виды, по которым сегодня пора сделать запись (напоминания о записи). */
	dueRecords: List<RecordType>? = null,
	onRecordDue: (RecordType) -> Unit = {},
	/** Ночной порог профиля: приём без отметки, просроченный по нему, показывается как пропущенный. */
	nightThreshold: LocalTime? = null,
) {
	val manualDoses = manual.orEmpty()
	val due = dueRecords.orEmpty()
	var showDone by rememberSaveable { mutableStateOf(false) }
	when {
		plan == null -> LoadingPane(padding)
		plan.isEmpty() && manualDoses.isEmpty() && due.isEmpty() -> ContentWidth {
			EmptyState(
				icon = Icons.Default.Event,
				title = stringResource(R.string.today_empty_title),
				text = stringResource(R.string.today_empty_text),
				modifier = Modifier.padding(padding),
			)
		}
		else -> ContentWidth {

			val done = plan.count { it.event?.status == DoseStatus.TAKEN || it.event?.status == DoseStatus.SKIPPED }
			// Пропущенные (по порогу или отмеченные так) остаются в списке: их не «выполнили»
			val visible = if (showDone) plan else plan.filter {
					it.event == null || it.event.status == DoseStatus.MISSED || it.event.status == DoseStatus.SNOOZED
				}
			LazyColumn(
				Modifier.fillMaxSize(),
				contentPadding = listPadding(padding),
				verticalArrangement = Arrangement.spacedBy(12.dp),
			) {
				if (due.isNotEmpty()) {
					item(key = "due") { SectionHeader(stringResource(R.string.today_records_due)) }
					itemsIndexed(due, key = { _, type -> "due-${type.id}" }) { index, type ->
						DueRecordRow(type, index, due.size, onRecordDue, Modifier.animateItem())
					}
				}
				if (visible.isNotEmpty()) {
					item(key = "planned") { SectionHeader(stringResource(R.string.today_planned)) }
					itemsIndexed(visible, key = { _, dose -> "${dose.schedule.id}@${dose.plannedAt}" }) { _, dose ->
						DoseCard(dose = dose, cutoff = nightThreshold ?: LocalTime.of(5, 0), onMark = onMark, onOpen = onOpenDose, modifier = Modifier.animateItem())
					}
				}
				// Выполненные прячутся по умолчанию; переключатель — текстовой кнопкой внизу списка
				if (done > 0) {
					item(key = "done-toggle") {
						TextButton(
							onClick = { showDone = !showDone },
							shapes = ButtonDefaults.shapes(),
							modifier = Modifier.fillMaxWidth(),
						) {
							Text(stringResource(if (showDone) R.string.today_hide_done else R.string.today_show_done, done))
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
			}
		}
	}
}

/**
 * Карточка приёма. Не отмеченный приём после своего времени — «Пора принять» (красный). Если порог ночи прошёл
 * без отметки или приём отмечен как пропущенный — «Пропущено» (серый, с красным крестиком).
 * Круг справа отмечает «принял» только при нажатии на сам круг; касание карточки открывает страницу приёма.
 */
@Composable
private fun DoseCard(
	dose: PlannedDose,
	cutoff: LocalTime,
	onMark: (PlannedDose, DoseStatus?) -> Unit,
	onOpen: (PlannedDose) -> Unit,
	modifier: Modifier,
) {
	val colors = MaterialTheme.colorScheme
	val status = dose.event?.status
	val now = LocalDateTime.now()
	val planned = dose.plannedAt.toLocalDateTime()
	val missed = status == DoseStatus.MISSED || (status == null && !MissedDoses.isPending(planned, now, cutoff))
	val overdue = status == null && !missed && System.currentTimeMillis() >= dose.plannedAt
	// Отложенный приём показывает отложенное время, остальные — плановое
		val snoozedUntil = dose.event?.snoozedUntil.takeIf { status == DoseStatus.SNOOZED }
		val time = formatTime(DoseActions.displayAt(dose.plannedAt, snoozedUntil).toLocalDateTime().toLocalTime())
	val dosage = listOf(formatAmount(dose.schedule.dosage), stringResource(doseUnitRes(dose.schedule.dosageUnit))).joinToString(" ")
	val stateText = when {
		status == DoseStatus.TAKEN -> stringResource(R.string.dose_taken, formatTime(dose.event!!.takenAt.toLocalDateTime().toLocalTime()))
		// Нейтральный цвет: отсрочка — не просрочка
			status == DoseStatus.SNOOZED -> stringResource(R.string.dose_snoozed_until, time)
			missed -> stringResource(R.string.dose_skipped)
		overdue -> stringResource(R.string.dose_due)
		status == DoseStatus.SKIPPED -> stringResource(R.string.dose_skipped)
		else -> stringResource(R.string.dose_pending)
	}
	val container = when {
		overdue -> colors.errorContainer
		missed -> colors.surfaceVariant
		else -> colors.surfaceContainer
	}
	val secondary = if (overdue) colors.onErrorContainer else colors.onSurfaceVariant
	val stateColor = when {
		status == DoseStatus.TAKEN -> colors.primary
		missed || status == DoseStatus.SKIPPED -> colors.error
		overdue -> colors.onErrorContainer
		else -> colors.onSurfaceVariant
	}
	Surface(
		onClick = { onOpen(dose) },
		shape = MaterialTheme.shapes.extraLarge,
		color = container,
		modifier = modifier.fillMaxWidth(),
	) {
		Row(
			Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(14.dp),
		) {
			ItemIcon(formIcon(dose.medication.form), Modifier.size(48.dp))
			Column(Modifier.weight(1f)) {
				Text(
					dose.medication.name,
					style = MaterialTheme.typography.titleMediumEmphasized,
					color = if (overdue) colors.onErrorContainer else colors.onSurface,
					maxLines = 1,
					overflow = TextOverflow.Ellipsis,
				)
				Text(
					listOf(time, dosage).filter { it.isNotBlank() }.joinToString(" · "),
					style = MaterialTheme.typography.bodySmall,
					color = secondary,
					maxLines = 1,
					overflow = TextOverflow.Ellipsis,
				)
				Text(stateText, style = MaterialTheme.typography.labelLarge, color = stateColor)
			}
			val checkStatus = if (missed && status == null) DoseStatus.SKIPPED else status
			DoseCheckbox(status = checkStatus, onClick = { onMark(dose, if (status == DoseStatus.TAKEN) null else DoseStatus.TAKEN) })
		}
	}
}

/**
 * Крупный круглый чекбокс приёма. Пусто — ожидает; мягкая заливка с галочкой — принято; с крестиком —
 * пропущено (в том числе просроченное по порогу). Заливка и значок меняются плавно. Нажимается только сам круг.
 */
@Composable
private fun DoseCheckbox(status: DoseStatus?, onClick: () -> Unit) {
	val colors = MaterialTheme.colorScheme
	val fill by animateColorAsState(
		targetValue = when (status) {
			DoseStatus.TAKEN -> colors.primaryContainer
			DoseStatus.SKIPPED, DoseStatus.MISSED -> colors.errorContainer
			else -> colors.surface
		},
		animationSpec = Motion.effects(),
		label = "dose checkbox fill",
	)
	val ring by animateColorAsState(
		targetValue = when (status) {
			DoseStatus.TAKEN -> colors.primary
			DoseStatus.SKIPPED, DoseStatus.MISSED -> colors.error
			else -> colors.outline
		},
		animationSpec = Motion.effects(),
		label = "dose checkbox ring",
	)
	val pop by animateFloatAsState(targetValue = if (status == null) 0.94f else 1f, animationSpec = Motion.spatial(), label = "dose checkbox pop")
	Box(
		Modifier
			.size(52.dp)
			.graphicsLayer { scaleX = pop; scaleY = pop }
			.clip(CircleShape)
			.background(fill)
			.border(2.dp, ring, CircleShape)
			.clickable(role = Role.Checkbox, onClick = onClick),
		contentAlignment = Alignment.Center,
	) {
		AnimatedContent(targetState = status, label = "dose checkbox icon") { shown ->
			when (shown) {
				DoseStatus.TAKEN -> Icon(Icons.Default.Check, contentDescription = null, tint = colors.onPrimaryContainer, modifier = Modifier.size(28.dp))
				DoseStatus.SKIPPED, DoseStatus.MISSED -> Icon(Icons.Default.Close, contentDescription = null, tint = colors.onErrorContainer, modifier = Modifier.size(26.dp))
				else -> Spacer(Modifier.size(0.dp))
			}
		}
	}
}

/** Напоминание о записи: касание открывает ввод значения вида. */
@Composable
private fun DueRecordRow(type: RecordType, index: Int, count: Int, onOpen: (RecordType) -> Unit, modifier: Modifier) {
	SegmentedListItem(
		onClick = { onOpen(type) },
		shapes = ListItemDefaults.segmentedShapes(index, count),
		colors = rowColors(),
		modifier = modifier,
		leadingContent = { ItemIcon(recordIcon(type)) },
		supportingContent = {
			Text(stringResource(R.string.today_record_due_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
		},
	) {
		Text(type.name, style = MaterialTheme.typography.titleMediumEmphasized)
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
		leadingContent = { ItemIcon(Icons.Default.Medication) },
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
