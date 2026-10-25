package com.example.openhealth.ui.profile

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
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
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
	private val today: LocalDate = LocalDate.now()
	private val started = SharingStarted.WhileSubscribed(5_000)

	/** `null` — данные ещё читаются. */
	val medications: StateFlow<List<Medication>?> = repo.observeMedications().stateIn(viewModelScope, started, null)
	val schedules: StateFlow<List<Schedule>?> = repo.observeSchedules().stateIn(viewModelScope, started, null)
	/** Все виды, включая неактивные: для списка видов. */
	val recordTypes: StateFlow<List<RecordType>?> = repo.observeRecordTypes().stateIn(viewModelScope, started, null)

	/** Только активные виды: для выбора при записи. */
	val activeRecordTypes: StateFlow<List<RecordType>?> = repo.observeRecordTypes(activeOnly = true).stateIn(viewModelScope, started, null)

	/** Все отметки приёма (по графику и вручную), без удалённых: для ленты «Записи». */
	val doses: StateFlow<List<DoseEvent>?> = repo.observeDoseEvents(Long.MIN_VALUE, Long.MAX_VALUE).stateIn(viewModelScope, started, null)

	/** Ночной порог профиля; `null` — ещё читается. */
	val nightThreshold: StateFlow<LocalTime?> = repo.observeNightThreshold().stateIn(viewModelScope, started, null)

	/** Видимые вкладки нижней панели в порядке показа; `null` — ещё читаются. */
	val visibleTabs: StateFlow<List<ProfileTab>?> = repo.observeVisibleTabs().stateIn(viewModelScope, started, null)

	val allRecords: StateFlow<List<RecordEntry>?> = repo.observeRecords().stateIn(viewModelScope, started, null)

	/** Виды, по которым сегодня пора сделать запись (напоминание о записи вида). */
	val dueRecordTypes: StateFlow<List<RecordType>?> = combine(activeRecordTypes, allRecords) { types, records ->
		if (types == null || records == null) null else types.filter { isDueToday(it, records) }
	}.stateIn(viewModelScope, started, null)

	private fun isDueToday(type: RecordType, records: List<RecordEntry>): Boolean {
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

	private val todayEvents: StateFlow<List<DoseEvent>?> = repo
		.observeDoseEvents(today.startOfDayMillis(zone), today.plusDays(1).startOfDayMillis(zone))
		.stateIn(viewModelScope, started, null)

	/** Ручные отметки «выпил» за сегодня: без графика. */
	val manualToday: StateFlow<List<DoseEvent>?> = todayEvents
		.map { events -> events?.filter { it.scheduleId == null } }
		.stateIn(viewModelScope, started, null)

	/** Плановые приёмы на сегодня с отметками. Вычисления — на Default. */
	val plan: StateFlow<List<PlannedDose>?> = combine(medications, schedules, todayEvents) { meds, scheds, events ->
		if (meds == null || scheds == null || events == null) {
			null
		} else {
			DoseLogic.plan(today, scheds, meds.associateBy { it.id }, events, zone)
		}
	}.flowOn(Dispatchers.Default).stateIn(viewModelScope, started, null)

	private val typeFilter = MutableStateFlow<String?>(null)

	/** Выбранный вид записей; `null` — все записи. */
	val recordFilter: StateFlow<String?> = typeFilter.asStateFlow()

	@OptIn(ExperimentalCoroutinesApi::class)
	val records: StateFlow<List<RecordEntry>?> = typeFilter
		.flatMapLatest { repo.observeRecords(it) }
		.stateIn(viewModelScope, started, null)

	fun filterRecords(typeId: String?) {
		typeFilter.value = typeId
	}

	fun newId(): String = UUID.randomUUID().toString()

	fun saveMedication(medication: Medication) = viewModelScope.launch {
		repo.saveMedication(medication.copy(updatedAt = now()))
		onMedicationChanged(medication.id)
	}

	fun deleteMedication(id: String) = viewModelScope.launch {
		repo.deleteMedication(id)
		onSchedulesChanged()
	}

	fun saveSchedule(schedule: Schedule) = viewModelScope.launch {
		repo.saveSchedule(schedule.copy(updatedAt = now()))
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
		saveDose(previous, event.copy(status = DoseStatus.TAKEN, deleted = false))
	}

	fun deleteManualDose(event: DoseEvent) = viewModelScope.launch { deleteDose(event) }

	/** Отмена удаления ручной отметки: снова списывает остаток. */
	fun restoreManualDose(event: DoseEvent) = viewModelScope.launch {
		saveDose(null, event.copy(deleted = false))
	}

	fun saveRecordType(type: RecordType) = viewModelScope.launch {
		val now = now()
		repo.saveRecordType(type.copy(updatedAt = now, activatedAt = type.activatedAt ?: now.takeIf { type.active }))
	}

	/** Включает или выключает вид; выключенный хранится, но не показывается при записи. */
	fun setRecordTypeActive(type: RecordType, active: Boolean) = viewModelScope.launch {
		val now = now()
		repo.saveRecordType(type.copy(active = active, activatedAt = type.activatedAt ?: now.takeIf { active }, updatedAt = now))
	}

	/** Включает встроенный вид по шаблону (создаёт его, если его ещё не было). */
	fun activateTemplate(key: BuiltinRecordType) = viewModelScope.launch {
		repo.activateTemplate(key)
	}

	fun deleteRecordType(id: String) = viewModelScope.launch {
		repo.deleteRecordType(id)
		if (typeFilter.value == id) typeFilter.value = null
	}

	fun saveRecord(record: RecordEntry) = viewModelScope.launch {
		repo.saveRecord(record.copy(updatedAt = now()))
	}

	fun deleteRecord(record: RecordEntry) = viewModelScope.launch { repo.deleteRecord(record.id) }

	fun restoreRecord(record: RecordEntry) = viewModelScope.launch {
		repo.saveRecord(record.copy(deleted = false, updatedAt = now()))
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

	private suspend fun updateStock(medicationId: String, previous: DoseEvent?, next: DoseEvent?) {
		val medication = medications.value?.firstOrNull { it.id == medicationId } ?: return
		val updated = DoseLogic.stockAfter(medication, previous, next)
		if (!DoseLogic.sameAmount(updated.stockAmount, medication.stockAmount)) {
			repo.saveMedication(updated.copy(updatedAt = now()))
			onMedicationChanged(medicationId)
		}
	}

	private fun now(): Long = System.currentTimeMillis()
}
