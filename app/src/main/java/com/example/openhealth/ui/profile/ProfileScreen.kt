@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.profile

import com.example.openhealth.ui.common.withStoredNames
import com.example.openhealth.ui.common.localized
import com.example.openhealth.ui.common.FormHost
import java.time.LocalTime
import java.time.LocalDate
import java.time.LocalDateTime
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
import androidx.compose.foundation.layout.padding
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.material3.SnackbarDuration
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import com.example.openhealth.domain.BuiltinRecordType
import com.example.openhealth.domain.BuiltinRecordTypes
import com.example.openhealth.domain.DoseEvent
import com.example.openhealth.domain.DoseStatus
import com.example.openhealth.ui.common.toLocalDateTime
import com.example.openhealth.domain.Cycle
import com.example.openhealth.domain.MeasurementSchedule
import com.example.openhealth.domain.MeasurementSlot
import com.example.openhealth.domain.Sex
import com.example.openhealth.domain.Symptoms
import com.example.openhealth.ui.summary.CalendarTarget
import com.example.openhealth.ui.summary.ItemCalendarSheet
import androidx.compose.material.icons.filled.Sick
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import com.example.openhealth.domain.ProfileTab
import com.example.openhealth.domain.ProfileTabs
import com.example.openhealth.data.AppSettings
import com.example.openhealth.domain.ReminderAlarm
import com.example.openhealth.reminders.DeepLink
import com.example.openhealth.ui.common.ActionIcons
import com.example.openhealth.ui.labs.LabsScreen
import com.example.openhealth.ui.summary.SummaryScreen
import com.example.openhealth.ui.common.ProfileAvatar
import com.example.openhealth.ui.common.TooltipIconButton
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
	TODAY(R.string.section_diary, Icons.Filled.Today),
	MEDICATIONS(R.string.section_medications, Icons.Filled.Medication),
	LABS(R.string.labs_title, ActionIcons.analysis),
	SUMMARY(R.string.section_summary, ActionIcons.chart),
}

/**
 * Открытый лист. Листы вызываются из разных вкладок и из кнопки «+», поэтому состояние живёт на экране профиля.
 * `null` в поле значит «создать».
 */
private sealed interface Sheet {
	data class MedicationEdit(val medication: Medication?) : Sheet
	/** Пополнение остатка препарата. */
	data class StockRefill(val medication: Medication) : Sheet
	data class ScheduleEdit(val schedule: Schedule?, val medicationId: String? = null) : Sheet
	/** [at] — момент новой записи или отметки (день, выбранный в Дневнике); `null` — сейчас. */
	/** [fromReminder] — открыто из уведомления об измерении: если измерение уже внесено (например, пришло из Health Connect), окно скажет об этом и закроется. */
	data class RecordEdit(val type: RecordType?, val entry: RecordEntry?, val at: LocalDateTime? = null, val slot: MeasurementSlot? = null, val fromReminder: Boolean = false) : Sheet
	data class DoseEdit(val event: DoseEvent?, val at: LocalDateTime? = null, val medicationId: String? = null, val unit: com.example.openhealth.domain.DoseUnit? = null) : Sheet
	/** Выбор измерения для добавления: шаблон или своё. */
	data object MeasurementPicker : Sheet
	/** Окно выбора вида записи / препарата перед вводом из «+». */
	data object RecordPick : Sheet
	data object DosePick : Sheet
	/** Правка измерения (вида записи) и его графика; [isNew] — вид ещё не сохранён (включается по шаблону или создаётся). */
	data class MeasurementEdit(val type: RecordType?, val isNew: Boolean) : Sheet
	/** График измерения; [typeIsNew] — вид ещё не сохранён и сохранится вместе с графиком. */
	data class MeasurementScheduleEdit(val type: RecordType, val schedule: MeasurementSchedule?, val typeIsNew: Boolean) : Sheet
	/** Выбор симптомов выбранного дня. */
	/** [focus] — отметка, к которой прокрутить список при открытии. */
	data class Symptoms(val focus: String? = null) : Sheet
	/** Календарь месячных: дни отмечаются галочками, в том числе за прошлое. */
	data object CycleCalendar : Sheet
	data object RecordTypeList : Sheet
	data class RecordTypeEdit(val type: RecordType?) : Sheet
	data class DoseDetail(val dose: PlannedDose) : Sheet
	/** Подтверждение нескольких приёмов сразу (объединённая карточка или уведомление). */
	data class DoseGroup(val doses: List<PlannedDose>) : Sheet
	data object TabsEdit : Sheet
}

/**
 * Экран профиля: четыре раздела на нижней панели (телефон) или сбоку (широкий экран), кнопка «+» с меню
 * и листы правки. Раздел и открытый лист живут здесь, поэтому пересоздание экрана их не теряет.
 */
@Composable
fun ProfileScreen(
	profileId: String,
	onBack: () -> Unit,
	onEditProfile: (String) -> Unit = {},
	onSchedulesChanged: () -> Unit = {},
	onMedicationChanged: (medicationId: String) -> Unit = {},
	/** Переход из уведомления в этот профиль; `null` — обычное открытие. */
	deepLink: DeepLink? = null,
	onDeepLinkHandled: () -> Unit = {},
	/** Открыть набор анализов на отдельном экране. */
	onOpenLabPanel: (String, String) -> Unit = { _, _ -> },
	/** Открыть набор и показать в нём значение показателя (набор, ключ показателя). */
	onOpenLabValue: (String, String) -> Unit = { panel, _ -> onOpenLabPanel(panel, "") },
	/** Показатель, который надо открыть на «Показателях» (пришёл с экрана набора); `null` — ничего. */
	labsFocusRequest: String? = null,
	onLabsFocusHandled: () -> Unit = {},
) {
	// Свои цвета профиля: интерфейс всего экрана и его листов рисуется в теме профиля
	val app = LocalContext.current.app
	val colors by app.registry.profile(profileId).collectAsState(initial = null)
	val settings by app.settings.settings.collectAsState(initial = AppSettings())
	com.example.openhealth.ui.theme.OpenHealthTheme(settings, colors?.let { com.example.openhealth.ui.theme.ProfileColors(it.colorMode, it.colorSeed) }) {
		ProfileScreenContent(
			profileId, onBack, onEditProfile, onSchedulesChanged, onMedicationChanged, deepLink, onDeepLinkHandled,
			onOpenLabPanel, labsFocusRequest, onLabsFocusHandled, onOpenLabValue,
		)
	}
}

@Composable
private fun ProfileScreenContent(
	profileId: String,
	onBack: () -> Unit,
	onEditProfile: (String) -> Unit,
	onSchedulesChanged: () -> Unit,
	onMedicationChanged: (medicationId: String) -> Unit,
	deepLink: DeepLink?,
	onDeepLinkHandled: () -> Unit,
	onOpenLabPanel: (String, String) -> Unit,
	labsFocusRequest: String?,
	onLabsFocusHandled: () -> Unit,
	onOpenLabValue: (String, String) -> Unit,
) {
	val context = LocalContext.current
	val appContext = context.app
	val registry = appContext.registry
	val repository = remember(profileId) { registry.repository(profileId) }
	val profile by registry.profile(profileId).collectAsState(initial = null)
	val vm: ProfileViewModel = viewModel(
		key = profileId,
		factory = viewModelFactory {
			initializer { ProfileViewModel(repository, onSchedulesChanged, onMedicationChanged) }
		},
	)
	val medicationsOrNull by vm.medications.collectAsState()
	val schedulesOrNull by vm.schedules.collectAsState()
	val storedTypes by vm.recordTypes.collectAsState()
	val typesOrNull = remember(storedTypes, context) { storedTypes?.localized(context) }
	val dayRecords by vm.dayRecords.collectAsState()
	val selectedDay by vm.selectedDay.collectAsState()
	val nightThresholdOrNull by vm.nightThreshold.collectAsState()
	val plan by vm.plan.collectAsState()
	val manual by vm.manualDoses.collectAsState()
	val measurementSlots by vm.measurementSlots.collectAsState()
	val measurementSchedules by vm.measurementSchedules.collectAsState()
	val takenCounts by vm.takenCounts.collectAsState()
	val daySymptoms by vm.daySymptoms.collectAsState()
	val symptomHistory by vm.symptomHistory.collectAsState()
	val latestRecordValues by vm.latestRecordValues.collectAsState()
	// Данные из Health Connect (умные весы, часы) подтягиваются при каждом открытии профиля
	val hcScope = androidx.compose.runtime.rememberCoroutineScope()
	val hcContext = androidx.compose.ui.platform.LocalContext.current
	// Свои записи уходят в Health Connect, когда пользователь покидает экран (например, чтобы открыть само приложение)
	androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_PAUSE) {
		hcScope.launch { runCatching { hcContext.app.healthConnect.exportIfEnabled(profileId) } }
	}
	androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
		hcScope.launch { runCatching { hcContext.app.healthConnect.syncIfEnabled(profileId) } }
	}
	val now by vm.now.collectAsState()
	val today by vm.today.collectAsState()
	val visibleOrNull by vm.visibleTabs.collectAsState()
	val appSettings by LocalContext.current.app.settings.settings.collectAsState(initial = AppSettings())
	// Вкладки: свой порядок профиля, если он задан; иначе общий из настроек
	val ownTabs = visibleOrNull?.takeIf { it != ProfileTabs.DEFAULT }
	val visible = (ownTabs ?: appSettings.visibleTabs).map { it.toSection() }.distinct()

	val medications = medicationsOrNull.orEmpty()
	// Картинки наборов анализов: препарат может делить с ними файл, такой файл не удаляется
	val labPanels by remember(repository) { repository.observeLabPanels() }.collectAsState(initial = emptyList())
	val sex = profile?.sex ?: Sex.UNSPECIFIED
	val symptomUsage = remember(symptomHistory) { symptomHistory.groupingBy { it.key }.eachCount() }
	val favoriteKeys by vm.favoriteSymptoms.collectAsState()
	// Значки симптомов под числами календаря; чаще отмечаемые — первыми
	val dayMarks = remember(symptomHistory, symptomUsage) {
		symptomHistory.filter { !it.deleted }.groupBy { it.day }.mapValues { (_, list) -> list.sortedByDescending { symptomUsage[it.key] ?: 0 }.map { it.key } }
	}
	val flowDays = remember(symptomHistory) { Symptoms.flowDays(symptomHistory) }
	val cycle = remember(flowDays, today) { today?.let { Cycle.info(flowDays, it) } }
	// Номер дня цикла для ленты дат и календаря месячных (только женский профиль)
	val cycleDay: ((LocalDate) -> Int?)? = remember(flowDays, sex) {
		if (sex != Sex.FEMALE) null else { date -> Cycle.dayOf(date, Cycle.starts(flowDays)) }
	}
	val medicationById = remember(medications) { medications.associateBy { it.id } }
	val types = typesOrNull.orEmpty()
	val storedActiveTypes by vm.activeRecordTypes.collectAsState()
	val activeTypesOrNull = remember(storedActiveTypes, context) { storedActiveTypes?.localized(context) }
	val activeTypes = activeTypesOrNull.orEmpty()
	val typesById = remember(types) { types.associateBy { it.id } }
	// Дозировка графика — подсказка для ручной отметки «выпил»
	val dosageHints = remember(schedulesOrNull) { schedulesOrNull.orEmpty().groupBy { it.medicationId }.mapValues { (_, list) -> list.first().dosage } }

	var sectionName by rememberSaveable { mutableStateOf(ProfileSection.TODAY.name) }
	val current = visible.firstOrNull { it.name == sectionName } ?: visible.first()
	var sheet by remember { mutableStateOf<Sheet?>(null) }
	// Правка графика, по которому уже принимали: прежний и изменённый график ждут выбора («завершить и создать новый» или «изменить этот»)
	var scheduleChange by remember { mutableStateOf<Pair<Schedule, Schedule>?>(null) }
	// Календарь препарата или измерения живёт отдельно от остальных листов: ввод записи открывается поверх него, и после
	// сохранения календарь остаётся на месте (на том же месяце), а не закрывается
	var calendar by remember { mutableStateOf<CalendarTarget?>(null) }
	// Новый набор анализов открывает кнопка «+» профиля, а сам лист живёт в разделе анализов
	val labForms = com.example.openhealth.ui.labs.rememberLabFormsState()
	// Вкладка «Анализов» и раскрытый показатель: «Сводка» открывает отсюда показатели вне нормы
	var labsPage by rememberSaveable { mutableStateOf(0) }
	var labsFocus by rememberSaveable { mutableStateOf<String?>(null) }
	// С экрана набора: «тренд» значения открывает этот показатель на «Показателях»
	LaunchedEffect(labsFocusRequest) {
		val key = labsFocusRequest ?: return@LaunchedEffect
		labsPage = 1
		labsFocus = key
		sectionName = ProfileSection.LABS.name
		onLabsFocusHandled()
	}
	LaunchedEffect(profileId) { registry.markOpened(profileId) }
	// Уведомление об объединённом приёме: когда план сегодняшнего дня загружен, открываем окно подтверждения
	var openGroupPending by remember { mutableStateOf(false) }
	LaunchedEffect(openGroupPending, plan, now, selectedDay, today) {
		val doses = plan
		if (!openGroupPending || doses == null || selectedDay != today || today == null) return@LaunchedEffect
		openGroupPending = false
		val cutoff = nightThresholdOrNull ?: com.example.openhealth.domain.DoseAttribution.DEFAULT_THRESHOLD
		val due = doses.filter { DoseLogic.state(it.event, it.plannedAt.toLocalDateTime(), now, cutoff) == DoseState.DUE }
		sheet = when {
			due.size >= 2 -> Sheet.DoseGroup(due)
			due.size == 1 -> Sheet.DoseDetail(due.first())
			else -> null
		}
	}
	// Переход из уведомления: «Сегодня» для приёма, лист ввода значения для записи (ждём загрузки видов)
	LaunchedEffect(deepLink, typesOrNull) {
		val link = deepLink ?: return@LaunchedEffect
		when (link.target) {
			DeepLink.Target.DOSE, DeepLink.Target.DOSE_GROUP, DeepLink.Target.TODAY -> {
				sectionName = if (ProfileSection.TODAY in visible) ProfileSection.TODAY.name else visible.first().name
				// уведомление — о сегодняшних приёмах: «Дневник» возвращается на сегодня
				today?.let { vm.selectDay(it) }
				// Окно приёма: одного текущего или всех текущих сразу
				if (link.target != DeepLink.Target.TODAY) openGroupPending = true
			}
			DeepLink.Target.RECORD -> {
				if (typesOrNull == null) return@LaunchedEffect
				val type = typesOrNull?.firstOrNull { it.id == link.typeId }
				// Напоминание об измерении открывает само плановое измерение, а не пустую запись
					val slot = if (link.scheduleId != null && link.atMillis != null) {
						MeasurementSlot(link.scheduleId, link.typeId.orEmpty(), link.atMillis.toLocalDateTime(), done = false)
					} else {
						null
					}
					sheet = if (type != null && type.active) Sheet.RecordEdit(type, null, slot = slot, fromReminder = slot != null) else Sheet.RecordTypeList
			}
		}
		onDeepLinkHandled()
	}
	var fabExpanded by rememberSaveable { mutableStateOf(false) }
	// Нижний отступ содержимого (с нижней панелью): по нему ставится «+», который вынесен поверх панелей
	var fabBottom by remember { mutableStateOf(0.dp) }
	val fab = rememberFabVisibility()
	LaunchedEffect(current) { fab.show() }
	val haptics = rememberHaptics()
	val snackbar = remember { SnackbarHostState() }
	val scope = rememberCoroutineScope()
	val wide = isWideWindow()
	val short = isShortWindow()
	val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
	// Полоса вкладок («Сводка», «Анализы») того же цвета, что верхняя панель в этот момент; узкая по высоте панель не сворачивается
	val tabsColor = com.example.openhealth.ui.common.topBarTabsColor(scrollBehavior.takeUnless { short })

	val undoLabel = stringResource(R.string.undo)
	val editLabel = stringResource(R.string.profile_edit_title)
	val scheduleDeleted = stringResource(R.string.schedule_deleted)
	val scheduleFinished = stringResource(R.string.schedule_finished)
	val scheduleReplaced = stringResource(R.string.schedule_replaced)
	val recordDeleted = stringResource(R.string.record_deleted)
	val doseDeleted = stringResource(R.string.dose_deleted)

	// Без явного срока подсказка с кнопкой висит, пока её не закроют
	fun offerUndo(message: String, undo: () -> Unit) {
		scope.launch {
			if (snackbar.showSnackbar(message, actionLabel = undoLabel, withDismissAction = true, duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) undo()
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

	fun finishSchedule(schedule: Schedule) {
		vm.finishSchedule(schedule)
		offerUndo(scheduleFinished) { vm.resumeSchedule(schedule) }
	}

	fun deleteRecord(record: RecordEntry) {
		vm.deleteRecord(record)
		offerUndo(recordDeleted) { vm.restoreRecord(record) }
	}

	/** Запись открывается, если есть активный вид; иначе сначала нужно включить вид в списке. */
	/** Новая запись. Если ни один вид не включён, сначала включаются стандартные (вес, давление…) — лист их дождётся. */
	/**
	 * Момент новой записи или отметки из «+»: в Дневнике выбран другой день — этот день с текущим временем суток,
	 * выбран сегодняшний (или другая вкладка) — просто сейчас.
	 */
	fun newEntryMoment(): LocalDateTime? {
		val day = selectedDay.takeIf { current == ProfileSection.TODAY } ?: return null
		return if (day == today) null else LocalDateTime.of(day, LocalTime.now().withSecond(0).withNano(0))
	}

	fun openRecord(type: RecordType?) {
		if (activeTypesOrNull?.isEmpty() == true) vm.activateDefaultTypes()
		sheet = Sheet.RecordEdit(type, null, newEntryMoment())
	}

	fun deleteDose(event: DoseEvent) {
		vm.deleteManualDose(event)
		offerUndo(doseDeleted) { vm.restoreManualDose(event) }
	}

	Row(Modifier.fillMaxSize()) {
		if (wide) {
			WideNavigationRail {
				visible.forEach { s ->
					WideNavigationRailItem(
						railExpanded = false,
						selected = s == current,
						onClick = { haptics.tick(); sectionName = s.name },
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
						actions = {
							TooltipIconButton(stringResource(R.string.tabs_title), Icons.Default.Tune, { sheet = Sheet.TabsEdit })
							// Аватар профиля: касание открывает лист профиля (название и фото)
							Box(
								Modifier
									.padding(end = 8.dp)
									.clip(CircleShape)
									.clickable { onEditProfile(profileId) }
									.semantics { contentDescription = editLabel },
							) {
								ProfileAvatar(profile?.name.orEmpty(), profile?.avatarPath, 36.dp)
							}
						},
						scrollBehavior = scrollBehavior,
					)
				}
			},
			bottomBar = {
				if (!wide) {
					ShortNavigationBar {
						visible.forEach { s ->
							ShortNavigationBarItem(
								selected = s == current,
								onClick = { haptics.tick(); sectionName = s.name },
								icon = { Icon(s.icon, contentDescription = null) },
								label = { Text(stringResource(s.title)) },
							)
						}
					}
				}
			},
			snackbarHost = {
				// Кнопка «+» рисуется поверх Scaffold, и он о ней не знает: снэкбар поднимается над кнопкой, пока она видна
				val overFab by animateDpAsState(if (fab.visible && current != ProfileSection.SUMMARY) FAB_SPACE else 0.dp, label = "snackbar over fab")
				// Открыт календарь — подсказка показывается в нём: лист закрывает экран
				if (calendar == null) SnackbarHost(snackbar, Modifier.padding(bottom = overFab))
			},
			containerColor = MaterialTheme.colorScheme.background,
		) { padding ->
			SideEffect { fabBottom = padding.calculateBottomPadding() }
			Box(Modifier.fillMaxSize().nestedScroll(fab.connection)) {
				Crossfade(targetState = current, label = "profile section") { tab ->
					when (tab) {
						ProfileSection.TODAY -> TodayTab(
							nightThreshold = nightThresholdOrNull,
							now = now,
							day = selectedDay,
							today = today,
							onSelectDay = { vm.selectDay(it) },
							records = dayRecords,
							recordTypes = typesById,
							onEditRecord = { sheet = Sheet.RecordEdit(typesById[it.typeId], it) },
							onDeleteRecord = { deleteRecord(it) },
							plan = plan,
							manual = manual,
							medications = medicationById,
							padding = padding,
							onMark = { dose, status -> mark(dose, status) },
							onOpenDose = { sheet = Sheet.DoseDetail(it) },
							onOpenGroup = { sheet = Sheet.DoseGroup(it) },
							onEditDose = { sheet = Sheet.DoseEdit(it) },
							onDeleteDose = { deleteDose(it) },
							measurementSlots = measurementSlots,
							onOpenMeasurement = { slot ->
								// За прошлый день запись вносится на время измерения, за сегодня — на текущее
								sheet = Sheet.RecordEdit(typesById[slot.typeId], null, slot.moment.takeIf { selectedDay != today }, slot)
							},
							symptoms = daySymptoms.orEmpty(),
							onOpenMark = { sheet = Sheet.Symptoms(it) },
							showCycle = sex == Sex.FEMALE,
							cycle = cycle,
							onOpenCycle = { sheet = Sheet.CycleCalendar },
							cycleDay = cycleDay,
							flowDays = flowDays,
							dayMarks = dayMarks,
						)
						ProfileSection.MEDICATIONS -> MedicationsTab(
							medications = medicationsOrNull,
							schedules = schedulesOrNull,
							padding = padding,
							onAdd = { sheet = Sheet.MedicationEdit(null) },
							onEdit = { sheet = Sheet.MedicationEdit(it) },
							onRefill = { sheet = Sheet.StockRefill(it) },
							onAddSchedule = { sheet = Sheet.ScheduleEdit(null, it?.id) },
							onEditSchedule = { sheet = Sheet.ScheduleEdit(it) },
							onDeleteSchedule = { deleteSchedule(it) },
							onFinishSchedule = { finishSchedule(it) },
							onResumeSchedule = { vm.resumeSchedule(it) },
							onDelete = { vm.deleteMedication(it.id) },
							measurements = activeTypesOrNull?.filter { it.builtinKey != BuiltinRecordType.MEDICATION_INTAKE },
							onEditMeasurement = { sheet = Sheet.MeasurementEdit(it, isNew = false) },
							measurementSchedules = measurementSchedules,
							takenCounts = takenCounts,
							onAddMeasurementSchedule = { sheet = Sheet.MeasurementScheduleEdit(it, null, typeIsNew = false) },
							onEditMeasurementSchedule = { schedule, type -> sheet = Sheet.MeasurementScheduleEdit(type, schedule, typeIsNew = false) },
							onDeleteMeasurementSchedule = { schedule ->
								vm.deleteMeasurementSchedule(schedule)
								offerUndo(scheduleDeleted) { vm.restoreMeasurementSchedule(schedule) }
							},
							onRemoveMeasurement = { vm.removeMeasurement(it.id) },
							onDeleteMeasurement = { vm.deleteRecordType(it.id) },
						)
						ProfileSection.LABS -> LabsScreen(
							repository = repository,
							padding = padding,
							forms = labForms,
							page = labsPage,
							onPageChange = { labsPage = it },
							focus = labsFocus,
							onFocus = { labsFocus = it },
							tabsColor = tabsColor,
							onOpenPanel = { onOpenLabPanel(it, "") },
							onOpenPanelAt = onOpenLabValue,
						)
						ProfileSection.SUMMARY -> SummaryScreen(
							repository = repository,
							padding = padding,
							onOpenMedication = { calendar = CalendarTarget.OfMedication(it) },
							onOpenMeasurement = { calendar = CalendarTarget.OfMeasurement(it) },
							profileName = profile?.name.orEmpty(),
							tabsColor = tabsColor,
							onOpenLabs = if (ProfileSection.LABS in visible) { key ->
								labsPage = 1
								labsFocus = key
								sectionName = ProfileSection.LABS.name
							} else null,
						)
					}
				}
			}
		}
	}

	// Затемнение и «+» рисуются поверх верхней и нижней панелей: внутри Scaffold их перекрывают панели.
	// Касание вне меню закрывает его.
	if (fabExpanded) {
		Box(
			Modifier
				.fillMaxSize()
				.background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
				.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { fabExpanded = false },
		)
	}
	Box(
		Modifier.fillMaxSize().padding(bottom = fabBottom),
		contentAlignment = Alignment.BottomEnd,
	) {
		ProfileFab(
			section = current,
			visible = fab.visible,
			expanded = fabExpanded,
			onExpandedChange = { fabExpanded = it },
			onMedication = { fabExpanded = false; sheet = Sheet.MedicationEdit(null) },
			onMeasurement = { fabExpanded = false; sheet = Sheet.MeasurementPicker },
			onRecord = { fabExpanded = false; if (activeTypesOrNull?.isEmpty() == true) vm.activateDefaultTypes(); sheet = Sheet.RecordPick },
			onDose = { fabExpanded = false; sheet = if (medications.isEmpty()) Sheet.DoseEdit(null, newEntryMoment()) else Sheet.DosePick },
			onSymptom = { fabExpanded = false; sheet = Sheet.Symptoms() },
			onSchedule = { fabExpanded = false; sheet = Sheet.ScheduleEdit(null) },
			onLabPanel = { fabExpanded = false; labForms.createPanel() },
		)
	}

	/** Окно приёма: одно лекарство или несколько (объединённая карточка, уведомление) — то же окно, что у измерений. */
	@Composable
	fun DoseIntake(doses: List<PlannedDose>, onReset: (() -> Unit)?) {
		IntakeSheet(
			doses = doses,
			measurements = emptyList(),
			snoozeMinutes = appSettings.snoozeMinutes,
			nightThreshold = nightThresholdOrNull ?: com.example.openhealth.domain.DoseAttribution.DEFAULT_THRESHOLD,
			onDismiss = { sheet = null },
			onConfirm = { outcome ->
				outcome.doses.forEach { (dose, amount) -> vm.takeDose(dose, outcome.takenAt, amount, outcome.note ?: dose.event?.note.orEmpty()) }
				sheet = null
			},
			onSkip = { list, _, note -> list.forEach { vm.skipDose(it, note ?: it.event?.note.orEmpty()) }; sheet = null },
			// Отложить — те же будильники, что и в уведомлении; отметку не создаёт
			onSnooze = { list, _, minutes ->
				list.forEach { dose -> scope.launch { context.app.reminders.snooze(ReminderAlarm(profileId, dose.schedule.id, dose.plannedAt), minutes) } }
				sheet = null
			},
			onSnoozeAt = { list, _, atMillis ->
				list.forEach { dose -> scope.launch { context.app.reminders.snoozeUntil(ReminderAlarm(profileId, dose.schedule.id, dose.plannedAt), atMillis) } }
				sheet = null
			},
			onReset = onReset,
		)
	}

	scheduleChange?.let { (old, edited) ->
		ScheduleChangeDialog(
			onReplace = {
				vm.replaceSchedule(old, edited)
				scheduleChange = null
				sheet = null
				scope.launch { snackbar.showSnackbar(scheduleReplaced, withDismissAction = true) }
			},
			onEdit = { vm.saveSchedule(edited); scheduleChange = null; sheet = null },
			onDismiss = { scheduleChange = null },
		)
	}
	calendar?.let { target ->
		ItemCalendarSheet(
			repository = repository,
			target = target,
			snackbar = snackbar,
			onDismiss = { calendar = null },
			onSetDayTaken = { id, day, taken -> vm.setDayTaken(id, day, taken) },
			onSetSlotMark = { id, scheduleId, moment, mark -> vm.setSlotMark(id, scheduleId, moment, mark) },
			onAddRecord = { type, day -> sheet = Sheet.RecordEdit(type, null, LocalDateTime.of(day, LocalTime.now().withSecond(0).withNano(0))) },
			onAddManualDose = { id, day, time -> vm.addManualDose(id, day, time) },
			onDeleteManualDose = { deleteDose(it) },
			onEditManualDose = { sheet = Sheet.DoseEdit(it) },
			onEditSlot = { id, scheduleId, moment ->
				scope.launch { vm.slotForEdit(id, scheduleId, moment)?.let { (event, unit) -> sheet = Sheet.DoseEdit(event, unit = unit) } }
			},
			onEditRecord = { sheet = Sheet.RecordEdit(typesById[it.typeId], it) },
			onDeleteRecord = { deleteRecord(it) },
		)
	}
	// Формы «Анализов» — полноэкранные, поверх панелей профиля (как форма препарата).
	// Нормы справочника — только человеку: по полу, возрасту, беременности и региону.
	com.example.openhealth.ui.labs.LabForms(
		labForms,
		repository,
		catalogNorms = com.example.openhealth.ui.labs.rememberNormContext(profile),
		onOpenPanel = onOpenLabPanel,
	)
	FormHost(sheet?.takeIf { it is Sheet.MedicationEdit || it is Sheet.ScheduleEdit || it is Sheet.MeasurementScheduleEdit }) { open ->
		when (open) {
			is Sheet.MedicationEdit -> MedicationSheet(
				existing = open.medication,
				usedElsewhere = remember(medications, labPanels, open) {
					medications.filter { it.id != open.medication?.id }.mapNotNull { it.imagePath } + labPanels.mapNotNull { it.imagePath }
				},
				onDismiss = { sheet = null },
				onSave = { medication, withSchedule ->
					vm.saveMedication(medication)
					// Из мастера сразу можно перейти к графику этого препарата
					sheet = if (withSchedule) Sheet.ScheduleEdit(null, medication.id) else null
				},
			)
			is Sheet.ScheduleEdit -> ScheduleSheet(
				existing = open.schedule,
				presetMedicationId = open.medicationId,
				medications = medications,
				onDismiss = { sheet = null },
				onSave = { edited ->
					val old = open.schedule
					if (old != null && !old.finished && (takenCounts[old.id] ?: 0) > 0 && !old.sameSettings(edited)) {
						scheduleChange = old to edited
					} else {
						vm.saveSchedule(edited)
						sheet = null
					}
				},
			)
			is Sheet.MeasurementScheduleEdit -> MeasurementScheduleSheet(
				existing = open.schedule,
				type = open.type,
				onDismiss = { sheet = null },
				onSave = {
					if (open.typeIsNew) vm.saveRecordType(open.type.withStoredNames(context))
					vm.saveMeasurementSchedule(it)
					sheet = null
				},
			)
			else -> Unit
		}
	}
	when (val open = sheet) {
		null, is Sheet.MedicationEdit, is Sheet.ScheduleEdit, is Sheet.MeasurementScheduleEdit -> Unit
		is Sheet.StockRefill -> StockRefillSheet(
			medication = open.medication,
			onDismiss = { sheet = null },
			onAdd = { vm.refillStock(open.medication.id, it); sheet = null },
		)
		is Sheet.RecordEdit -> {
			// Правка уже сохранённой записи: виды и выключенные, иначе — только активные
			val choices = if (open.entry != null) types else activeTypes
			val type = open.type ?: choices.firstOrNull()
			// Измерение из уведомления могло прийти из Health Connect (сверка идёт при открытии профиля) — и до, и после показа окна
			val reminded = open.slot?.takeIf { open.fromReminder }
			val recordedElsewhere by remember(reminded) { reminded?.let { vm.slotDone(it) } ?: kotlinx.coroutines.flow.flowOf(false) }
				.collectAsState(initial = false)
			if (type != null) {
				IntakeSheet(
					recordedElsewhere = recordedElsewhere,
					doses = emptyList(),
					measurements = listOf(MeasurementItem(type, open.slot, open.entry)),
					snoozeMinutes = appSettings.snoozeMinutes,
					nightThreshold = nightThresholdOrNull ?: com.example.openhealth.domain.DoseAttribution.DEFAULT_THRESHOLD,
					onDismiss = { sheet = null },
					onConfirm = { outcome ->
						// Запись по пропущенному измерению снимает пропуск: иначе она не закрыла бы своё измерение
						open.slot?.takeIf { it.skipped }?.let { vm.unskipMeasurement(it) }
						vm.saveRecords(outcome.records)
						sheet = null
					},
					onSkip = { _, slots, _ -> vm.skipMeasurements(slots); sheet = null },
					onSnooze = { _, slots, minutes ->
						slots.forEach { slot -> scope.launch { context.app.reminders.snoozeRecord(recordAlarm(profileId, slot), minutes) } }
						sheet = null
					},
					onSnoozeAt = { _, slots, atMillis ->
						slots.forEach { slot -> scope.launch { context.app.reminders.snoozeRecordUntil(recordAlarm(profileId, slot), atMillis) } }
						sheet = null
					},
					// «На завтра»: сегодняшнее плановое измерение закрывается без записи и без напоминаний, дальше — по графику
					onPostponeToTomorrow = { slots -> vm.skipMeasurements(slots); sheet = null },
					initialAt = open.at,
					// Вид выбирается только у новой записи вне графика; у планового измерения и правки он задан
					typeChoices = if (open.entry == null && open.slot == null) activeTypes else null,
					onManageTypes = { sheet = Sheet.RecordTypeList },
					previousValues = latestRecordValues,
				)
			}
		}
		Sheet.RecordPick -> TypePickerDialog(
			types = activeTypes,
			selectedId = null,
			onPick = { id -> openRecord(activeTypes.firstOrNull { it.id == id }) },
			onManage = { sheet = Sheet.RecordTypeList },
			onDismiss = { sheet = null },
		)
		Sheet.DosePick -> MedicationPickerDialog(
			medications = medications,
			onPick = { id -> sheet = Sheet.DoseEdit(null, newEntryMoment(), id) },
			onDismiss = { sheet = null },
		)
		is Sheet.DoseEdit -> DoseSheet(
			existing = open.event,
			initialAt = open.at,
			initialMedicationId = open.medicationId,
			medications = medications,
			dosageHints = dosageHints,
			doseUnit = open.unit,
			onDismiss = { sheet = null },
			onSave = { vm.saveManualDose(open.event, it); sheet = null },
		)
		Sheet.MeasurementPicker -> MeasurementPickerSheet(
			types = types,
			scheduledTypeIds = measurementSchedules.orEmpty().map { it.typeId }.toSet(),
			onDismiss = { sheet = null },
			onPickTemplate = { key ->
				// Выключенный ранее вид включается тем же объектом, нового вида из шаблона ещё нет — создаётся здесь
				val saved = types.firstOrNull { it.builtinKey == key }
				val type = saved?.copy(active = true, activatedAt = System.currentTimeMillis())
					?: BuiltinRecordTypes.instantiate(BuiltinRecordTypes.template(key), vm.newId(), System.currentTimeMillis()).localized(context)
				sheet = Sheet.MeasurementScheduleEdit(type, null, typeIsNew = saved == null || !saved.active)
			},
			onCustom = { sheet = Sheet.MeasurementEdit(null, isNew = true) },
		)
		is Sheet.MeasurementEdit -> RecordTypeSheet(
			existing = open.type,
			nextSortOrder = types.size,
			isNew = open.isNew,
			measurement = true,
			onDismiss = { sheet = null },
			onSave = { vm.saveRecordType(it.withStoredNames(context)); sheet = if (open.isNew) Sheet.MeasurementScheduleEdit(it, null, typeIsNew = false) else null },
		)
		is Sheet.Symptoms -> SymptomPickerSheet(
			focus = open.focus,
			sex = sex,
			selected = daySymptoms.orEmpty().associate { it.key to it.count },
			favorites = favoriteKeys,
			onToggleFavorite = { vm.toggleFavoriteSymptom(it) },
			usage = symptomUsage,
			onDismiss = { sheet = null },
			onSave = { marks -> selectedDay?.let { vm.saveSymptoms(it, marks) }; sheet = null },
		)
		Sheet.CycleCalendar -> CycleCalendarSheet(
			flowDays = flowDays,
			cycleDay = cycleDay,
			onDismiss = { sheet = null },
			onToggle = { day, on -> vm.setPeriodDay(day, on) },
		)
		Sheet.RecordTypeList -> RecordTypesSheet(
			types = types,
			onDismiss = { sheet = null },
			onAdd = { sheet = Sheet.RecordTypeEdit(null) },
			onEdit = { sheet = Sheet.RecordTypeEdit(it) },
			onDelete = { vm.deleteRecordType(it.id) },
			onActivateTemplate = { vm.activateTemplate(it) },
			onSetActive = { type, active -> vm.setRecordTypeActive(type.withStoredNames(context), active) },
		)
		is Sheet.RecordTypeEdit -> RecordTypeSheet(
			existing = open.type,
			nextSortOrder = types.size,
			onDismiss = { sheet = Sheet.RecordTypeList },
			onSave = { vm.saveRecordType(it.withStoredNames(context)); sheet = Sheet.RecordTypeList },
		)
		is Sheet.DoseGroup -> DoseIntake(open.doses, onReset = null)
		is Sheet.DoseDetail -> DoseIntake(
			listOf(open.dose),
			onReset = if (open.dose.event == null) null else ({ vm.setDoseStatus(open.dose, null); sheet = null }),
		)
		Sheet.TabsEdit -> ProfileTabsSheet(
			visibleIn = visible.mapNotNull { section -> ProfileTab.entries.firstOrNull { it.name == section.name } },
			onDismiss = { sheet = null },
			onSave = { vm.saveVisibleTabs(it); sheet = null },
		)
	}
}


/** Высота кнопки «+» с её отступом (56 + 16 dp): над ней показывается снэкбар. */
private val FAB_SPACE = 72.dp

/**
 * Кнопка «+». В «Дневнике» — меню: отметка приёма вне графика и запись. На «Препаратах» и «Анализах» —
 * одно действие без меню. Прячется при прокрутке вниз.
 */
@Composable
private fun ProfileFab(
	section: ProfileSection,
	visible: Boolean,
	expanded: Boolean,
	onExpandedChange: (Boolean) -> Unit,
	onMedication: () -> Unit,
	onMeasurement: () -> Unit,
	onRecord: () -> Unit,
	onDose: () -> Unit,
	onSymptom: () -> Unit,
	onSchedule: () -> Unit,
	onLabPanel: () -> Unit,
) {
	val haptics = rememberHaptics()
	BackHandler(enabled = expanded) { onExpandedChange(false) }
	val enter = scaleIn(Motion.spatialFast(), transformOrigin = TransformOrigin(1f, 1f)) + fadeIn(Motion.effects())
	val exit = scaleOut(Motion.exit(), transformOrigin = TransformOrigin(1f, 1f)) + fadeOut(Motion.exit())
	val recordAction = Triple(stringResource(R.string.fab_add_record), Icons.Filled.EditNote, onRecord)
	val doseAction = Triple(stringResource(R.string.fab_dose), Icons.Filled.Check, onDose)
	val actions = when (section) {
		ProfileSection.TODAY -> listOf(doseAction, recordAction, Triple(stringResource(R.string.fab_symptom), Icons.Filled.Sick, onSymptom))
		ProfileSection.MEDICATIONS -> listOf(
			Triple(stringResource(R.string.fab_treatment_medicine), Icons.Filled.Medication, onMedication),
			Triple(stringResource(R.string.fab_treatment_measurement), Icons.Filled.MonitorHeart, onMeasurement),
		)
		ProfileSection.LABS -> listOf(Triple(stringResource(R.string.labs_add_panel), ActionIcons.analysis, onLabPanel))
		// Сводка только показывает итоги
		ProfileSection.SUMMARY -> emptyList()
	}
	if (actions.isEmpty()) return
	if (actions.size == 1) {
		val (label, icon, action) = actions.single()
		AnimatedVisibility(visible = visible, enter = enter, exit = exit) {
			// Отступ вокруг кнопки даёт место её тени: без него тень обрезалась по краю контейнера
			Box(Modifier.padding(16.dp)) {
				ExtendedFloatingActionButton(
					onClick = { haptics.tick(); action() },
					icon = { Icon(icon, contentDescription = null) },
					text = { Text(label) },
				)
			}
		}
		return
	}
	AnimatedVisibility(visible = visible || expanded, enter = enter, exit = exit) {
		FloatingActionButtonMenu(
			expanded = expanded,
			button = {
				val label = stringResource(R.string.fab_add)
				if (section == ProfileSection.MEDICATIONS) {
					// На «Лечении» кнопка подписана: «Добавить» (значок меняется на крестик, пока меню открыто)
					ExtendedFloatingActionButton(
						onClick = { haptics.toggle(!expanded); onExpandedChange(!expanded) },
						icon = { Icon(if (expanded) Icons.Filled.Close else Icons.Filled.Add, contentDescription = null) },
						text = { Text(label) },
					)
				} else {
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
				}
			},
		) {
			actions.forEach { (label, icon, action) ->
				FloatingActionButtonMenuItem(
					onClick = { haptics.tick(); onExpandedChange(false); action() },
					text = { Text(label) },
					icon = { Icon(icon, null) },
				)
			}
		}
	}
}

/** Раздел для вкладки из настроек. «Графики» объединены с «Препараты»: график живёт в карточке препарата. */
fun ProfileTab.toSection(): ProfileSection = when (this) {
	ProfileTab.TODAY -> ProfileSection.TODAY
	ProfileTab.MEDICATIONS -> ProfileSection.MEDICATIONS
	// «Графики» объединены с «Препараты»
	ProfileTab.SCHEDULES -> ProfileSection.MEDICATIONS
	// «Записи» объединены с «Дневником»: записи показываются за выбранный день
	ProfileTab.RECORDS -> ProfileSection.TODAY
	ProfileTab.LABS -> ProfileSection.LABS
	ProfileTab.SUMMARY -> ProfileSection.SUMMARY
}

/** Напоминание планового измерения: график и плановый момент. */
private fun recordAlarm(profileId: String, slot: MeasurementSlot): ReminderAlarm =
	ReminderAlarm(profileId, slot.scheduleId, slot.moment.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli())
