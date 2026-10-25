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
import com.example.openhealth.domain.DoseEvent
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
			val taken = plan.count { it.event?.status == DoseStatus.TAKEN }
			val done = plan.count { it.event != null }
			val visible = if (showDone) plan else plan.filter { it.event == null }
			LazyColumn(
				Modifier.fillMaxSize(),
				contentPadding = listPadding(padding),
				verticalArrangement = Arrangement.spacedBy(12.dp),
			) {
				if (plan.isNotEmpty()) {
					item(key = "progress") { DayProgress(taken = taken, total = plan.size) }
					item(key = "toggle") {
						Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
							FilterChip(
								selected = showDone,
								onClick = { showDone = !showDone },
								label = { Text(stringResource(R.string.today_show_done, done)) },
							)
						}
					}
				}
				if (due.isNotEmpty()) {
					item(key = "due") { SectionHeader(stringResource(R.string.today_records_due)) }
					itemsIndexed(due, key = { _, type -> "due-${type.id}" }) { index, type ->
						DueRecordRow(type, index, due.size, onRecordDue, Modifier.animateItem())
					}
				}
				if (visible.isNotEmpty()) {
					item(key = "planned") { SectionHeader(stringResource(R.string.today_planned)) }
					itemsIndexed(visible, key = { _, dose -> "${dose.schedule.id}@${dose.plannedAt}" }) { _, dose ->
						DoseCard(dose = dose, onMark = onMark, onOpen = onOpenDose, modifier = Modifier.animateItem())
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

/** Прогресс дня: сколько приёмов принято из запланированных. */
@Composable
private fun DayProgress(taken: Int, total: Int) {
	Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
		Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
			Text(stringResource(R.string.today_progress, taken, total), style = MaterialTheme.typography.titleMediumEmphasized)
			LinearProgressIndicator(
				progress = { if (total == 0) 0f else taken.toFloat() / total },
				modifier = Modifier.fillMaxWidth(),
			)
		}
	}
}

/** Карточка приёма по графику: иконка формы, название, время и дозировка. Круг справа отмечает «принял»; касание карточки открывает страницу приёма. */
@Composable
private fun DoseCard(dose: PlannedDose, onMark: (PlannedDose, DoseStatus?) -> Unit, onOpen: (PlannedDose) -> Unit, modifier: Modifier) {
	val status = dose.event?.status
	val time = formatTime(dose.plannedAt.toLocalDateTime().toLocalTime())
	val dosage = listOf(formatAmount(dose.schedule.dosage), stringResource(doseUnitRes(dose.schedule.dosageUnit))).joinToString(" ")
	val stateText = when (status) {
		DoseStatus.TAKEN -> stringResource(R.string.dose_taken, formatTime(dose.event!!.takenAt.toLocalDateTime().toLocalTime()))
		DoseStatus.SKIPPED -> stringResource(R.string.dose_skipped)
		else -> stringResource(R.string.dose_pending)
	}
	Surface(
		onClick = { onOpen(dose) },
		shape = MaterialTheme.shapes.extraLarge,
		color = MaterialTheme.colorScheme.surfaceContainer,
		modifier = modifier.fillMaxWidth(),
	) {
		Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
			ItemIcon(formIcon(dose.medication.form), Modifier.size(44.dp))
			Column(Modifier.weight(1f)) {
				Text(dose.medication.name, style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
				Text(
					listOf(time, dosage).filter { it.isNotBlank() }.joinToString(" · "),
					style = MaterialTheme.typography.bodySmall,
					color = MaterialTheme.colorScheme.onSurfaceVariant,
					maxLines = 1,
					overflow = TextOverflow.Ellipsis,
				)
				Text(
					stateText,
					style = MaterialTheme.typography.labelMedium,
					color = when (status) {
						DoseStatus.TAKEN -> MaterialTheme.colorScheme.primary
						DoseStatus.SKIPPED -> MaterialTheme.colorScheme.error
						else -> MaterialTheme.colorScheme.onSurfaceVariant
					},
				)
			}
			DoseCheckbox(status = status, onClick = { onMark(dose, if (status == DoseStatus.TAKEN) null else DoseStatus.TAKEN) })
		}
	}
}

/**
 * Круглый чекбокс приёма: пусто — ожидает, заполнен с галочкой — принято, заполнен с крестиком — пропущено.
 * Заполнение и крестик анимируются. Нажимается только сам круг.
 */
@Composable
private fun DoseCheckbox(status: DoseStatus?, onClick: () -> Unit) {
	val colors = MaterialTheme.colorScheme
	val fill by animateColorAsState(
		targetValue = when (status) {
			DoseStatus.TAKEN -> colors.primary
			DoseStatus.SKIPPED -> colors.error
			else -> colors.surfaceContainer
		},
		animationSpec = Motion.effects(),
		label = "dose checkbox fill",
	)
	val ring by animateColorAsState(
		targetValue = if (status == null) colors.outline else fill,
		animationSpec = Motion.effects(),
		label = "dose checkbox ring",
	)
	val pop by animateFloatAsState(targetValue = if (status == null) 0.92f else 1f, animationSpec = Motion.spatial(), label = "dose checkbox pop")
	Box(
		Modifier
			.size(44.dp)
			.graphicsLayer { scaleX = pop; scaleY = pop }
			.clip(CircleShape)
			.background(fill)
			.border(2.dp, ring, CircleShape)
			.clickable(role = Role.Checkbox, onClick = onClick),
		contentAlignment = Alignment.Center,
	) {
		AnimatedContent(targetState = status, label = "dose checkbox icon") { shown ->
			when (shown) {
				DoseStatus.TAKEN -> Icon(Icons.Default.Check, contentDescription = null, tint = colors.onPrimary)
				DoseStatus.SKIPPED -> Icon(Icons.Default.Close, contentDescription = null, tint = colors.onError)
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
