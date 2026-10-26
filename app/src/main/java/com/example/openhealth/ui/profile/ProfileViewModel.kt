package com.example.openhealth.ui.profile

import com.example.openhealth.domain.BuiltinRecordTypes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.openhealth.data.HealthRepository
import com.example.openhealth.domain.BuiltinRecordType
import com.example.openhealth.domain.DoseActions
import com.example.openhealth.domain.DoseEvent
import com.example.openhealth.domain.DoseKey
import com.example.openhealth.domain.DoseStatus
import com.example.openhealth.domain.ProfileTab
import com.example.openhealth.domain.ProfileTabs
import com.example.openhealth.domain.RecordReminders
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

	val allRecords: StateFlow<List<RecordEntry>?> = repo.observeRecords().stateIn(viewModelScope, started, null)

	/** Виды, по которым сегодня пора сделать запись (напоминание о записи вида). */
	val dueRecordTypes: StateFlow<List<RecordType>?> = combine(activeRecordTypes, allRecords, now) { types, records, time ->
		if (types == null || records == null) null else types.filter { isDueToday(it, records, time.toLocalDate()) }
	}.flowOn(Dispatchers.Default).stateIn(viewModelScope, started, null)

	private fun isDueToday(type: RecordType, records: List<RecordEntry>, today: LocalDate): Boolean {
		if (type.reminder.enabled.not()) return false
		val last = records.filter { it.typeId == type.id }.maxOfOrNull { it.recordedAt }
		val anchor = RecordReminders.anchor(last, type.activatedAt) ?: return false
		// ближайшее напоминание после начала сегодняшнего дня: если оно сегодня — вид «должен» запись
		val beforeToday = today.atStartOfDay().minusSeconds(1)
		val next = RecordReminders.next(type, anchor.toLocalDateTime(zone), beforeToday) ?: return false
		return next.toLocalDate() == today
	}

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

	/** Ручные отметки «выпил» за выбранный день: без графика. */
	val manualDoses: StateFlow<List<DoseEvent>?> = dayEvents
		.map { events -> events?.filter { it.scheduleId == null && it.status == DoseStatus.TAKEN } }
		.stateIn(viewModelScope, started, null)

	/** Записи (вес, давление…) за выбранный день, новые сверху. */
	@OptIn(ExperimentalCoroutinesApi::class)
	val dayRecords: StateFlow<List<RecordEntry>?> = selectedDay
		.flatMapLatest { day ->
			if (day == null) flowOf(null) else repo.observeRecords(null, day.startOfDayMillis(zone), day.plusDays(1).startOfDayMillis(zone))
		}
		.stateIn(viewModelScope, started, null)

	/** Плановые приёмы выбранного дня с отметками. Вычисления — на Default. */
	val plan: StateFlow<List<PlannedDose>?> = combine(medications, schedules, dayEvents, selectedDay) { meds, scheds, events, day ->
		if (meds == null || scheds == null || events == null || day == null) {
			null
		} else {
			DoseLogic.plan(day, scheds, meds.associateBy { it.id }, events, zone)
		}
	}.flowOn(Dispatchers.Default).stateIn(viewModelScope, started, null)

	fun newId(): String = UUID.randomUUID().toString()

	fun saveMedication(medication: Medication) = viewModelScope.launch {
		val now = now()
		stockLock.withLock { repo.saveMedication(medication.copy(createdAt = created(medication.createdAt, now), updatedAt = now)) }
		onMedicationChanged(medication.id)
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

	fun deleteSchedule(schedule: Schedule) = viewModelScope.launch {
		repo.deleteSchedule(schedule.id)
		onSchedulesChanged()
	}

	fun restoreSchedule(schedule: Schedule) = viewModelScope.launch {
		repo.saveSchedule(schedule.copy(deleted = false, updatedAt = now()))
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
			DoseStatus.TAKEN -> DoseActions.take(previous, doseKey(dose), now, previous?.dosage ?: dose.schedule.dosage, previous?.note.orEmpty(), now, newId())
			DoseStatus.SKIPPED -> DoseActions.skip(previous, doseKey(dose), previous?.note.orEmpty(), now, newId())
			else -> DoseLogic.plannedMark(previous, status, dose.medication.id, dose.schedule, dose.plannedAt, now, newId())
		}
		saveDose(previous, marked)
	}

	/** «Принял» со страницы приёма: фактическое время [takenAt] (epoch millis), доза и заметка из полей. */
	fun takeDose(dose: PlannedDose, takenAt: Long, dosage: BigDecimal, note: String) = viewModelScope.launch {
		val previous = dose.event
		saveDose(previous, DoseActions.take(previous, doseKey(dose), takenAt, dosage, note, now(), newId()))
	}

	/** «Пропустил» со страницы приёма. */
	fun skipDose(dose: PlannedDose, note: String) = viewModelScope.launch {
		val previous = dose.event
		saveDose(previous, DoseActions.skip(previous, doseKey(dose), note, now(), newId()))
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

	/** Момент создания: у нового объекта (0) — сейчас, у существующего — прежний. */
	private fun created(createdAt: Long, now: Long): Long = if (createdAt > 0) createdAt else now
}
