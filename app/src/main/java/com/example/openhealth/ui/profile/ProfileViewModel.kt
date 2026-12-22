package com.example.openhealth.ui.profile

import com.example.openhealth.domain.BuiltinRecordTypes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.openhealth.data.HealthRepository
import com.example.openhealth.domain.BuiltinRecordType
import com.example.openhealth.domain.DoseActions
import com.example.openhealth.ui.common.DoseMark
import com.example.openhealth.domain.DoseEvent
import com.example.openhealth.domain.DoseKey
import com.example.openhealth.domain.DoseStatus
import com.example.openhealth.domain.ProfileTab
import com.example.openhealth.domain.ProfileTabs
import com.example.openhealth.domain.MeasurementPlan
import com.example.openhealth.domain.MeasurementSchedule
import com.example.openhealth.domain.MeasurementSlot
import com.example.openhealth.domain.SymptomEntry
import com.example.openhealth.domain.Symptoms
import com.example.openhealth.ui.common.toLocalDateTime
import com.example.openhealth.domain.Medication
import com.example.openhealth.domain.RecordEntry
import com.example.openhealth.domain.RecordType
import com.example.openhealth.domain.Schedule
import com.example.openhealth.ui.common.startOfDayMillis
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.first
import com.example.openhealth.domain.StockCalculator
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID

/**
 * Состояние и действия экрана профиля. Данные одного профиля — только через [HealthRepository].
 * Метки времени изменений (`updatedAt`) ставит этот слой; репозиторий сохраняет объект как есть.
 */
class ProfileViewModel(
	private val repo: HealthRepository,
	/** Вызывается после любого изменения графиков: нужно перепланировать напоминания. */
	private val onSchedulesChanged: () -> Unit = {},
	/** Вызывается после изменения препарата или его остатка (id препарата): проверка низкого остатка. */
	private val onMedicationChanged: (medicationId: String) -> Unit = {},
) : ViewModel() {
	private val zone: ZoneId = ZoneId.systemDefault()
	private val started = SharingStarted.WhileSubscribed(5_000)

	/** Текущее время с точностью до минуты: от него зависят состояния приёмов и «сегодня» после полуночи. */
	val now: StateFlow<LocalDateTime> = flow {
		while (true) {
			val current = LocalDateTime.now(zone)
			emit(current.truncatedTo(ChronoUnit.MINUTES))
			delay(60_000L - (current.second * 1000L + current.nano / 1_000_000))
		}
	}.stateIn(viewModelScope, started, LocalDateTime.now(zone).truncatedTo(ChronoUnit.MINUTES))

	/** Списание остатка — чтение и запись под одним замком: две быстрые отметки не теряют списание. */
	private val stockLock = Mutex()

	/** `null` — данные ещё читаются. */
	val medications: StateFlow<List<Medication>?> = repo.observeMedications().stateIn(viewModelScope, started, null)
	val schedules: StateFlow<List<Schedule>?> = repo.observeSchedules().stateIn(viewModelScope, started, null)
	/** Все виды, включая неактивные: для списка видов. */
	val recordTypes: StateFlow<List<RecordType>?> = repo.observeRecordTypes().stateIn(viewModelScope, started, null)

	/** Только активные виды: для выбора при записи. */
	val activeRecordTypes: StateFlow<List<RecordType>?> = repo.observeRecordTypes(activeOnly = true).stateIn(viewModelScope, started, null)

	/** Ночной порог профиля; `null` — ещё читается. */
	val nightThreshold: StateFlow<LocalTime?> = repo.observeNightThreshold().stateIn(viewModelScope, started, null)

	/** День, приёмы которого показываются на «Сегодня»: до ночного порога это ещё вчера. */
	val today: StateFlow<LocalDate?> = combine(now, nightThreshold) { time, threshold ->
		threshold?.let { DoseLogic.logicalDay(time, it) }
	}.distinctUntilChanged().stateIn(viewModelScope, started, null)

	/** Видимые вкладки нижней панели в порядке показа; `null` — ещё читаются. */
	val visibleTabs: StateFlow<List<ProfileTab>?> = repo.observeVisibleTabs().stateIn(viewModelScope, started, null)

	fun saveVisibleTabs(tabs: List<ProfileTab>) = viewModelScope.launch {
		repo.saveVisibleTabs(ProfileTabs.validate(tabs))
	}

	/** Выбранный в ленте дат день; `null` — «сегодня» (следует за сменой дня). */
	private val chosenDay = MutableStateFlow<LocalDate?>(null)

	/** День «Дневника»: выбранный в ленте дат, а без выбора — логический сегодняшний. */
	val selectedDay: StateFlow<LocalDate?> = combine(chosenDay, today) { chosen, current -> chosen ?: current }
		.distinctUntilChanged()
		.stateIn(viewModelScope, started, null)

	/** Выбрать день в ленте. Сегодняшний день сбрасывает выбор: дальше «Дневник» сам перейдёт на следующий день. */
	fun selectDay(day: LocalDate) {
		chosenDay.value = day.takeIf { it != today.value }
	}

	@OptIn(ExperimentalCoroutinesApi::class)
	private val dayEvents: StateFlow<List<DoseEvent>?> = selectedDay
		.flatMapLatest { day ->
			if (day == null) flowOf(null) else repo.observeDoseEvents(day.startOfDayMillis(zone), day.plusDays(1).startOfDayMillis(zone))
		}
		.stateIn(viewModelScope, started, null)

	/** Ручные отметки «выпил» за выбранный день и приёмы по удалённым графикам. */
	val manualDoses: StateFlow<List<DoseEvent>?> = combine(dayEvents, schedules) { events, scheds ->
		if (events == null || scheds == null) null else DoseActions.unscheduledTaken(events, scheds, zone)
	}.stateIn(viewModelScope, started, null)

	/** Записи (вес, давление…) за выбранный день, новые сверху. */
	@OptIn(ExperimentalCoroutinesApi::class)
	val dayRecords: StateFlow<List<RecordEntry>?> = selectedDay
		.flatMapLatest { day ->
			if (day == null) flowOf(null) else repo.observeRecords(null, day.startOfDayMillis(zone), day.plusDays(1).startOfDayMillis(zone))
		}
		.stateIn(viewModelScope, started, null)

	/** Последние значения записей по каждому виду: колесо новой записи встаёт на прошлое число. */
	val latestRecordValues: StateFlow<Map<String, Map<String, String>>> = repo.observeRecords()
		.map { list -> list.groupBy { it.typeId }.mapValues { (_, entries) -> entries.maxBy { it.recordedAt }.values } }
		.stateIn(viewModelScope, started, emptyMap())

	/** Графики измерений (вес, давление…): они показываются на «Лечении», а плановые измерения — в «Дневнике». */
	val measurementSchedules: StateFlow<List<MeasurementSchedule>?> = repo.observeMeasurementSchedules().stateIn(viewModelScope, started, null)

	/** Принято приёмов по каждому графику: прогресс курса на «Лечении». */
	val takenCounts: StateFlow<Map<String, Int>> = repo.observeTakenCounts().stateIn(viewModelScope, started, emptyMap())

	/** Пропущенные плановые измерения (ключи [MeasurementPlan.slotKey]). */
	private val skippedMeasurements: StateFlow<Set<String>> = repo.observeSkippedMeasurements().stateIn(viewModelScope, started, emptySet())

	/** Плановые измерения выбранного дня: измерение закрыто, когда по виду есть запись (записи считаются по порядку). */
	val measurementSlots: StateFlow<List<MeasurementSlot>?> = combine(measurementSchedules, activeRecordTypes, dayRecords, selectedDay, skippedMeasurements) { schedules, types, records, day, skipped ->
		if (schedules == null || types == null || records == null || day == null) {
			null
		} else {
			val active = types.map { it.id }.toSet()
			MeasurementPlan.slots(day, schedules.filter { it.typeId in active }, records.groupingBy { it.typeId }.eachCount(), skipped)
		}
	}.flowOn(Dispatchers.Default).stateIn(viewModelScope, started, null)

	/**
	 * Внесено ли плановое измерение [slot] — любым путём, в том числе пришло из Health Connect, пока открыто окно ввода.
	 * Считается так же, как плановые измерения дня ([MeasurementPlan.slots]).
	 */
	fun slotDone(slot: MeasurementSlot): kotlinx.coroutines.flow.Flow<Boolean> {
		val day = slot.moment.toLocalDate()
		return combine(
			repo.observeMeasurementSchedules(slot.typeId),
			repo.observeRecords(slot.typeId, day.startOfDayMillis(zone), day.plusDays(1).startOfDayMillis(zone)),
			repo.observeSkippedMeasurements(),
		) { schedules, records, skipped ->
			MeasurementPlan.slots(day, schedules, mapOf(slot.typeId to records.size), skipped)
				.firstOrNull { it.scheduleId == slot.scheduleId && it.moment == slot.moment }?.done == true
		}.distinctUntilChanged().flowOn(Dispatchers.Default)
	}

	/** «Пропустить» плановые измерения: они закрываются без записи, напоминания о них снимаются. */
	fun skipMeasurements(slots: List<MeasurementSlot>) = viewModelScope.launch {
		val keys = slots.map { MeasurementPlan.slotKey(it.scheduleId, it.moment) }
		repo.saveSkippedMeasurements(MeasurementPlan.prune(repo.observeSkippedMeasurements().first() + keys, LocalDate.now(zone)))
		onSchedulesChanged()
	}

	/** Снимает пропуск измерения: оно снова ждёт записи. */
	fun unskipMeasurement(slot: MeasurementSlot) = viewModelScope.launch {
		repo.saveSkippedMeasurements(repo.observeSkippedMeasurements().first() - MeasurementPlan.slotKey(slot.scheduleId, slot.moment))
		onSchedulesChanged()
	}

	/** Сохраняет сразу несколько записей (окно нескольких измерений). */
	fun saveRecords(records: List<RecordEntry>) = viewModelScope.launch {
		val now = now()
		records.forEach { repo.saveRecord(it.copy(createdAt = created(it.createdAt, now), updatedAt = now)) }
		onSchedulesChanged()
	}


	/** Симптомы выбранного дня. */
	@OptIn(ExperimentalCoroutinesApi::class)
	val daySymptoms: StateFlow<List<SymptomEntry>?> = selectedDay
		.flatMapLatest { day -> if (day == null) flowOf(null) else repo.observeSymptoms(day, day) }
		.stateIn(viewModelScope, started, null)

	/** Симптомы за последний год: частые симптомы и дни месячных. */
	@OptIn(ExperimentalCoroutinesApi::class)
	val symptomHistory: StateFlow<List<SymptomEntry>> = today
		.flatMapLatest { day -> if (day == null) flowOf(emptyList()) else repo.observeSymptoms(day.minusDays(SYMPTOM_HISTORY_DAYS), day) }
		.stateIn(viewModelScope, started, emptyList())

	/** Плановые приёмы выбранного дня с отметками. Вычисления — на Default. */
	val plan: StateFlow<List<PlannedDose>?> = combine(medications, schedules, dayEvents, selectedDay) { meds, scheds, events, day ->
		if (meds == null || scheds == null || events == null || day == null) {
			null
		} else {
			DoseLogic.plan(day, scheds, meds.associateBy { it.id }, events, zone)
		}
	}.flowOn(Dispatchers.Default).stateIn(viewModelScope, started, null)

	fun newId(): String = UUID.randomUUID().toString()

	fun saveMeasurementSchedule(schedule: MeasurementSchedule) = viewModelScope.launch {
		val now = now()
		repo.saveMeasurementSchedule(schedule.copy(createdAt = created(schedule.createdAt, now), updatedAt = now))
		onSchedulesChanged()
	}

	fun deleteMeasurementSchedule(schedule: MeasurementSchedule) = viewModelScope.launch {
		repo.deleteMeasurementSchedule(schedule.id)
		onSchedulesChanged()
	}

	fun restoreMeasurementSchedule(schedule: MeasurementSchedule) = viewModelScope.launch {
		repo.saveMeasurementSchedule(schedule.copy(deleted = false, updatedAt = now()))
		onSchedulesChanged()
	}

	/** Убирает измерение из «Лечения»: графики удаляются, вид и записи остаются. */
	fun removeMeasurement(typeId: String) = viewModelScope.launch {
		repo.deleteMeasurementSchedulesFor(typeId)
		onSchedulesChanged()
	}

	/** Отмечает день [day] как день месячных (без интенсивности: её пользователь выбирает сам) или снимает все отметки месячных за этот день. */
	fun setPeriodDay(day: LocalDate, on: Boolean) = viewModelScope.launch {
		val flow = repo.observeSymptoms(day, day).first().map { it.key }.filter { it in Symptoms.flowKeys }
		if (on) {
			if (flow.isEmpty()) repo.setSymptom(day, "period", 1)
		} else {
			flow.forEach { repo.setSymptom(day, it, 0) }
		}
	}

	/**
	 * Разовый приём препарата вне графика за день [day] в [time] (в том числе за старый день). Доза — как в первом графике
	 * препарата, если он есть; остаток списывается как при обычной отметке.
	 */
	fun addManualDose(medicationId: String, day: LocalDate, time: LocalTime) = viewModelScope.launch {
		val dosage = repo.observeSchedules(medicationId).first().firstOrNull()?.dosage
		val takenAt = day.atTime(time).atZone(zone).toInstant().toEpochMilli()
		saveDose(null, DoseEvent(id = newId(), medicationId = medicationId, takenAt = takenAt, status = DoseStatus.TAKEN, dosage = dosage, createdAt = now()))
	}

	/** Отмечает или снимает один симптом дня. */
	/** Избранные отметки пользователя. */
	val favoriteSymptoms: StateFlow<List<String>> = repo.observeFavoriteSymptoms().stateIn(viewModelScope, started, emptyList())

	/** Добавляет отметку в избранное или убирает из него. */
	fun toggleFavoriteSymptom(key: String) = viewModelScope.launch {
		val current = repo.observeFavoriteSymptoms().first()
		repo.saveFavoriteSymptoms(if (key in current) current - key else current + key)
	}

	/** Приводит отметки дня [day] к набору [marks] (ключ → количество): недостающие добавляются, лишние снимаются. */
	fun saveSymptoms(day: LocalDate, marks: Map<String, Int>) = viewModelScope.launch {
		val current = repo.observeSymptoms(day, day).first().associate { it.key to it.count }
		marks.filter { current[it.key] != it.value }.forEach { (key, count) -> repo.setSymptom(day, key, count) }
		(current.keys - marks.keys).forEach { repo.setSymptom(day, it, 0) }
	}

	/**
	 * Быстрая отметка прошлых дней: все приёмы препарата [medicationId] за [day] становятся принятыми (в плановое время)
	 * или, при [taken] = false, снимаются. Остаток пересчитывается так же, как при обычной отметке.
	 */
	fun setDayTaken(medicationId: String, day: LocalDate, taken: Boolean) = viewModelScope.launch {
		dosesOf(medicationId, day).forEach { applyTaken(it, taken) }
	}

	/**
	 * Отметка одного приёма дня (график [scheduleId], плановое время [moment]): принято, пропущено или неизвестно — тогда отметка
	 * снимается. Остаток пересчитывается так же, как при обычной отметке.
	 */
	fun setSlotMark(medicationId: String, scheduleId: String, moment: LocalDateTime, mark: DoseMark) = viewModelScope.launch {
		val dose = dosesOf(medicationId, moment.toLocalDate()).firstOrNull { it.schedule.id == scheduleId && it.plannedAt.toLocalDateTime(zone) == moment }
			?: return@launch
		val previous = dose.event
		val now = now()
		val key = doseKey(dose)
		when (mark) {
			DoseMark.TAKEN -> if (previous?.status != DoseStatus.TAKEN) {
				saveDose(previous, DoseActions.take(previous, key, minOf(dose.plannedAt, now), previous?.dosage ?: dose.schedule.dosage, previous?.note.orEmpty(), now, key.eventId()))
			}
			DoseMark.SKIPPED -> if (previous?.status != DoseStatus.SKIPPED) {
				saveDose(previous, DoseActions.skip(previous, key, previous?.note.orEmpty(), minOf(dose.plannedAt, now), key.eventId()))
			}
			DoseMark.UNKNOWN -> if (previous != null) deleteDose(previous)
		}
	}

	/**
	 * Приём графика [scheduleId] на [moment] как отметка для правки (доза, время, заметка) и единица его дозы. Отметки ещё
	 * нет — заготовка в статусе PLANNED: остаток она не списала, и при сохранении возвращать будет нечего.
	 */
	suspend fun slotForEdit(medicationId: String, scheduleId: String, moment: LocalDateTime): Pair<DoseEvent, com.example.openhealth.domain.DoseUnit>? {
		val dose = dosesOf(medicationId, moment.toLocalDate()).firstOrNull { it.schedule.id == scheduleId && it.plannedAt.toLocalDateTime(zone) == moment }
			?: return null
		return DoseLogic.slotDraft(dose, now(), doseKey(dose).eventId()) to dose.schedule.dosageUnit
	}

	private suspend fun dosesOf(medicationId: String, day: LocalDate): List<PlannedDose> {
		val medications = repo.observeMedications().first().associateBy { it.id }
		val schedules = repo.observeSchedules(medicationId).first()
		val events = repo.observeDoseEvents(day.startOfDayMillis(zone), day.plusDays(1).startOfDayMillis(zone)).first()
		return DoseLogic.plan(day, schedules, medications, events, zone)
	}

	private suspend fun applyTaken(dose: PlannedDose, taken: Boolean) {
		val previous = dose.event
		val now = now()
		when {
			taken && previous?.status != DoseStatus.TAKEN ->
				saveDose(previous, DoseActions.take(previous, doseKey(dose), minOf(dose.plannedAt, now), previous?.dosage ?: dose.schedule.dosage, previous?.note.orEmpty(), now, doseKey(dose).eventId()))
			!taken && previous != null -> deleteDose(previous)
		}
	}

	fun saveMedication(medication: Medication) = viewModelScope.launch {
		val now = now()
		stockLock.withLock { repo.saveMedication(medication.copy(createdAt = created(medication.createdAt, now), updatedAt = now)) }
		onMedicationChanged(medication.id)
	}

	/** Пополняет остаток препарата на [amount]: к остатку на момент сохранения, а не к тому, что был при открытии окна. */
	fun refillStock(medicationId: String, amount: java.math.BigDecimal) = viewModelScope.launch {
		stockLock.withLock {
			val medication = repo.observeMedications().first().firstOrNull { it.id == medicationId } ?: return@launch
			repo.saveMedication(medication.copy(stockAmount = StockCalculator.afterRefill(medication.stockAmount, amount), updatedAt = now()))
		}
		onMedicationChanged(medicationId)
	}

	fun deleteMedication(id: String) = viewModelScope.launch {
		repo.deleteMedication(id)
		onSchedulesChanged()
	}

	fun saveSchedule(schedule: Schedule) = viewModelScope.launch {
		val now = now()
		repo.saveSchedule(schedule.copy(createdAt = created(schedule.createdAt, now), updatedAt = now))
		onSchedulesChanged()
	}

	/**
	 * Правка графика, по которому уже принимали: прежний график завершается (уходит в архив, его приёмы остаются), а правки
	 * становятся новым графиком, который действует с этой же минуты.
	 */
	fun replaceSchedule(old: Schedule, edited: Schedule) = viewModelScope.launch {
		val at = LocalDateTime.now(zone).truncatedTo(ChronoUnit.MINUTES)
		val stamp = now()
		repo.saveSchedule(old.copy(finishedAt = at, updatedAt = stamp))
		repo.saveSchedule(edited.copy(id = newId(), startFrom = at, finishedAt = null, pauses = emptyList(), createdAt = stamp, updatedAt = stamp))
		onSchedulesChanged()
	}

	fun deleteSchedule(schedule: Schedule) = viewModelScope.launch {
		repo.deleteSchedule(schedule.id)
		onSchedulesChanged()
	}

	fun restoreSchedule(schedule: Schedule) = viewModelScope.launch {
		repo.saveSchedule(schedule.copy(deleted = false, updatedAt = now()))
		onSchedulesChanged()
	}

	/** «Завершить»: график уходит в архив, приёмов с этой минуты нет; прошлые приёмы и отметки остаются. */
	fun finishSchedule(schedule: Schedule) = viewModelScope.launch {
		repo.saveSchedule(schedule.copy(finishedAt = LocalDateTime.now(zone).truncatedTo(ChronoUnit.MINUTES), updatedAt = now()))
		onSchedulesChanged()
	}

	/**
	 * Возвращает завершённый график из архива (и отменяет «Завершить»). Время, что график пролежал в архиве, запоминается
	 * паузой: в эти дни приёмов не было и не должно быть. Возврат в ту же минуту (отмена «Завершить») паузы не оставляет.
	 */
	fun resumeSchedule(schedule: Schedule) = viewModelScope.launch {
		repo.saveSchedule(schedule.resumedAt(LocalDateTime.now(zone).truncatedTo(ChronoUnit.MINUTES)).copy(updatedAt = now()))
		onSchedulesChanged()
	}

	/** Отметка планового приёма из чекбокса: [status] = `null` снимает отметку. Фактическое время — сейчас. */
	fun setDoseStatus(dose: PlannedDose, status: DoseStatus?) = viewModelScope.launch {
		val previous = dose.event
		if (status == null) {
			if (previous != null) deleteDose(previous)
			return@launch
		}
		val now = now()
		val marked = when (status) {
			DoseStatus.TAKEN -> DoseActions.take(previous, doseKey(dose), now, previous?.dosage ?: dose.schedule.dosage, previous?.note.orEmpty(), now, doseKey(dose).eventId())
			DoseStatus.SKIPPED -> DoseActions.skip(previous, doseKey(dose), previous?.note.orEmpty(), now, doseKey(dose).eventId())
			else -> DoseLogic.plannedMark(previous, status, dose.medication.id, dose.schedule, dose.plannedAt, now, doseKey(dose).eventId())
		}
		saveDose(previous, marked)
	}

	/** «Принял» со страницы приёма: фактическое время [takenAt] (epoch millis), доза и заметка из полей. */
	fun takeDose(dose: PlannedDose, takenAt: Long, dosage: BigDecimal, note: String) = viewModelScope.launch {
		val previous = dose.event
		saveDose(previous, DoseActions.take(previous, doseKey(dose), takenAt, dosage, note, now(), doseKey(dose).eventId()))
	}

	/** «Пропустил» со страницы приёма. */
	fun skipDose(dose: PlannedDose, note: String) = viewModelScope.launch {
		val previous = dose.event
		saveDose(previous, DoseActions.skip(previous, doseKey(dose), note, now(), doseKey(dose).eventId()))
	}

	private fun doseKey(dose: PlannedDose) = DoseKey(dose.schedule.id, dose.medication.id, dose.plannedAt)

	/** Ручная отметка «выпил» (или её правка): [previous] — прежняя версия, `null` для новой. */
	fun saveManualDose(previous: DoseEvent?, event: DoseEvent) = viewModelScope.launch {
		saveDose(previous, event.copy(status = DoseStatus.TAKEN, deleted = false, createdAt = created(event.createdAt, now())))
	}

	fun deleteManualDose(event: DoseEvent) = viewModelScope.launch { deleteDose(event) }

	/** Отмена удаления ручной отметки: снова списывает остаток. */
	fun restoreManualDose(event: DoseEvent) = viewModelScope.launch {
		saveDose(null, event.copy(deleted = false))
	}

	fun saveRecordType(type: RecordType) = viewModelScope.launch {
		val now = now()
		repo.saveRecordType(
			type.copy(createdAt = created(type.createdAt, now), updatedAt = now, activatedAt = type.activatedAt ?: now.takeIf { type.active }),
		)
		onSchedulesChanged()
	}

	/** Включает или выключает вид; выключенный хранится, но не показывается при записи. */
	fun setRecordTypeActive(type: RecordType, active: Boolean) = viewModelScope.launch {
		val now = now()
		repo.saveRecordType(type.copy(active = active, activatedAt = type.activatedAt ?: now.takeIf { active }, updatedAt = now))
		onSchedulesChanged()
	}

	/** Включает стандартные виды записей (все встроенные, кроме устаревшего «Приём лекарства»). */
	fun activateDefaultTypes() = viewModelScope.launch {
		BuiltinRecordTypes.defaults.forEach { repo.activateTemplate(it.key) }
		onSchedulesChanged()
	}

	/** Включает встроенный вид по шаблону (создаёт его, если его ещё не было). */
	fun activateTemplate(key: BuiltinRecordType) = viewModelScope.launch {
		repo.activateTemplate(key)
		onSchedulesChanged()
	}

	fun deleteRecordType(id: String) = viewModelScope.launch {
		repo.deleteRecordType(id)
		onSchedulesChanged()
	}

	fun saveRecord(record: RecordEntry) = viewModelScope.launch {
		val now = now()
		repo.saveRecord(record.copy(createdAt = created(record.createdAt, now), updatedAt = now))
		// Запись сдвигает отсчёт напоминания о ней
		onSchedulesChanged()
	}

	fun deleteRecord(record: RecordEntry) = viewModelScope.launch {
		repo.deleteRecord(record.id)
		onSchedulesChanged()
	}

	fun restoreRecord(record: RecordEntry) = viewModelScope.launch {
		repo.saveRecord(record.copy(deleted = false, updatedAt = now()))
		onSchedulesChanged()
	}

	/** Сохраняет отметку и пересчитывает остаток её препарата. */
	private suspend fun saveDose(previous: DoseEvent?, next: DoseEvent) {
		repo.saveDoseEvent(next.copy(updatedAt = now()))
		updateStock(next.medicationId, previous, next)
		// Отметка снимает постоянное уведомление приёма: планировщик сверяет отметки
		onSchedulesChanged()
	}

	private suspend fun deleteDose(event: DoseEvent) {
		repo.deleteDoseEvent(event.id)
		updateStock(event.medicationId, event, null)
		onSchedulesChanged()
	}

	/** Ночной порог: приёмы до этого времени относятся к предыдущему дню. Меняет расписание напоминаний. */
	fun saveNightThreshold(time: LocalTime) = viewModelScope.launch {
		repo.saveNightThreshold(time)
		onSchedulesChanged()
	}

	/** Пересчёт остатка по свежему препарату из базы, а не по кэшу экрана: кэш может отставать на одну отметку. */
	private suspend fun updateStock(medicationId: String, previous: DoseEvent?, next: DoseEvent?) {
		val changed = stockLock.withLock {
			val medication = repo.observeMedications().first().firstOrNull { it.id == medicationId } ?: return@withLock false
			val updated = DoseLogic.stockAfter(medication, previous, next, repo.observeSchedules().first())
			if (DoseLogic.sameAmount(updated.stockAmount, medication.stockAmount)) return@withLock false
			repo.saveMedication(updated.copy(updatedAt = now()))
			true
		}
		if (changed) onMedicationChanged(medicationId)
	}

	private fun now(): Long = System.currentTimeMillis()

	private companion object {
		/** За сколько дней назад читаются симптомы для частых симптомов и расчёта цикла. */
		const val SYMPTOM_HISTORY_DAYS = 1100L
	}

	/** Момент создания: у нового объекта (0) — сейчас, у существующего — прежний. */
	private fun created(createdAt: Long, now: Long): Long = if (createdAt > 0) createdAt else now
}
