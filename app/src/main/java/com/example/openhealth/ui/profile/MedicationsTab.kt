@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.profile

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Vaccines
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.domain.Medication
import com.example.openhealth.domain.MeasurementSchedule
import com.example.openhealth.domain.RecordType
import com.example.openhealth.ui.common.SectionHeader
import com.example.openhealth.domain.MedicationForm
import com.example.openhealth.domain.Schedule
import com.example.openhealth.domain.ScheduleCalculator
import com.example.openhealth.domain.StockCalculator
import com.example.openhealth.ui.common.ActionIcons
import com.example.openhealth.ui.common.ActionMenu
import com.example.openhealth.ui.common.ConfirmDialog
import com.example.openhealth.ui.common.ContentWidth
import com.example.openhealth.ui.common.EmptyState
import com.example.openhealth.ui.common.LoadingPane
import com.example.openhealth.ui.common.MedicationIcon
import com.example.openhealth.ui.common.MenuAction
import com.example.openhealth.ui.common.RowActions
import com.example.openhealth.ui.common.formatAmount
import com.example.openhealth.ui.common.formatDate
import com.example.openhealth.ui.common.listPadding
import com.example.openhealth.ui.common.rememberHaptics
import java.time.LocalDate

/** Срок годности считается «скоро», если до него меньше стольких дней. */
private const val EXPIRY_SOON_DAYS = 30L

/**
 * Вкладка «Лечение»: карточка на препарат — остаток с прогнозом, срок годности и графики приёма внутри, а под ними
 * измерения (вес, давление…) с графиком напоминаний. Касание шапки — правка препарата, касание графика — правка
 * графика, удержание — меню.
 */
@Composable
fun MedicationsTab(
	medications: List<Medication>?,
	schedules: List<Schedule>?,
	padding: PaddingValues,
	onAdd: () -> Unit,
	onEdit: (Medication) -> Unit,
	onDelete: (Medication) -> Unit,
	/** Касание остатка: пополнить его. */
	onRefill: (Medication) -> Unit = {},
	onAddSchedule: (Medication?) -> Unit = {},
	onEditSchedule: (Schedule) -> Unit = {},
	onDeleteSchedule: (Schedule) -> Unit = {},
	onFinishSchedule: (Schedule) -> Unit = {},
	onResumeSchedule: (Schedule) -> Unit = {},
	/** Активные виды записей; в «Измерениях» показываются только те, у которых есть график. `null` — ещё читаются. */
	measurements: List<RecordType>? = null,
	measurementSchedules: List<MeasurementSchedule>? = null,
	/** Принято приёмов по графикам (id графика → число): прогресс курса. */
	takenCounts: Map<String, Int> = emptyMap(),
	onEditMeasurement: (RecordType) -> Unit = {},
	onAddMeasurementSchedule: (RecordType) -> Unit = {},
	onEditMeasurementSchedule: (MeasurementSchedule, RecordType) -> Unit = { _, _ -> },
	onDeleteMeasurementSchedule: (MeasurementSchedule) -> Unit = {},
	onRemoveMeasurement: (RecordType) -> Unit = {},
	onDeleteMeasurement: (RecordType) -> Unit = {},
) {
	var deleting by remember { mutableStateOf<Medication?>(null) }
	val schedulesByMedication = remember(schedules) { schedules.orEmpty().groupBy { it.medicationId } }
	val measurementsByType = remember(measurementSchedules) { measurementSchedules.orEmpty().groupBy { it.typeId } }
	val scheduled = measurements?.filter { measurementsByType[it.id].orEmpty().isNotEmpty() }
	when {
		medications == null || schedules == null || measurements == null || measurementSchedules == null || scheduled == null -> LoadingPane(padding)
		medications.isEmpty() && scheduled.isEmpty() -> ContentWidth {
			EmptyState(
				icon = Icons.Default.Medication,
				title = stringResource(R.string.medications_empty_title),
				text = stringResource(R.string.medications_empty_text),
				modifier = Modifier.padding(padding),
			)
		}
		else -> ContentWidth {
			LazyColumn(
				contentPadding = listPadding(padding),
				verticalArrangement = Arrangement.spacedBy(12.dp),
			) {
				items(medications, key = { it.id }) { medication ->
					MedicationCard(
						medication = medication,
						schedules = schedulesByMedication[medication.id].orEmpty(),
						onEdit = { onEdit(medication) },
						onDelete = { deleting = medication },
						onRefill = { onRefill(medication) },
						onAddSchedule = { onAddSchedule(medication) },
						onEditSchedule = onEditSchedule,
						takenCounts = takenCounts,
						onDeleteSchedule = onDeleteSchedule,
						onFinishSchedule = onFinishSchedule,
						onResumeSchedule = onResumeSchedule,
						modifier = Modifier.animateItem(),
					)
				}
				if (scheduled.isNotEmpty()) {
					item(key = "measurements-header") { SectionHeader(stringResource(R.string.measurements_section), Modifier.animateItem()) }
					items(scheduled, key = { "m-" + it.id }) { type ->
						MeasurementCard(
							type = type,
							schedules = measurementsByType[type.id].orEmpty(),
							onEditType = if (type.builtinKey == null) ({ onEditMeasurement(type) }) else null,
							onAddSchedule = { onAddMeasurementSchedule(type) },
							onEditSchedule = { onEditMeasurementSchedule(it, type) },
							onDeleteSchedule = onDeleteMeasurementSchedule,
							onRemove = { onRemoveMeasurement(type) },
							onDelete = { onDeleteMeasurement(type) },
							modifier = Modifier.animateItem(),
						)
					}
				}
			}
		}
	}
	deleting?.let { medication ->
		ConfirmDialog(
			title = stringResource(R.string.delete_medication_title, medication.name),
			text = stringResource(R.string.delete_medication_text),
			confirmLabel = stringResource(R.string.delete),
			onConfirm = { onDelete(medication); deleting = null },
			onDismiss = { deleting = null },
		)
	}
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MedicationCard(
	medication: Medication,
	schedules: List<Schedule>,
	onEdit: () -> Unit,
	onDelete: () -> Unit,
	onRefill: () -> Unit,
	onAddSchedule: () -> Unit,
	onEditSchedule: (Schedule) -> Unit,
	onDeleteSchedule: (Schedule) -> Unit,
	onFinishSchedule: (Schedule) -> Unit,
	onResumeSchedule: (Schedule) -> Unit,
	takenCounts: Map<String, Int>,
	modifier: Modifier,
) {
	val colors = MaterialTheme.colorScheme
	val haptics = rememberHaptics()
	var menu by remember { mutableStateOf(false) }
	var archiveOpen by remember { mutableStateOf(false) }
	val (archived, active) = remember(schedules) { schedules.partition { it.finished } }
	val stock = medication.stockAmount
	val stockUnit = stringResource(doseUnitRes(medication.stockUnit))
	val resume = if (stock != null) StockCalculator.daysUntilResume(schedules, medication.stockUnit, java.time.LocalDateTime.now()) else null
	val daysLeft = stock?.let { StockCalculator.daysLeft(it, schedules, medication.stockUnit, java.time.LocalDateTime.now()) }
	val lowStock = StockCalculator.needsLowStockNotice(medication, schedules)
	val today = LocalDate.now()
	val expiry = medication.expiryDate
	val expired = expiry != null && expiry.isBefore(today)
	val expiresSoon = expiry != null && !expired && expiry.isBefore(today.plusDays(EXPIRY_SOON_DAYS))
	Surface(shape = MaterialTheme.shapes.extraLarge, color = colors.surfaceContainer, modifier = modifier.fillMaxWidth()) {
		Column {
			Row(
				Modifier
					.fillMaxWidth()
					.combinedClickable(
						onClick = onEdit,
						onLongClick = { haptics.longPress(); menu = true },
						onLongClickLabel = stringResource(R.string.actions),
					)
					.padding(start = 16.dp, top = 16.dp, bottom = 12.dp, end = 4.dp),
				verticalAlignment = Alignment.CenterVertically,
				horizontalArrangement = Arrangement.spacedBy(14.dp),
			) {
				MedicationIcon(medication, size = 52.dp)
				Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
					Text(medication.name, style = MaterialTheme.typography.titleLargeEmphasized, maxLines = 2, overflow = TextOverflow.Ellipsis)
					val details = listOfNotNull(
						stringResource(formLabel(medication.form)),
						medication.strength.takeIf { it.isNotBlank() },
					).joinToString(" · ")
					Text(details, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
				}
				RowActions(
					groups = listOf(
						listOf(
							MenuAction(stringResource(R.string.edit), Icons.Default.Edit, onClick = onEdit),
							MenuAction(stringResource(R.string.schedule_add), ActionIcons.schedule, onClick = onAddSchedule),
						),
						listOf(MenuAction(stringResource(R.string.delete), Icons.Default.Delete, destructive = true, onClick = onDelete)),
					),
					open = menu,
					onOpenChange = { menu = it },
				)
			}
			// Остаток и срок годности — плашками: заметно, но не громко
			val badges = buildList {
				if (stock != null) {
					// Остатка не хватит уже на первый приём после паузы: пауза — не нехватка, важно, когда он понадобится
					// (дни считаются с завтрашнего, поэтому до приёма через resume дней — resume - 1)
					val pause = resume != null && daysLeft == resume - 1
					val text = if (daysLeft == null || pause) {
						stringResource(R.string.med_stock, formatAmount(stock), stockUnit)
					} else {
						stringResource(R.string.med_stock_days, formatAmount(stock), stockUnit, daysLeft)
					}
					add(Triple(text, lowStock, ActionIcons.medication))
					// Сейчас пауза: вместо «хватит на 0 дн.» отдельной плашкой — когда начнётся приём
					if (pause && resume != null) {
						val whenText = when (resume) {
							1 -> stringResource(R.string.resume_tomorrow)
							2 -> stringResource(R.string.resume_day_after)
							else -> stringResource(R.string.resume_in_days, resume)
						}
						add(Triple(stringResource(R.string.med_resume, whenText), false, ActionIcons.calendar))
					}
				}
				if (expiry != null && (expired || expiresSoon)) {
					val text = stringResource(if (expired) R.string.med_expired else R.string.med_expires, formatDate(expiry))
					add(Triple(text, true, ActionIcons.calendar))
				}
			}
			if (badges.isNotEmpty()) {
				Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
					// Первая плашка — остаток (если ведётся): касание открывает пополнение
					badges.forEachIndexed { i, (text, warn, icon) -> Badge(text, warn, icon, onClick = onRefill.takeIf { i == 0 && stock != null }) }
				}
			}
			HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.5f), modifier = Modifier.padding(horizontal = 16.dp))
			active.forEach { schedule ->
				ScheduleLine(
					schedule = schedule,
					onEdit = { onEditSchedule(schedule) },
					onDelete = { onDeleteSchedule(schedule) },
					// По графику уже принимали — его завершают (история остаётся), а не удаляют
					onFinish = if ((takenCounts[schedule.id] ?: 0) > 0) ({ onFinishSchedule(schedule) }) else null,
					progress = courseProgress(schedule, takenCounts[schedule.id] ?: 0),
				)
			}
			TextButton(
				onClick = onAddSchedule,
				shapes = ButtonDefaults.shapes(),
				modifier = Modifier.padding(start = 6.dp, bottom = 6.dp),
			) {
				Icon(ActionIcons.add, contentDescription = null, modifier = Modifier.size(18.dp))
				Spacer(Modifier.width(8.dp))
				Text(stringResource(if (active.isEmpty()) R.string.schedule_add_first else R.string.schedule_add))
			}
			// Завершённые графики — тихой строкой внизу карточки, не основной контент: раскрывается касанием
			if (archived.isNotEmpty()) {
				val muted = colors.onSurfaceVariant
				Row(
					Modifier
						.padding(start = 12.dp, end = 12.dp, bottom = if (archiveOpen) 4.dp else 10.dp)
						.clip(MaterialTheme.shapes.large)
						.clickable { haptics.tick(); archiveOpen = !archiveOpen }
						.padding(horizontal = 10.dp, vertical = 6.dp),
					verticalAlignment = Alignment.CenterVertically,
					horizontalArrangement = Arrangement.spacedBy(8.dp),
				) {
					Icon(ActionIcons.archive, contentDescription = null, tint = muted.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
					Text(stringResource(R.string.schedules_archive, archived.size), style = MaterialTheme.typography.labelLarge, color = muted.copy(alpha = 0.8f))
					Icon(
						if (archiveOpen) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
						contentDescription = null,
						tint = muted.copy(alpha = 0.8f),
						modifier = Modifier.size(18.dp),
					)
				}
				AnimatedVisibility(visible = archiveOpen, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
					// Архив лежит на своей мягкой подложке: отличается от рабочих графиков и не спорит с ними
					Surface(
						shape = MaterialTheme.shapes.large,
						color = colors.surfaceContainerHighest.copy(alpha = 0.55f),
						modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
					) {
						Column(Modifier.padding(vertical = 4.dp)) {
							archived.sortedByDescending { it.finishedAt }.forEach { schedule ->
								ArchivedScheduleLine(
									schedule,
									onResume = { onResumeSchedule(schedule) },
									onDelete = if ((takenCounts[schedule.id] ?: 0) == 0) ({ onDeleteSchedule(schedule) }) else null,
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
 * Плашка под названием: остаток или срок годности; [warn] — цвет ошибки (пора купить, срок истекает). С [onClick] —
 * нажимается, справа «+».
 */
@Composable
private fun Badge(text: String, warn: Boolean, icon: ImageVector, onClick: (() -> Unit)? = null) {
	val colors = MaterialTheme.colorScheme
	val container: Color = if (warn) colors.errorContainer else colors.secondaryContainer
	val content: Color = if (warn) colors.onErrorContainer else colors.onSecondaryContainer
	val action = stringResource(R.string.stock_refill)
	Surface(
		shape = MaterialTheme.shapes.small,
		color = container,
		modifier = if (onClick == null) Modifier else Modifier.clip(MaterialTheme.shapes.small).clickable(onClickLabel = action, onClick = onClick),
	) {
		Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
			Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(16.dp))
			Spacer(Modifier.width(6.dp))
			Text(text, style = MaterialTheme.typography.labelLarge, color = content, modifier = Modifier.weight(1f, fill = false))
			if (onClick != null) {
				Spacer(Modifier.width(6.dp))
				Icon(ActionIcons.add, contentDescription = null, tint = content, modifier = Modifier.size(16.dp))
			}
		}
	}
}

/** Строка графика внутри карточки препарата: время крупно, ниже доза и период. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ScheduleLine(
	schedule: Schedule,
	onEdit: () -> Unit,
	onDelete: () -> Unit,
	showDose: Boolean = true,
	progress: String? = null,
	/** «Завершить» в меню удержания вместо «Удалить»: график уходит в архив. `null` — вместо него «Удалить». */
	onFinish: (() -> Unit)? = null,
) {
	val haptics = rememberHaptics()
	var menu by remember { mutableStateOf(false) }
	val colors = MaterialTheme.colorScheme
	Box {
		Row(
			Modifier
				.fillMaxWidth()
				.padding(horizontal = 8.dp, vertical = 2.dp)
				.clip(MaterialTheme.shapes.large)
				.combinedClickable(
					onClick = onEdit,
					onLongClick = { haptics.longPress(); menu = true },
					onLongClickLabel = stringResource(R.string.actions),
				)
				.padding(horizontal = 8.dp, vertical = 10.dp),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(12.dp),
		) {
			Icon(ActionIcons.schedule, contentDescription = null, tint = colors.primary)
			Column(Modifier.weight(1f)) {
				Text(
					scheduleTimesText(schedule),
					style = MaterialTheme.typography.titleMedium,
				)
				rotationLines(schedule).forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
				Text(scheduleDetails(schedule, showDose), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
			}
			// Принято за курс — очень мелко справа: только число (или «принято/всего»)
			if (progress != null) {
				Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
					Icon(Icons.Default.Check, contentDescription = stringResource(R.string.course_taken_description), tint = colors.onSurfaceVariant, modifier = Modifier.size(12.dp))
					Text(progress, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
				}
			}
			if (!schedule.remindersEnabled) {
				Icon(Icons.Default.NotificationsOff, contentDescription = stringResource(R.string.schedule_no_reminders), tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
			}
		}
		ActionMenu(
			expanded = menu,
			onDismiss = { menu = false },
			groups = listOf(
				listOf(MenuAction(stringResource(R.string.edit), Icons.Default.Edit, onClick = onEdit)),
				listOf(
					if (onFinish != null) {
						MenuAction(stringResource(R.string.schedule_finish), ActionIcons.archive, onClick = onFinish)
					} else {
						MenuAction(stringResource(R.string.delete), Icons.Default.Delete, destructive = true, onClick = onDelete)
					},
				),
			),
		)
	}
}

/** Завершённый график в архиве: времена, когда начат и когда завершён, доза и период. Касание или удержание — меню. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ArchivedScheduleLine(schedule: Schedule, onResume: () -> Unit, onDelete: (() -> Unit)?) {
	val haptics = rememberHaptics()
	var menu by remember { mutableStateOf(false) }
	val colors = MaterialTheme.colorScheme
	val finishedAt = schedule.finishedAt ?: return
	Box {
		Row(
			Modifier
				.fillMaxWidth()
				.padding(horizontal = 8.dp, vertical = 2.dp)
				.clip(MaterialTheme.shapes.large)
				.combinedClickable(
					onClick = { menu = true },
					onLongClick = { haptics.longPress(); menu = true },
					onLongClickLabel = stringResource(R.string.actions),
				)
				.padding(horizontal = 8.dp, vertical = 10.dp),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(12.dp),
		) {
			Icon(ActionIcons.schedule, contentDescription = null, tint = colors.onSurfaceVariant)
			Column(Modifier.weight(1f)) {
				Text(scheduleTimesText(schedule), style = MaterialTheme.typography.titleMedium, color = colors.onSurfaceVariant)
				rotationLines(schedule).forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant) }
				Text(
					stringResource(R.string.schedule_archived_period, formatDate(schedule.effectiveStart), formatDate(finishedAt.toLocalDate())),
					style = MaterialTheme.typography.bodySmall,
					color = colors.onSurfaceVariant,
				)
				Text(scheduleDetails(schedule, true), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
			}
		}
		ActionMenu(
			expanded = menu,
			onDismiss = { menu = false },
			// Удалить можно только график без принятых приёмов: иначе пропала бы история
			groups = listOfNotNull(
				listOf(MenuAction(stringResource(R.string.schedule_resume), ActionIcons.unarchive, onClick = onResume)),
				onDelete?.let { listOf(MenuAction(stringResource(R.string.delete), Icons.Default.Delete, destructive = true, onClick = it)) },
			),
		)
	}
}

/** Значок формы препарата (Material) — для мест, где нужен [ImageVector]. */
internal fun formIcon(form: MedicationForm): ImageVector = when (form) {
	MedicationForm.DROP -> Icons.Default.WaterDrop
	MedicationForm.INJECTION -> Icons.Default.Vaccines
	MedicationForm.SYRUP -> Icons.Default.Science
	else -> Icons.Default.Medication
}

/** Название формы препарата в строках. */
@StringRes
internal fun formLabel(form: MedicationForm): Int = when (form) {
	MedicationForm.TABLET -> R.string.form_tablet
	MedicationForm.CAPSULE -> R.string.form_capsule
	MedicationForm.DROP -> R.string.form_drop
	MedicationForm.INJECTION -> R.string.form_injection
	MedicationForm.SYRUP -> R.string.form_syrup
	MedicationForm.POWDER -> R.string.form_powder
	MedicationForm.OINTMENT -> R.string.form_ointment
	MedicationForm.SPRAY -> R.string.form_spray
	MedicationForm.INHALER -> R.string.form_inhaler
	MedicationForm.PATCH -> R.string.form_patch
	MedicationForm.CREAM -> R.string.form_cream
	MedicationForm.GEL -> R.string.form_gel
	MedicationForm.SERUM -> R.string.form_serum
	MedicationForm.LOZENGE -> R.string.form_lozenge
	MedicationForm.SUPPOSITORY -> R.string.form_suppository
	MedicationForm.SHAMPOO -> R.string.form_shampoo
	MedicationForm.OTHER -> R.string.form_other
}

/**
 * Сколько принято за текущий курс (действие графика): «Принято за курс: 12 из 28», если у графика есть конец, иначе
 * «Принято за курс: 12». Пока ничего не принято и конца нет — `null`.
 */
@Composable
internal fun courseProgress(schedule: Schedule, taken: Int): String? {
	val total = remember(schedule) { schedule.endDate?.let { ScheduleCalculator.plannedMoments(schedule, schedule.startDate, it).size } }
	return when {
		total != null -> stringResource(R.string.course_progress, taken, total)
		taken > 0 -> stringResource(R.string.course_taken, taken)
		else -> null
	}
}
