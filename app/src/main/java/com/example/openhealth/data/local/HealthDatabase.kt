package com.example.openhealth.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.TypeConverters
import kotlinx.coroutines.flow.Flow

/** Все запросы к базе профиля. Удаление мягкое: строки помечаются deleted = 1, выборки их не отдают. */
@Dao
interface HealthDao {
	@Query("SELECT * FROM medications WHERE deleted = 0 ORDER BY name")
	fun observeMedications(): Flow<List<MedicationEntity>>

	@Insert(onConflict = OnConflictStrategy.REPLACE)
	suspend fun upsertMedication(item: MedicationEntity)

	@Query("UPDATE medications SET deleted = 1, updatedAt = :now WHERE id = :id")
	suspend fun markMedicationDeleted(id: String, now: Long)

	@Query("SELECT * FROM schedules WHERE deleted = 0 AND (:medicationId IS NULL OR medicationId = :medicationId) ORDER BY startDate, id")
	fun observeSchedules(medicationId: String?): Flow<List<ScheduleEntity>>

	@Insert(onConflict = OnConflictStrategy.REPLACE)
	suspend fun upsertSchedule(item: ScheduleEntity)

	@Query("UPDATE schedules SET deleted = 1, updatedAt = :now WHERE id = :id")
	suspend fun markScheduleDeleted(id: String, now: Long)

	@Query("UPDATE schedules SET deleted = 1, updatedAt = :now WHERE medicationId = :medicationId AND deleted = 0")
	suspend fun markSchedulesDeletedFor(medicationId: String, now: Long)

	/** Момент события — запланированный, а если его нет (ручная запись), то момент отметки. */
	@Query(
		"SELECT * FROM dose_events WHERE deleted = 0 AND COALESCE(plannedAt, takenAt) >= :from AND COALESCE(plannedAt, takenAt) < :to " +
			"ORDER BY COALESCE(plannedAt, takenAt)",
	)
	fun observeDoseEvents(from: Long, to: Long): Flow<List<DoseEventEntity>>

	@Insert(onConflict = OnConflictStrategy.REPLACE)
	suspend fun upsertDoseEvent(item: DoseEventEntity)

	@Query("UPDATE dose_events SET deleted = 1, updatedAt = :now WHERE id = :id")
	suspend fun markDoseEventDeleted(id: String, now: Long)

	@Query("SELECT * FROM record_types WHERE deleted = 0 ORDER BY sortOrder, name")
	fun observeRecordTypes(): Flow<List<RecordTypeEntity>>

	@Insert(onConflict = OnConflictStrategy.REPLACE)
	suspend fun upsertRecordType(item: RecordTypeEntity)

	@Query("UPDATE record_types SET deleted = 1, updatedAt = :now WHERE id = :id")
	suspend fun markRecordTypeDeleted(id: String, now: Long)

	@Query("SELECT * FROM record_entries WHERE deleted = 0 AND (:typeId IS NULL OR typeId = :typeId) AND recordedAt >= :from AND recordedAt < :to ORDER BY recordedAt DESC")
	fun observeRecords(typeId: String?, from: Long, to: Long): Flow<List<RecordEntryEntity>>

	@Insert(onConflict = OnConflictStrategy.REPLACE)
	suspend fun upsertRecord(item: RecordEntryEntity)

	@Query("UPDATE record_entries SET deleted = 1, updatedAt = :now WHERE id = :id")
	suspend fun markRecordDeleted(id: String, now: Long)

	@Query("UPDATE record_entries SET deleted = 1, updatedAt = :now WHERE typeId = :typeId AND deleted = 0")
	suspend fun markRecordsDeletedFor(typeId: String, now: Long)

	/** Удаляет препарат вместе с его графиками. */
	@Transaction
	suspend fun deleteMedicationWithSchedules(id: String, now: Long) {
		markMedicationDeleted(id, now)
		markSchedulesDeletedFor(id, now)
	}

	/** Удаляет вид записей вместе с его записями. */
	@Transaction
	suspend fun deleteRecordTypeWithRecords(id: String, now: Long) {
		markRecordTypeDeleted(id, now)
		markRecordsDeletedFor(id, now)
	}
}

/** База одного профиля: файл `profile_<id>.db`. */
@Database(
	entities = [
		MedicationEntity::class, ScheduleEntity::class, DoseEventEntity::class,
		RecordTypeEntity::class, RecordEntryEntity::class,
	],
	version = 1,
	exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class HealthDatabase : RoomDatabase() {
	abstract fun dao(): HealthDao
}
