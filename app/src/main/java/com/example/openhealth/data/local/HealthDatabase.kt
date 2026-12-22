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
import com.example.openhealth.domain.PeriodType
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.flow.Flow

/** Строка выборки: график и число его принятых приёмов. */
data class TakenCountRow(val scheduleId: String, val n: Int)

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

	/** Принятые приёмы графиков с курсом по количеству: по ним считается, когда курс закончится. */
	@Query("SELECT * FROM dose_events WHERE deleted = 0 AND status = 'TAKEN' AND scheduleId IN (SELECT id FROM schedules WHERE deleted = 0 AND takeAmount IS NOT NULL)")
	fun observeAmountCourseEvents(): Flow<List<DoseEventEntity>>

	@Insert(onConflict = OnConflictStrategy.REPLACE)
	suspend fun upsertSchedule(item: ScheduleEntity)

	@Query("UPDATE schedules SET deleted = 1, updatedAt = :now WHERE id = :id")
	suspend fun markScheduleDeleted(id: String, now: Long)

	@Query("UPDATE schedules SET deleted = 1, updatedAt = :now WHERE medicationId = :medicationId AND deleted = 0")
	suspend fun markSchedulesDeletedFor(medicationId: String, now: Long)

	/**
	 * События дня: запланированные ищутся по локальному времени слота ([fromLocal]..[toLocal], см. [DoseEventEntity.plannedLocal]),
	 * ручные (без плана) — по моменту отметки ([from]..[to], epoch millis). Так смена часового пояса не теряет отметки.
	 */
	@Query(
		"SELECT * FROM dose_events WHERE deleted = 0 AND ((plannedLocal IS NOT NULL AND plannedLocal >= :fromLocal AND plannedLocal < :toLocal) " +
			"OR (plannedLocal IS NULL AND takenAt >= :from AND takenAt < :to)) ORDER BY COALESCE(plannedLocal, takenAt)",
	)
	fun observeDoseEvents(fromLocal: Long, toLocal: Long, from: Long, to: Long): Flow<List<DoseEventEntity>>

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

	@Query("SELECT * FROM record_entries WHERE id = :id")
	suspend fun recordById(id: String): RecordEntryEntity?

	@Query("UPDATE record_entries SET deleted = 1, updatedAt = :now WHERE id = :id")
	suspend fun markRecordDeleted(id: String, now: Long)

	@Query("UPDATE record_entries SET deleted = 1, updatedAt = :now WHERE typeId = :typeId AND deleted = 0")
	suspend fun markRecordsDeletedFor(typeId: String, now: Long)

	@Query("SELECT * FROM settings WHERE key = :key")
	fun observeSetting(key: String): Flow<SettingEntity?>

	@Insert(onConflict = OnConflictStrategy.REPLACE)
	suspend fun upsertSetting(item: SettingEntity)

	/** Приёмы по графикам с плановым моментом в диапазоне (для статуса уже запланированных приёмов). */
	@Query("SELECT * FROM dose_events WHERE deleted = 0 AND scheduleId IS NOT NULL AND plannedLocal >= :fromLocal AND plannedLocal < :toLocal")
	suspend fun plannedDosesBetween(fromLocal: Long, toLocal: Long): List<DoseEventEntity>

	/** Запись приёма по графику и локальному времени слота ([plannedLocal]); `null`, если её ещё нет. */
	@Query("SELECT * FROM dose_events WHERE deleted = 0 AND scheduleId = :scheduleId AND plannedLocal = :plannedLocal LIMIT 1")
	suspend fun doseFor(scheduleId: String, plannedLocal: Long): DoseEventEntity?

	/** Все приёмы и отметки без диапазона: для синхронизации. */
	@Query("SELECT * FROM dose_events WHERE deleted = 0")
	suspend fun allDoseEvents(): List<DoseEventEntity>

	/** Момент последнего изменения любых данных профиля (в том числе удалений): по нему запускается синхронизация. */
	@Query(
		"SELECT MAX(t) FROM (SELECT MAX(updatedAt) AS t FROM medications UNION ALL SELECT MAX(updatedAt) FROM schedules " +
			"UNION ALL SELECT MAX(updatedAt) FROM dose_events UNION ALL SELECT MAX(updatedAt) FROM record_types " +
			"UNION ALL SELECT MAX(updatedAt) FROM record_entries UNION ALL SELECT MAX(updatedAt) FROM measurement_schedules " +
			"UNION ALL SELECT MAX(updatedAt) FROM symptom_entries UNION ALL SELECT MAX(updatedAt) FROM lab_panels " +
			"UNION ALL SELECT MAX(updatedAt) FROM lab_values UNION ALL SELECT MAX(updatedAt) FROM lab_files)",
	)
	fun observeLastChange(): Flow<Long?>

	/** Сколько приёмов принято по каждому графику за всё время его действия (текущий курс). */
	@Query("SELECT scheduleId, COUNT(*) AS n FROM dose_events WHERE deleted = 0 AND status = 'TAKEN' AND scheduleId IS NOT NULL GROUP BY scheduleId")
	fun observeTakenCounts(): Flow<List<TakenCountRow>>

	@Query("SELECT * FROM measurement_schedules WHERE deleted = 0 AND (:typeId IS NULL OR typeId = :typeId) ORDER BY startDate, id")
	fun observeMeasurementSchedules(typeId: String?): Flow<List<MeasurementScheduleEntity>>

	@Insert(onConflict = OnConflictStrategy.REPLACE)
	suspend fun upsertMeasurementSchedule(item: MeasurementScheduleEntity)

	@Query("UPDATE measurement_schedules SET deleted = 1, updatedAt = :now WHERE id = :id")
	suspend fun markMeasurementScheduleDeleted(id: String, now: Long)

	@Query("UPDATE measurement_schedules SET deleted = 1, updatedAt = :now WHERE typeId = :typeId AND deleted = 0")
	suspend fun markMeasurementSchedulesDeletedFor(typeId: String, now: Long)

	@Query("SELECT * FROM symptom_entries WHERE deleted = 0 AND day >= :from AND day <= :to ORDER BY day, key")
	fun observeSymptoms(from: Long, to: Long): Flow<List<SymptomEntryEntity>>

	/** Запись о симптоме за день, в том числе удалённая: её можно вернуть, не плодя дубликаты. */
	@Query("SELECT * FROM symptom_entries WHERE day = :day AND `key` = :key LIMIT 1")
	suspend fun findSymptom(day: Long, key: String): SymptomEntryEntity?

	@Insert(onConflict = OnConflictStrategy.REPLACE)
	suspend fun upsertSymptom(item: SymptomEntryEntity)

	@Query("SELECT * FROM settings WHERE key = :key")
	suspend fun settingNow(key: String): SettingEntity?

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

	@Query("SELECT * FROM lab_files WHERE deleted = 0 ORDER BY createdAt, id")
	fun observeLabFiles(): Flow<List<LabFileEntity>>

	@Insert(onConflict = OnConflictStrategy.REPLACE)
	suspend fun upsertLabFile(item: LabFileEntity)

	@Query("UPDATE lab_files SET deleted = 1, updatedAt = :now WHERE id = :id")
	suspend fun markLabFileDeleted(id: String, now: Long)

	@Query("UPDATE lab_files SET deleted = 1, updatedAt = :now WHERE panelId = :panelId AND deleted = 0")
	suspend fun markLabFilesDeletedFor(panelId: String, now: Long)

	/** Удаляет набор анализов вместе с его значениями и файлами. */
	@Transaction
	suspend fun deleteLabPanelWithValues(id: String, now: Long) {
		markLabPanelDeleted(id, now)
		markLabValuesDeletedFor(id, now)
		markLabFilesDeletedFor(id, now)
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
		markMeasurementSchedulesDeletedFor(id, now)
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
		LabPanelEntity::class, LabValueEntity::class, MeasurementScheduleEntity::class, SymptomEntryEntity::class,
		LabFileEntity::class,
	],
	version = 17,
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

		/**
		 * 4→5: локальное время слота приёма (не зависит от часового пояса), графики измерений вместо напоминаний видов записей
		 * и симптомы. Напоминания видов (раз в N дней) переносятся в графики измерений.
		 */
		val MIGRATION_4_5 = object : Migration(4, 5) {
			override fun migrate(connection: SQLiteConnection) {
				connection.execSQL("ALTER TABLE dose_events ADD COLUMN plannedLocal INTEGER")
				// Прежние моменты записаны в поясе устройства; переводим каждый в локальное время слота по правилам этого пояса
				val zone = ZoneId.systemDefault()
				val slots = ArrayList<Pair<String, Long>>()
				connection.prepare("SELECT id, plannedAt FROM dose_events WHERE plannedAt IS NOT NULL").use { st ->
					while (st.step()) slots += st.getText(0) to st.getLong(1)
				}
				for ((id, plannedAt) in slots) {
					connection.prepare("UPDATE dose_events SET plannedLocal = ? WHERE id = ?").use { st ->
						st.bindLong(1, millisToLocal(plannedAt, zone))
						st.bindText(2, id)
						st.step()
					}
				}

				connection.execSQL(
					"CREATE TABLE IF NOT EXISTS `measurement_schedules` (`id` TEXT NOT NULL, `typeId` TEXT NOT NULL, `times` TEXT NOT NULL, " +
						"`periodType` TEXT NOT NULL, `periodN` INTEGER, `weekdayMask` INTEGER, `takeDays` INTEGER, `pauseDays` INTEGER, " +
						"`startDate` INTEGER NOT NULL, `endDate` INTEGER, `remindersEnabled` INTEGER NOT NULL, `note` TEXT NOT NULL, " +
						"`createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `deleted` INTEGER NOT NULL, PRIMARY KEY(`id`))",
				)
				connection.execSQL("CREATE INDEX IF NOT EXISTS `index_measurement_schedules_typeId` ON `measurement_schedules` (`typeId`)")
				connection.execSQL("CREATE INDEX IF NOT EXISTS `index_measurement_schedules_deleted` ON `measurement_schedules` (`deleted`)")
				connection.execSQL(
					"CREATE TABLE IF NOT EXISTS `symptom_entries` (`id` TEXT NOT NULL, `day` INTEGER NOT NULL, `key` TEXT NOT NULL, " +
						"`createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `deleted` INTEGER NOT NULL, PRIMARY KEY(`id`))",
				)
				connection.execSQL("CREATE INDEX IF NOT EXISTS `index_symptom_entries_day` ON `symptom_entries` (`day`)")
				connection.execSQL("CREATE INDEX IF NOT EXISTS `index_symptom_entries_deleted` ON `symptom_entries` (`deleted`)")

				// Напоминание вида «раз в N дней в HH:mm» → график измерения с тем же периодом; начало — дата активации вида
				val reminders = ArrayList<List<Any?>>()
				connection.prepare(
					"SELECT id, reminderIntervalDays, reminderTime, activatedAt, createdAt FROM record_types WHERE deleted = 0 AND reminderEnabled = 1",
				).use { st ->
					while (st.step()) {
						reminders += listOf(st.getText(0), st.getLong(1), st.getText(2), if (st.isNull(3)) null else st.getLong(3), st.getLong(4))
					}
				}
				val now = System.currentTimeMillis()
				for (r in reminders) {
					val interval = (r[1] as Long).coerceAtLeast(1)
					val start = ((r[3] as Long?) ?: (r[4] as Long)).let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate().toEpochDay() }
					connection.prepare(
						"INSERT INTO measurement_schedules (id, typeId, times, periodType, periodN, weekdayMask, takeDays, pauseDays, startDate, endDate, " +
							"remindersEnabled, note, createdAt, updatedAt, deleted) VALUES (?, ?, ?, ?, ?, NULL, NULL, NULL, ?, NULL, 1, '', ?, ?, 0)",
					).use { st ->
						st.bindText(1, UUID.randomUUID().toString())
						st.bindText(2, r[0] as String)
						st.bindText(3, "[\"${r[2]}\"]")
						st.bindText(4, if (interval == 1L) PeriodType.DAILY.name else PeriodType.EVERY_N_DAYS.name)
						if (interval == 1L) st.bindNull(5) else st.bindLong(5, interval)
						st.bindLong(6, start)
						st.bindLong(7, now)
						st.bindLong(8, now)
						st.step()
					}
				}
			}
		}

		/** 5→6: чередование приёмов — времена по дням цикла (rotation) у графика. */
		val MIGRATION_5_6 = object : Migration(5, 6) {
			override fun migrate(connection: SQLiteConnection) {
				connection.execSQL("ALTER TABLE schedules ADD COLUMN rotation TEXT NOT NULL DEFAULT '[]'")
			}
		}

		/** 6→7: количество у отметки за день (кофе, интимная жизнь…). */
		val MIGRATION_6_7 = object : Migration(6, 7) {
			override fun migrate(connection: SQLiteConnection) {
				connection.execSQL("ALTER TABLE symptom_entries ADD COLUMN count INTEGER NOT NULL DEFAULT 1")
			}
		}

		/** 7→8: уведомление «остатка хватит не больше чем на N дней» у препарата. */
		val MIGRATION_7_8 = object : Migration(7, 8) {
			override fun migrate(connection: SQLiteConnection) {
				connection.execSQL("ALTER TABLE medications ADD COLUMN lowStockDays INTEGER")
			}
		}

		/** 8→9: курс приёма по количеству приёмов у графика (вместо числа дней). */
		val MIGRATION_8_9 = object : Migration(8, 9) {
			override fun migrate(connection: SQLiteConnection) {
				connection.execSQL("ALTER TABLE schedules ADD COLUMN takeAmount TEXT")
			}
		}

		/** 9→10: момент завершения графика (архив). */
		val MIGRATION_9_10 = object : Migration(9, 10) {
			override fun migrate(connection: SQLiteConnection) {
				connection.execSQL("ALTER TABLE schedules ADD COLUMN finishedAt INTEGER")
			}
		}

		/** 10→11: момент начала графика, созданного взамен завершённого. */
		val MIGRATION_10_11 = object : Migration(10, 11) {
			override fun migrate(connection: SQLiteConnection) {
				connection.execSQL("ALTER TABLE schedules ADD COLUMN startFrom INTEGER")
			}
		}

		/** 11→12: паузы графика (дни в архиве, после которых график вернули в работу). */
		val MIGRATION_11_12 = object : Migration(11, 12) {
			override fun migrate(connection: SQLiteConnection) {
				connection.execSQL("ALTER TABLE schedules ADD COLUMN pauses TEXT NOT NULL DEFAULT ''")
			}
		}

		/** 12→13: картинка набора анализов. */
		val MIGRATION_12_13 = object : Migration(12, 13) {
			override fun migrate(connection: SQLiteConnection) {
				connection.execSQL("ALTER TABLE lab_panels ADD COLUMN imagePath TEXT")
			}
		}

		/** 13→14: файлы наборов анализов (фото бланков, PDF). */
		val MIGRATION_13_14 = object : Migration(13, 14) {
			override fun migrate(connection: SQLiteConnection) {
				connection.execSQL(
					"CREATE TABLE IF NOT EXISTS `lab_files` (`id` TEXT NOT NULL, `panelId` TEXT NOT NULL, `name` TEXT NOT NULL, " +
						"`mime` TEXT NOT NULL, `path` TEXT, `size` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
						"`deleted` INTEGER NOT NULL, PRIMARY KEY(`id`))",
				)
				connection.execSQL("CREATE INDEX IF NOT EXISTS `index_lab_files_panelId` ON `lab_files` (`panelId`)")
				connection.execSQL("CREATE INDEX IF NOT EXISTS `index_lab_files_deleted` ON `lab_files` (`deleted`)")
			}
		}

		/**
		 * Значение анализа без числа (качественный результат), знак «<»/«>» и материал. Снять NOT NULL со столбца в
		 * SQLite нельзя — таблица пересоздаётся с переносом строк.
		 */
		val MIGRATION_14_15 = object : Migration(14, 15) {
			override fun migrate(connection: SQLiteConnection) {
				connection.execSQL(
					"CREATE TABLE IF NOT EXISTS `lab_values_new` (`id` TEXT NOT NULL, `panelId` TEXT NOT NULL, `parameterName` TEXT NOT NULL, " +
						"`value` TEXT, `unit` TEXT NOT NULL, `refMin` TEXT, `refMax` TEXT, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
						"`deleted` INTEGER NOT NULL, `comparator` TEXT NOT NULL DEFAULT 'EXACT', `text` TEXT NOT NULL DEFAULT '', " +
						"`specimen` TEXT NOT NULL DEFAULT '', PRIMARY KEY(`id`))",
				)
				connection.execSQL(
					"INSERT INTO `lab_values_new` (`id`, `panelId`, `parameterName`, `value`, `unit`, `refMin`, `refMax`, `createdAt`, `updatedAt`, `deleted`) " +
						"SELECT `id`, `panelId`, `parameterName`, `value`, `unit`, `refMin`, `refMax`, `createdAt`, `updatedAt`, `deleted` FROM `lab_values`",
				)
				connection.execSQL("DROP TABLE `lab_values`")
				connection.execSQL("ALTER TABLE `lab_values_new` RENAME TO `lab_values`")
				connection.execSQL("CREATE INDEX IF NOT EXISTS `index_lab_values_panelId` ON `lab_values` (`panelId`)")
				connection.execSQL("CREATE INDEX IF NOT EXISTS `index_lab_values_deleted` ON `lab_values` (`deleted`)")
			}
		}

		/** Норма словами у значения анализа (цвет, прозрачность): допустимые результаты. */
		val MIGRATION_15_16 = object : Migration(15, 16) {
			override fun migrate(connection: SQLiteConnection) {
				connection.execSQL("ALTER TABLE `lab_values` ADD COLUMN `refWords` TEXT NOT NULL DEFAULT ''")
			}
		}

		/** Значение анализа без нормы. */
		val MIGRATION_16_17 = object : Migration(16, 17) {
			override fun migrate(connection: SQLiteConnection) {
				connection.execSQL("ALTER TABLE `lab_values` ADD COLUMN `noNorm` INTEGER NOT NULL DEFAULT 0")
			}
		}

		/** Все миграции базы профиля по порядку. Новая версия — сюда же, иначе открытие падает. */
		val MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17)
	}
}
