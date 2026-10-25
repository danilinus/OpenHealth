package com.example.openhealth.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import com.example.openhealth.domain.BuiltinRecordType
import com.example.openhealth.domain.DoseUnit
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

	@Query("SELECT * FROM record_types WHERE deleted = 0 AND (:activeOnly = 0 OR active = 1) ORDER BY sortOrder, name")
	fun observeRecordTypes(activeOnly: Boolean): Flow<List<RecordTypeEntity>>

	@Query("SELECT * FROM record_types WHERE deleted = 0 AND builtinKey = :key LIMIT 1")
	suspend fun findBuiltinRecordType(key: BuiltinRecordType): RecordTypeEntity?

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

	@Query("SELECT * FROM settings WHERE key = :key")
	fun observeSetting(key: String): Flow<SettingEntity?>

	@Insert(onConflict = OnConflictStrategy.REPLACE)
	suspend fun upsertSetting(item: SettingEntity)

	/** Приёмы по графикам с плановым моментом в диапазоне (для статуса уже запланированных приёмов). */
	@Query("SELECT * FROM dose_events WHERE deleted = 0 AND scheduleId IS NOT NULL AND plannedAt >= :from AND plannedAt < :to")
	suspend fun plannedDosesBetween(from: Long, to: Long): List<DoseEventEntity>

	/** Запись приёма по графику и плановому моменту; `null`, если её ещё нет. */
	@Query("SELECT * FROM dose_events WHERE deleted = 0 AND scheduleId = :scheduleId AND plannedAt = :plannedAt LIMIT 1")
	suspend fun doseFor(scheduleId: String, plannedAt: Long): DoseEventEntity?

	@Query("SELECT * FROM lab_panels WHERE deleted = 0 ORDER BY date DESC, name")
	fun observeLabPanels(): Flow<List<LabPanelEntity>>

	@Insert(onConflict = OnConflictStrategy.REPLACE)
	suspend fun upsertLabPanel(item: LabPanelEntity)

	@Query("UPDATE lab_panels SET deleted = 1, updatedAt = :now WHERE id = :id")
	suspend fun markLabPanelDeleted(id: String, now: Long)

	@Query("UPDATE lab_values SET deleted = 1, updatedAt = :now WHERE panelId = :panelId AND deleted = 0")
	suspend fun markLabValuesDeletedFor(panelId: String, now: Long)

	@Query("SELECT * FROM lab_values WHERE deleted = 0")
	fun observeLabValues(): Flow<List<LabValueEntity>>

	@Insert(onConflict = OnConflictStrategy.REPLACE)
	suspend fun upsertLabValue(item: LabValueEntity)

	@Query("UPDATE lab_values SET deleted = 1, updatedAt = :now WHERE id = :id")
	suspend fun markLabValueDeleted(id: String, now: Long)

	/** Удаляет набор анализов вместе с его значениями. */
	@Transaction
	suspend fun deleteLabPanelWithValues(id: String, now: Long) {
		markLabPanelDeleted(id, now)
		markLabValuesDeletedFor(id, now)
	}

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

/**
 * База одного профиля: файл `profile_<id>.db`.
 * Версия 2: единицы приёма — enum, срок годности и картинка препарата, заметка графика, активность и напоминание видов записей,
 * таблица настроек профиля.
 */
@Database(
	entities = [
		MedicationEntity::class, ScheduleEntity::class, DoseEventEntity::class,
		RecordTypeEntity::class, RecordEntryEntity::class, SettingEntity::class,
		LabPanelEntity::class, LabValueEntity::class,
	],
	version = 4,
	exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class HealthDatabase : RoomDatabase() {
	abstract fun dao(): HealthDao

	companion object {
		/** Старые свободные подписи единиц (версия 1) → имена [DoseUnit]. Всё неизвестное становится OTHER. */
		private val LEGACY_UNITS = mapOf(
			"шт." to DoseUnit.PIECE, "шт" to DoseUnit.PIECE, "штуки" to DoseUnit.PIECE,
			"таб." to DoseUnit.TABLET, "таб" to DoseUnit.TABLET, "таблетки" to DoseUnit.TABLET, "таблетка" to DoseUnit.TABLET,
			"капс." to DoseUnit.CAPSULE, "капс" to DoseUnit.CAPSULE, "капсулы" to DoseUnit.CAPSULE, "капсула" to DoseUnit.CAPSULE,
			"мл" to DoseUnit.ML,
			"мл раствора" to DoseUnit.ML_SOLUTION,
			"капли" to DoseUnit.DROP, "кап." to DoseUnit.DROP,
			"доза" to DoseUnit.DOSE,
			"ампула" to DoseUnit.AMPOULE, "ампулы" to DoseUnit.AMPOULE,
			"пакетик" to DoseUnit.SACHET, "пакетики" to DoseUnit.SACHET,
			"пуфф" to DoseUnit.PUFF, "пуффы" to DoseUnit.PUFF,
			"ИЕ" to DoseUnit.IU,
			"мг" to DoseUnit.MG,
			"г" to DoseUnit.G,
			"мкг" to DoseUnit.MCG,
		)

		private fun legacyUnitCase(column: String): String =
			"CASE $column " + LEGACY_UNITS.entries.joinToString(" ") { "WHEN '${it.key}' THEN '${it.value.name}'" } + " ELSE '${DoseUnit.OTHER.name}' END"

		/** 1→2: единицы в enum, срок годности и картинка препарата, заметка-шаблон графика, видов записей — активность и напоминание, настройки. */
		val MIGRATION_1_2 = object : Migration(1, 2) {
			override fun migrate(connection: SQLiteConnection) {
				connection.execSQL("ALTER TABLE medications ADD COLUMN expiryDate INTEGER")
				connection.execSQL("ALTER TABLE medications ADD COLUMN imagePath TEXT")
				connection.execSQL("UPDATE medications SET unit = ${legacyUnitCase("unit")}, stockUnit = ${legacyUnitCase("stockUnit")}")

				connection.execSQL("UPDATE schedules SET dosageUnit = ${legacyUnitCase("dosageUnit")}")
				connection.execSQL("ALTER TABLE schedules ADD COLUMN timingNote TEXT NOT NULL DEFAULT 'BY_TIME'")

				// уже созданные виды считаются активными: в версии 1 они всегда показывались
				connection.execSQL("ALTER TABLE record_types ADD COLUMN active INTEGER NOT NULL DEFAULT 1")
				connection.execSQL("ALTER TABLE record_types ADD COLUMN activatedAt INTEGER")
				connection.execSQL("ALTER TABLE record_types ADD COLUMN reminderEnabled INTEGER NOT NULL DEFAULT 0")
				connection.execSQL("ALTER TABLE record_types ADD COLUMN reminderIntervalDays INTEGER NOT NULL DEFAULT 1")
				connection.execSQL("ALTER TABLE record_types ADD COLUMN reminderTime TEXT NOT NULL DEFAULT '09:00'")

				connection.execSQL("CREATE TABLE IF NOT EXISTS `settings` (`key` TEXT NOT NULL, `value` TEXT NOT NULL, PRIMARY KEY(`key`))")
			}
		}

		/** 2→3: анализы — наборы и значения. */
		val MIGRATION_2_3 = object : Migration(2, 3) {
			override fun migrate(connection: SQLiteConnection) {
				connection.execSQL(
					"CREATE TABLE IF NOT EXISTS `lab_panels` (`id` TEXT NOT NULL, `date` INTEGER NOT NULL, `name` TEXT NOT NULL, " +
						"`laboratory` TEXT NOT NULL, `note` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
						"`deleted` INTEGER NOT NULL, PRIMARY KEY(`id`))",
				)
				connection.execSQL("CREATE INDEX IF NOT EXISTS `index_lab_panels_deleted` ON `lab_panels` (`deleted`)")
				connection.execSQL(
					"CREATE TABLE IF NOT EXISTS `lab_values` (`id` TEXT NOT NULL, `panelId` TEXT NOT NULL, `parameterName` TEXT NOT NULL, " +
						"`value` TEXT NOT NULL, `unit` TEXT NOT NULL, `refMin` TEXT, `refMax` TEXT, `createdAt` INTEGER NOT NULL, " +
						"`updatedAt` INTEGER NOT NULL, `deleted` INTEGER NOT NULL, PRIMARY KEY(`id`))",
				)
				connection.execSQL("CREATE INDEX IF NOT EXISTS `index_lab_values_panelId` ON `lab_values` (`panelId`)")
				connection.execSQL("CREATE INDEX IF NOT EXISTS `index_lab_values_deleted` ON `lab_values` (`deleted`)")
			}
		}

		/** 3→4: отсрочка приёма — момент, на который отложен (snoozedUntil). */
		val MIGRATION_3_4 = object : Migration(3, 4) {
			override fun migrate(connection: SQLiteConnection) {
				connection.execSQL("ALTER TABLE dose_events ADD COLUMN snoozedUntil INTEGER")
			}
		}

		/** Все миграции базы профиля по порядку. Новая версия — сюда же, иначе открытие падает. */
		val MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
	}
}
