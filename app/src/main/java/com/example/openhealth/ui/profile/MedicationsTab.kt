@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.profile

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Vaccines
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.example.openhealth.R
import com.example.openhealth.domain.Medication
import com.example.openhealth.domain.MedicationForm
import com.example.openhealth.domain.Schedule
import com.example.openhealth.domain.StockCalculator
import com.example.openhealth.ui.common.ConfirmDialog
import com.example.openhealth.ui.common.ContentWidth
import com.example.openhealth.ui.common.EmptyState
import com.example.openhealth.ui.common.ItemIcon
import com.example.openhealth.ui.common.SectionHeader
import com.example.openhealth.ui.common.LocalImage
import androidx.compose.ui.unit.dp
import com.example.openhealth.ui.common.LoadingPane
import com.example.openhealth.ui.common.MenuAction
import com.example.openhealth.ui.common.RowActions
import com.example.openhealth.ui.common.formatAmount
import com.example.openhealth.ui.common.listPadding
import com.example.openhealth.ui.common.rememberHaptics
import com.example.openhealth.ui.common.rowColors

/** Вкладка «Препараты»: список с остатком и прогнозом. Касание — правка, удержание — меню. */
@Composable
fun MedicationsTab(
	medications: List<Medication>?,
	schedules: List<Schedule>?,
	padding: PaddingValues,
	onAdd: () -> Unit,
	onEdit: (Medication) -> Unit,
	onDelete: (Medication) -> Unit,
	onAddSchedule: () -> Unit = {},
	onEditSchedule: (Schedule) -> Unit = {},
	onDeleteSchedule: (Schedule) -> Unit = {},
) {
	var deleting by remember { mutableStateOf<Medication?>(null) }
	val schedulesByMedication = remember(schedules) { schedules.orEmpty().groupBy { it.medicationId } }
	when {
		medications == null -> LoadingPane(padding)
		medications.isEmpty() -> ContentWidth {
			EmptyState(
				icon = Icons.Default.Medication,
				title = stringResource(R.string.medications_empty_title),
				text = stringResource(R.string.medications_empty_text),
				modifier = Modifier.padding(padding),
				primaryAction = stringResource(R.string.medication_add) to onAdd,
			)
		}
		else -> ContentWidth {
			LazyColumn(
				contentPadding = listPadding(padding),
				verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
			) {
				itemsIndexed(medications, key = { _, m -> m.id }) { index, medication ->
					MedicationRow(
						medication = medication,
						schedules = schedulesByMedication[medication.id].orEmpty(),
						index = index,
						count = medications.size,
						onEdit = onEdit,
						onDelete = { deleting = medication },
						modifier = Modifier.animateItem(),
					)
				}
				// Графики приёма — внутри раздела «Препараты»: здесь же их добавляют и правят
				val scheduleList = schedules.orEmpty()
				if (scheduleList.isNotEmpty()) {
					item(key = "schedules-header") {
						SectionHeader(stringResource(R.string.section_schedules), action = stringResource(R.string.schedule_add) to onAddSchedule)
					}
					val names = medications.associate { it.id to it.name }
					itemsIndexed(scheduleList, key = { _, s -> "sch-${s.id}" }) { index, schedule ->
						ScheduleRow(
							schedule = schedule,
							medicationName = names[schedule.medicationId] ?: stringResource(R.string.medication_deleted),
							index = index,
							count = scheduleList.size,
							onEdit = onEditSchedule,
							onDelete = onDeleteSchedule,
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

@Composable
private fun MedicationRow(
	medication: Medication,
	schedules: List<Schedule>,
	index: Int,
	count: Int,
	onEdit: (Medication) -> Unit,
	onDelete: () -> Unit,
	modifier: Modifier,
) {
	val haptics = rememberHaptics()
	var menu by remember { mutableStateOf(false) }
	val stock = medication.stockAmount
	val stockUnit = stringResource(doseUnitRes(medication.stockUnit))
	val daysLeft = stock?.let { StockCalculator.daysLeft(it, StockCalculator.dailyUsage(schedules)) }
	val stockLine = when {
		stock == null -> stringResource(R.string.med_stock_none)
		daysLeft == null -> stringResource(R.string.med_stock, formatAmount(stock), stockUnit)
		else -> stringResource(R.string.med_stock_days, formatAmount(stock), stockUnit, daysLeft)
	}
	val lowStock = StockCalculator.needsLowStockNotice(medication)
	SegmentedListItem(
		onClick = { onEdit(medication) },
		onLongClick = { haptics.longPress(); menu = true },
		onLongClickLabel = stringResource(R.string.actions),
		shapes = ListItemDefaults.segmentedShapes(index, count),
		colors = rowColors(),
		modifier = modifier,
		leadingContent = { LocalImage(medication.imagePath, 48.dp) { ItemIcon(formIcon(medication.form)) } },
		supportingContent = {
			Column {
				val strength = medication.strength.takeIf { it.isNotBlank() }
				if (strength != null) Text(strength, maxLines = 1)
				Text(stockLine, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
				if (lowStock) {
					Text(stringResource(R.string.med_low_stock), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
				}
			}
		},
		trailingContent = {
			RowActions(
				groups = listOf(
					listOf(MenuAction(stringResource(R.string.edit), Icons.Default.Edit) { onEdit(medication) }),
					listOf(MenuAction(stringResource(R.string.delete), Icons.Default.Delete, destructive = true, onClick = onDelete)),
				),
				open = menu,
				onOpenChange = { menu = it },
			)
		},
	) {
		Text(medication.name, style = MaterialTheme.typography.titleMediumEmphasized)
	}
}

/** Значок формы препарата. */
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
	MedicationForm.OTHER -> R.string.form_other
}
