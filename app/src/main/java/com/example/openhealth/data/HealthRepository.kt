package com.example.openhealth.data

import com.example.openhealth.domain.DoseEvent
import com.example.openhealth.domain.Medication
import com.example.openhealth.domain.RecordEntry
import com.example.openhealth.domain.RecordType
import com.example.openhealth.domain.Schedule
import kotlinx.coroutines.flow.Flow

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

	/** Графики; при [medicationId] — только графики этого препарата. */
	fun observeSchedules(medicationId: String? = null): Flow<List<Schedule>>
	suspend fun saveSchedule(schedule: Schedule)
	suspend fun deleteSchedule(id: String)

	/** Приёмы и пропуски, момент которых (плановый, а без него фактический) попадает в диапазон. */
	fun observeDoseEvents(from: Long, to: Long): Flow<List<DoseEvent>>
	suspend fun saveDoseEvent(event: DoseEvent)
	suspend fun deleteDoseEvent(id: String)

	fun observeRecordTypes(): Flow<List<RecordType>>
	suspend fun saveRecordType(type: RecordType)
	/** Помечает вид и все его записи удалёнными. */
	suspend fun deleteRecordType(id: String)

	/** Записи; при [typeId] — только записи этого вида. */
	fun observeRecords(typeId: String? = null, from: Long = Long.MIN_VALUE, to: Long = Long.MAX_VALUE): Flow<List<RecordEntry>>
	suspend fun saveRecord(record: RecordEntry)
	suspend fun deleteRecord(id: String)
}
