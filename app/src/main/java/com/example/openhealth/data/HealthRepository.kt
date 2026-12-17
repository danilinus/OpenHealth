package com.example.openhealth.data

import com.example.openhealth.domain.LabFile
import com.example.openhealth.domain.BuiltinRecordType
import com.example.openhealth.domain.DoseEvent
import com.example.openhealth.domain.DoseKey
import com.example.openhealth.domain.LabPanel
import com.example.openhealth.domain.LabValue
import com.example.openhealth.domain.Medication
import com.example.openhealth.domain.MeasurementSchedule
import com.example.openhealth.domain.SymptomEntry
import com.example.openhealth.domain.PlannedDose
import com.example.openhealth.domain.ProfileTab
import com.example.openhealth.domain.RecordEntry
import com.example.openhealth.domain.RecordType
import com.example.openhealth.domain.Schedule
import kotlinx.coroutines.flow.Flow
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime

/**
 * Данные одного профиля. UI работает только через этот интерфейс.
 * Диапазоны `from`/`to` — epoch millis, `to` не включается. Удаление мягкое; observe-методы удалённое не отдают.
 * `save*` сохраняет объект как есть: `updatedAt` задаёт вызывающий код.
 */
interface HealthRepository {
	fun observeMedications(): Flow<List<Medication>>
	suspend fun saveMedication(medication: Medication)
	/** Помечает препарат и его графики удалёнными. */
	suspend fun deleteMedication(id: String)

	/** Графики; при [medicationId] — только графики этого препарата. Графиков у препарата может быть сколько угодно. */
	fun observeSchedules(medicationId: String? = null): Flow<List<Schedule>>
	suspend fun saveSchedule(schedule: Schedule)
	suspend fun deleteSchedule(id: String)

	/** Приёмы и пропуски, момент которых (плановый, а без него фактический) попадает в диапазон. */
	fun observeDoseEvents(from: Long, to: Long): Flow<List<DoseEvent>>
	suspend fun saveDoseEvent(event: DoseEvent)
	suspend fun deleteDoseEvent(id: String)

	/** Запись приёма по графику и плановому моменту (epoch millis); `null`, если её нет. */
	suspend fun doseFor(scheduleId: String, plannedAt: Long): DoseEvent?

	/**
	 * Правит запланированный приём до отметки: дозировку и заметку. Создаёт запись со статусом PLANNED
	 * или обновляет существующую. Если приём уже отмечен (TAKEN/SKIPPED/MISSED) — [IllegalStateException].
	 */
	suspend fun editPlannedDose(scheduleId: String, medicationId: String, plannedAt: Long, dosage: BigDecimal, note: String)

	/**
	 * «Отложить»: приём показывается на [untilMillis] вместо планового времени (статус SNOOZED).
	 * Нельзя для уже отмеченного приёма ([IllegalArgumentException]); момент должен быть в будущем.
	 */
	suspend fun snoozeDose(key: DoseKey, untilMillis: Long)

	/**
	 * «Принял». [takenAt] — фактическое время (по умолчанию пользователь вводит «сейчас», можно задним числом).
	 * Снимает отсрочку. Ночное правило для привязки к плановому дню считается по [takenAt] (см. DoseAttribution).
	 */
	suspend fun markTaken(key: DoseKey, takenAt: Long, dosage: BigDecimal?, note: String)

	/** «Пропустил». Снимает отсрочку. */
	suspend fun markSkipped(key: DoseKey, note: String = "")

	/** Снимает отсрочку: приём снова показывается на плановом времени (статус PLANNED). */
	suspend fun clearSnooze(key: DoseKey)

	/** Все плановые приёмы графиков за даты [from]..[to] включительно, со статусом отметки (`null` — отметки нет). */
	suspend fun plannedDoses(from: LocalDate, to: LocalDate): List<PlannedDose>

	/**
	 * Помечает пропущенными приёмы, срок которых прошёл (см. DoseAttribution.deadline) и которые не отмечены.
	 * Смотрит [lookbackDays] дней назад. Возвращает число помеченных. Вызывать при старте и по будильнику.
	 */
	suspend fun markOverdueDoses(lookbackDays: Long = 31): Int

	/** Ночной порог: отметки раньше него относятся к приёму предыдущего дня. По умолчанию 05:00. */
	fun observeNightThreshold(): Flow<LocalTime>
	suspend fun saveNightThreshold(time: LocalTime)

	/** Через сколько месяцев без новых значений показатель анализов уходит в «Устаревшие»; 0 — не отделять. По умолчанию 6. */
	fun observeLabStaleMonths(): Flow<Int>
	suspend fun saveLabStaleMonths(months: Int)

	/** Картинки наборов и названия лабораторий, к которым они относятся (путь картинки → названия). */
	fun observeLabImageNames(): Flow<Map<String, List<String>>>
	suspend fun saveLabImageNames(names: Map<String, List<String>>)

	/** Виды записей; при [activeOnly] — только активные. */
	fun observeRecordTypes(activeOnly: Boolean = false): Flow<List<RecordType>>
	suspend fun saveRecordType(type: RecordType)
	/** Помечает вид и все его записи удалёнными. */
	suspend fun deleteRecordType(id: String)
	/**
	 * Активирует встроенный шаблон: включает уже созданный вид или создаёт его из шаблона.
	 * Момент активации (activatedAt) — отсчёт для напоминания, если записей ещё нет.
	 */
	suspend fun activateTemplate(key: BuiltinRecordType): RecordType

	/** Записи; при [typeId] — только записи этого вида. */
	fun observeRecords(typeId: String? = null, from: Long = Long.MIN_VALUE, to: Long = Long.MAX_VALUE): Flow<List<RecordEntry>>
	suspend fun saveRecord(record: RecordEntry)
	/** Запись по id, в том числе удалённая; `null` — такой записи не было. Нужна импорту, чтобы не вернуть удалённое. */
	suspend fun findRecord(id: String): RecordEntry?
	suspend fun deleteRecord(id: String)

	/** Наборы анализов. */
	fun observeLabPanels(): Flow<List<LabPanel>>
	suspend fun saveLabPanel(panel: LabPanel)
	/** Помечает набор и все его значения удалёнными. */
	suspend fun deleteLabPanel(id: String)

	/** Значения анализов (все наборы; фильтровать по panelId на стороне вызывающего). */
	/** Файлы наборов анализов (без удалённых), по времени добавления. */
	fun observeLabFiles(): Flow<List<LabFile>>
	suspend fun saveLabFile(file: LabFile)
	suspend fun deleteLabFile(id: String)

	fun observeLabValues(): Flow<List<LabValue>>
	suspend fun saveLabValue(value: LabValue)
	suspend fun deleteLabValue(id: String)

	/** Все приёмы и отметки (без диапазона): для синхронизации с сервером. */
	suspend fun allDoseEvents(): List<DoseEvent>

	/** Момент последнего изменения данных профиля (epoch millis, 0 — данных нет): сигнал для синхронизации. */
	fun observeLastChange(): Flow<Long>

	/** Число принятых приёмов по каждому графику (id графика → число) — прогресс текущего курса. */
	fun observeTakenCounts(): Flow<Map<String, Int>>

	/** Графики измерений (вес, давление…); при [typeId] — только этого вида. */
	fun observeMeasurementSchedules(typeId: String? = null): Flow<List<MeasurementSchedule>>
	suspend fun saveMeasurementSchedule(schedule: MeasurementSchedule)
	suspend fun deleteMeasurementSchedule(id: String)
	/** Удаляет все графики вида: измерение пропадает из «Лечения», записи остаются. */
	suspend fun deleteMeasurementSchedulesFor(typeId: String)

	/** Симптомы, отмеченные за дни [from]..[to] включительно. */
	fun observeSymptoms(from: LocalDate, to: LocalDate): Flow<List<SymptomEntry>>
	/** Ставит отметку [key] на день [day] с количеством [count]; 0 снимает отметку. */
	suspend fun setSymptom(day: LocalDate, key: String, count: Int)

	/** Избранные отметки пользователя (ключи каталога) в порядке добавления. */
	fun observeFavoriteSymptoms(): Flow<List<String>>
	suspend fun saveFavoriteSymptoms(keys: List<String>)

	/** Период сводки (дней) для каждого препарата и измерения; нет записи — период по умолчанию. */
	fun observeSummaryPeriods(): Flow<Map<String, Int>>
	suspend fun saveSummaryPeriod(itemId: String, days: Int)

	/** Пропущенные плановые измерения (ключи `MeasurementPlan.slotKey`): они больше не ждут записи и напоминания. */
	/** Свои референсы профиля: только заданные в профиле границы, остальное берётся из настроек приложения. */
	fun observeReferences(): Flow<com.example.openhealth.domain.ReferenceBook>

	suspend fun saveReferences(book: com.example.openhealth.domain.ReferenceBook)

	fun observeSkippedMeasurements(): Flow<Set<String>>
	suspend fun saveSkippedMeasurements(keys: Set<String>)

	/** Видимые вкладки профиля в порядке показа (минимум две). По умолчанию — все. */
	fun observeVisibleTabs(): Flow<List<ProfileTab>>
	suspend fun saveVisibleTabs(tabs: List<ProfileTab>)
}
