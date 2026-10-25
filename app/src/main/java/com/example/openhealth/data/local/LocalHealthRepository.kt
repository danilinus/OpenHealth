package com.example.openhealth.data.local

import com.example.openhealth.data.HealthRepository
import com.example.openhealth.domain.DoseEvent
import com.example.openhealth.domain.Medication
import com.example.openhealth.domain.RecordEntry
import com.example.openhealth.domain.RecordType
import com.example.openhealth.domain.Schedule
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Реализация [HealthRepository] поверх Room-базы профиля. [now] — источник времени для меток удаления. */
class LocalHealthRepository(
	private val dao: HealthDao,
	private val now: () -> Long = System::currentTimeMillis,
) : HealthRepository {
	override fun observeMedications(): Flow<List<Medication>> =
		dao.observeMedications().map { list -> list.map { it.toDomain() } }

	override suspend fun saveMedication(medication: Medication) = dao.upsertMedication(medication.toEntity())

	override suspend fun deleteMedication(id: String) = dao.deleteMedicationWithSchedules(id, now())

	override fun observeSchedules(medicationId: String?): Flow<List<Schedule>> =
		dao.observeSchedules(medicationId).map { list -> list.map { it.toDomain() } }

	override suspend fun saveSchedule(schedule: Schedule) = dao.upsertSchedule(schedule.toEntity())

	override suspend fun deleteSchedule(id: String) = dao.markScheduleDeleted(id, now())

	override fun observeDoseEvents(from: Long, to: Long): Flow<List<DoseEvent>> =
		dao.observeDoseEvents(from, to).map { list -> list.map { it.toDomain() } }

	override suspend fun saveDoseEvent(event: DoseEvent) = dao.upsertDoseEvent(event.toEntity())

	override suspend fun deleteDoseEvent(id: String) = dao.markDoseEventDeleted(id, now())

	override fun observeRecordTypes(): Flow<List<RecordType>> =
		dao.observeRecordTypes().map { list -> list.map { it.toDomain() } }

	override suspend fun saveRecordType(type: RecordType) = dao.upsertRecordType(type.toEntity())

	override suspend fun deleteRecordType(id: String) = dao.deleteRecordTypeWithRecords(id, now())

	override fun observeRecords(typeId: String?, from: Long, to: Long): Flow<List<RecordEntry>> =
		dao.observeRecords(typeId, from, to).map { list -> list.map { it.toDomain() } }

	override suspend fun saveRecord(record: RecordEntry) = dao.upsertRecord(record.toEntity())

	override suspend fun deleteRecord(id: String) = dao.markRecordDeleted(id, now())
}
