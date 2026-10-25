@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.profile

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingActionButtonMenu
import androidx.compose.material3.FloatingActionButtonMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleFloatingActionButton
import androidx.compose.material3.ToggleFloatingActionButtonDefaults
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.WideNavigationRail
import androidx.compose.material3.WideNavigationRailItem
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.openhealth.R
import com.example.openhealth.app
import com.example.openhealth.domain.DoseEvent
import com.example.openhealth.domain.DoseStatus
import com.example.openhealth.domain.Medication
import com.example.openhealth.domain.MedicationForm
import com.example.openhealth.domain.RecordEntry
import com.example.openhealth.domain.RecordType
import com.example.openhealth.domain.Schedule
import com.example.openhealth.ui.common.BackButton
import com.example.openhealth.ui.common.isShortWindow
import com.example.openhealth.ui.common.isWideWindow
import com.example.openhealth.ui.common.rememberFabVisibility
import com.example.openhealth.ui.common.rememberHaptics
import com.example.openhealth.ui.theme.Motion
import kotlinx.coroutines.launch

/** Разделы профиля: вкладки нижней панели, а не маршруты (docs/ARCHITECTURE.md). */
enum class ProfileSection(@StringRes val title: Int, val icon: ImageVector) {
	TODAY(R.string.section_today, Icons.Filled.Today),
	MEDICATIONS(R.string.section_medications, Icons.Filled.Medication),
	SCHEDULES(R.string.section_schedules, Icons.Filled.Schedule),
	RECORDS(R.string.section_records, Icons.Filled.MonitorHeart),
}

/**
 * Открытый лист. Листы вызываются из разных вкладок и из кнопки «+», поэтому состояние живёт на экране профиля.
 * `null` в поле значит «создать».
 */
private sealed interface Sheet {
	data class MedicationEdit(val medication: Medication?) : Sheet
	data class ScheduleEdit(val schedule: Schedule?) : Sheet
	data class RecordEdit(val type: RecordType?, val entry: RecordEntry?) : Sheet
	data class DoseEdit(val event: DoseEvent?) : Sheet
	data object RecordTypeList : Sheet
	data class RecordTypeEdit(val type: RecordType?) : Sheet
}

/**
 * Экран профиля: четыре раздела на нижней панели (телефон) или сбоку (широкий экран), кнопка «+» с меню
 * и листы правки. Раздел и открытый лист живут здесь, поэтому пересоздание экрана их не теряет.
 */
@Composable
fun ProfileScreen(
	profileId: String,
	onBack: () -> Unit,
	onSchedulesChanged: () -> Unit = {},
	onMedicationChanged: (medicationId: String) -> Unit = {},
) {
	val registry = LocalContext.current.app.registry
	val profile by registry.profile(profileId).collectAsState(initial = null)
	val vm: ProfileViewModel = viewModel(
		key = profileId,
		factory = viewModelFactory {
			initializer { ProfileViewModel(registry.repository(profileId), onSchedulesChanged, onMedicationChanged) }
		},
	)
	val medicationsOrNull by vm.medications.collectAsState()
	val schedulesOrNull by vm.schedules.collectAsState()
	val typesOrNull by vm.recordTypes.collectAsState()
	val recordsOrNull by vm.records.collectAsState()
	val recordFilter by vm.recordFilter.collectAsState()
	val plan by vm.plan.collectAsState()
	val manual by vm.manualToday.collectAsState()

	val medications = medicationsOrNull.orEmpty()
	val medicationById = remember(medications) { medications.associateBy { it.id } }
	val types = typesOrNull.orEmpty()
	val typesById = remember(types) { types.associateBy { it.id } }
	// Дозировка графика — подсказка для ручной отметки «выпил»
	val dosageHints = remember(schedulesOrNull) { schedulesOrNull.orEmpty().groupBy { it.medicationId }.mapValues { (_, list) -> list.first().dosage } }

	var section by rememberSaveable { mutableIntStateOf(0) }
	val current = ProfileSection.entries[section]
	var sheet by remember { mutableStateOf<Sheet?>(null) }
	var fabExpanded by rememberSaveable { mutableStateOf(false) }
	val fab = rememberFabVisibility()
	val haptics = rememberHaptics()
	val snackbar = remember { SnackbarHostState() }
	val scope = rememberCoroutineScope()
	val wide = isWideWindow()
	val short = isShortWindow()
	val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

	val undoLabel = stringResource(R.string.undo)
	val scheduleDeleted = stringResource(R.string.schedule_deleted)
	val recordDeleted = stringResource(R.string.record_deleted)
	val doseDeleted = stringResource(R.string.dose_deleted)

	fun offerUndo(message: String, undo: () -> Unit) {
		scope.launch {
			if (snackbar.showSnackbar(message, actionLabel = undoLabel, withDismissAction = true) == SnackbarResult.ActionPerformed) undo()
		}
	}

	fun mark(dose: PlannedDose, status: DoseStatus?) {
		if (status == DoseStatus.TAKEN) haptics.confirm() else haptics.tick()
		vm.setDoseStatus(dose, status)
	}

	fun deleteSchedule(schedule: Schedule) {
		vm.deleteSchedule(schedule)
		offerUndo(scheduleDeleted) { vm.restoreSchedule(schedule) }
	}

	fun deleteRecord(record: RecordEntry) {
		vm.deleteRecord(record)
		offerUndo(recordDeleted) { vm.restoreRecord(record) }
	}

	fun deleteDose(event: DoseEvent) {
		vm.deleteManualDose(event)
		offerUndo(doseDeleted) { vm.restoreManualDose(event) }
	}

	Row(Modifier.fillMaxSize()) {
		if (wide) {
			WideNavigationRail {
				ProfileSection.entries.forEachIndexed { i, s ->
					WideNavigationRailItem(
						railExpanded = false,
						selected = i == section,
						onClick = { haptics.tick(); section = i },
						icon = { Icon(s.icon, contentDescription = null) },
						label = { Text(stringResource(s.title)) },
					)
				}
			}
		}
		Scaffold(
			modifier = Modifier.weight(1f).nestedScroll(scrollBehavior.nestedScrollConnection),
			topBar = {
				val title = profile?.name.orEmpty()
				if (short) {
					TopAppBar(title = { Text(title) }, navigationIcon = { BackButton(onBack) })
				} else {
					MediumFlexibleTopAppBar(
						title = { Text(title) },
						subtitle = { Text(stringResource(current.title)) },
						navigationIcon = { BackButton(onBack) },
						scrollBehavior = scrollBehavior,
					)
				}
			},
			bottomBar = {
				if (!wide) {
					ShortNavigationBar {
						ProfileSection.entries.forEachIndexed { i, s ->
							ShortNavigationBarItem(
								selected = i == section,
								onClick = { haptics.tick(); section = i },
								icon = { Icon(s.icon, contentDescription = null) },
								label = { Text(stringResource(s.title)) },
							)
						}
					}
				}
			},
			floatingActionButton = {
				ProfileFab(
					visible = fab.visible,
					expanded = fabExpanded,
					onExpandedChange = { fabExpanded = it },
					onMedication = { fabExpanded = false; sheet = Sheet.MedicationEdit(null) },
					onRecord = { fabExpanded = false; sheet = Sheet.RecordEdit(null, null) },
					onDose = { fabExpanded = false; sheet = Sheet.DoseEdit(null) },
				)
			},
			snackbarHost = { SnackbarHost(snackbar) },
			containerColor = MaterialTheme.colorScheme.background,
		) { padding ->
			Box(Modifier.fillMaxSize().nestedScroll(fab.connection)) {
				Crossfade(targetState = current, label = "profile section") { tab ->
					when (tab) {
						ProfileSection.TODAY -> TodayTab(
							plan = plan,
							manual = manual,
							medications = medicationById,
							padding = padding,
							onMark = { dose, status -> mark(dose, status) },
							onEditSchedule = { sheet = Sheet.ScheduleEdit(it) },
							onEditDose = { sheet = Sheet.DoseEdit(it) },
							onDeleteDose = { deleteDose(it) },
						)
						ProfileSection.MEDICATIONS -> MedicationsTab(
							medications = medicationsOrNull,
							schedules = schedulesOrNull,
							padding = padding,
							onAdd = { sheet = Sheet.MedicationEdit(null) },
							onEdit = { sheet = Sheet.MedicationEdit(it) },
							onDelete = { vm.deleteMedication(it.id) },
						)
						ProfileSection.SCHEDULES -> SchedulesTab(
							schedules = schedulesOrNull,
							medications = medicationById,
							padding = padding,
							onAdd = { sheet = Sheet.ScheduleEdit(null) },
							onEdit = { sheet = Sheet.ScheduleEdit(it) },
							onDelete = { deleteSchedule(it) },
						)
						ProfileSection.RECORDS -> RecordsTab(
							types = typesOrNull,
							typesById = typesById,
							records = recordsOrNull,
							filter = recordFilter,
							padding = padding,
							onFilter = { vm.filterRecords(it) },
							onAdd = { sheet = Sheet.RecordEdit(typesById[recordFilter], null) },
							onEdit = { sheet = Sheet.RecordEdit(typesById[it.typeId], it) },
							onDelete = { deleteRecord(it) },
							onManageTypes = { sheet = Sheet.RecordTypeList },
						)
					}
				}
				// Затемнение под открытым меню «+»: касание вне меню закрывает его
				if (fabExpanded) {
					Box(
						Modifier
							.fillMaxSize()
							.background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
							.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { fabExpanded = false },
					)
				}
			}
		}
	}

	when (val open = sheet) {
		null -> Unit
		is Sheet.MedicationEdit -> MedicationSheet(
			existing = open.medication,
			onDismiss = { sheet = null },
			onSave = { vm.saveMedication(it); sheet = null },
		)
		is Sheet.ScheduleEdit -> ScheduleSheet(
			existing = open.schedule,
			medications = medications,
			onDismiss = { sheet = null },
			onSave = { vm.saveSchedule(it); sheet = null },
		)
		is Sheet.RecordEdit -> RecordSheet(
			types = types,
			initialType = open.type,
			existing = open.entry,
			onDismiss = { sheet = null },
			onSave = { vm.saveRecord(it); sheet = null },
		)
		is Sheet.DoseEdit -> DoseSheet(
			existing = open.event,
			medications = medications,
			dosageHints = dosageHints,
			onDismiss = { sheet = null },
			onSave = { vm.saveManualDose(open.event, it); sheet = null },
		)
		Sheet.RecordTypeList -> RecordTypesSheet(
			types = types,
			onDismiss = { sheet = null },
			onAdd = { sheet = Sheet.RecordTypeEdit(null) },
			onEdit = { sheet = Sheet.RecordTypeEdit(it) },
			onDelete = { vm.deleteRecordType(it.id) },
		)
		is Sheet.RecordTypeEdit -> RecordTypeSheet(
			existing = open.type,
			nextSortOrder = types.size,
			onDismiss = { sheet = Sheet.RecordTypeList },
			onSave = { vm.saveRecordType(it); sheet = Sheet.RecordTypeList },
		)
	}
}

/** Кнопка «+» с меню: препарат, запись, отметка приёма. Прячется при прокрутке вниз. */
@Composable
private fun ProfileFab(
	visible: Boolean,
	expanded: Boolean,
	onExpandedChange: (Boolean) -> Unit,
	onMedication: () -> Unit,
	onRecord: () -> Unit,
	onDose: () -> Unit,
) {
	val haptics = rememberHaptics()
	BackHandler(enabled = expanded) { onExpandedChange(false) }
	AnimatedVisibility(
		visible = visible || expanded,
		enter = scaleIn(Motion.spatialFast(), transformOrigin = TransformOrigin(1f, 1f)) + fadeIn(Motion.effects()),
		exit = scaleOut(Motion.exit(), transformOrigin = TransformOrigin(1f, 1f)) + fadeOut(Motion.exit()),
	) {
		FloatingActionButtonMenu(
			expanded = expanded,
			button = {
				val label = stringResource(R.string.fab_add)
				TooltipBox(
					positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
					tooltip = { PlainTooltip { Text(label) } },
					state = rememberTooltipState(),
				) {
					ToggleFloatingActionButton(
						checked = expanded,
						onCheckedChange = { haptics.toggle(it); onExpandedChange(it) },
						modifier = Modifier.semantics { contentDescription = label },
					) {
						val icon by remember { derivedStateOf { if (checkedProgress > 0.5f) Icons.Filled.Close else Icons.Filled.Add } }
						Icon(
							icon,
							contentDescription = null,
							modifier = with(ToggleFloatingActionButtonDefaults) { Modifier.animateIcon({ checkedProgress }) },
						)
					}
				}
			},
		) {
			FloatingActionButtonMenuItem(
				onClick = { haptics.tick(); onMedication() },
				text = { Text(stringResource(R.string.fab_medication)) },
				icon = { Icon(Icons.Filled.Medication, null) },
			)
			FloatingActionButtonMenuItem(
				onClick = { haptics.tick(); onRecord() },
				text = { Text(stringResource(R.string.fab_record)) },
				icon = { Icon(Icons.Filled.EditNote, null) },
			)
			FloatingActionButtonMenuItem(
				onClick = { haptics.tick(); onDose() },
				text = { Text(stringResource(R.string.fab_dose)) },
				icon = { Icon(Icons.Filled.Check, null) },
			)
		}
	}
}
