package com.example.openhealth.data.local

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.example.openhealth.data.SchemaTestUtil
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Миграция 1→2 базы профиля на настоящем SQLite: схема 1 берётся из app/schemas/…/1.json, наполняется старыми данными,
 * мигрируется, результат сверяется со схемой 2 (колонки через PRAGMA). Данные — выдуманные.
 */
class HealthMigrationTest {
	private val schemaName = "com.example.openhealth.data.local.HealthDatabase"
	private lateinit var conn: SQLiteConnection

	@AfterTest
	fun tearDown() {
		if (this::conn.isInitialized) conn.close()
	}

	private fun SQLiteConnection.rows(sql: String): List<List<String?>> {
		val out = ArrayList<List<String?>>()
		prepare(sql).use { st ->
			while (st.step()) out += (0 until st.getColumnCount()).map { if (st.isNull(it)) null else st.getText(it) }
		}
		return out
	}

	@Test
	fun migrate1to2ConvertsUnitsAndKeepsRows() {
		conn = BundledSQLiteDriver().open(":memory:")
		SchemaTestUtil.createSchema(conn, schemaName, 1)

		// препарат со старыми свободными подписями единиц
		conn.execSQL(
			"INSERT INTO medications (id, name, form, strength, unit, note, stockAmount, stockUnit, lowStockThreshold, lowStockNotify, createdAt, updatedAt, deleted) " +
				"VALUES ('m1', 'Тест-А', 'TABLET', '500 мг', 'таб.', '', '12', 'таб.', '5', 1, 1, 1, 0)",
		)
		conn.execSQL(
			"INSERT INTO medications (id, name, form, strength, unit, note, stockAmount, stockUnit, lowStockThreshold, lowStockNotify, createdAt, updatedAt, deleted) " +
				"VALUES ('m2', 'Тест-Б', 'DROP', '', 'неизвестно', '', NULL, '', NULL, 0, 1, 1, 0)",
		)
		conn.execSQL(
			"INSERT INTO schedules (id, medicationId, dosage, dosageUnit, times, periodType, periodN, weekdayMask, takeDays, pauseDays, startDate, endDate, remindersEnabled, note, createdAt, updatedAt, deleted) " +
				"VALUES ('s1', 'm2', '2', 'капли', '[\"08:00\"]', 'DAILY', NULL, NULL, NULL, NULL, 19000, NULL, 1, '', 1, 1, 0)",
		)
		conn.execSQL(
			"INSERT INTO record_types (id, name, builtinKey, iconKey, fields, sortOrder, createdAt, updatedAt, deleted) " +
				"VALUES ('t1', 'Вес', 'WEIGHT', 'weight', '[]', 0, 1, 1, 0)",
		)

		HealthDatabase.MIGRATION_1_2.migrate(conn)

		assertEquals(listOf(listOf("m1", "TABLET", "TABLET")), conn.rows("SELECT id, unit, stockUnit FROM medications WHERE id = 'm1'"))
		assertEquals(listOf(listOf("m2", "OTHER")), conn.rows("SELECT id, unit FROM medications WHERE id = 'm2'"))
		assertEquals(listOf(listOf("DROP")), conn.rows("SELECT dosageUnit FROM schedules"))
		assertEquals(listOf(listOf("BY_TIME")), conn.rows("SELECT timingNote FROM schedules"))
		assertEquals(listOf(listOf("12", "5")), conn.rows("SELECT stockAmount, lowStockThreshold FROM medications WHERE id = 'm1'"))
		assertNull(conn.rows("SELECT expiryDate FROM medications WHERE id = 'm1'").single().single())
		assertNull(conn.rows("SELECT imagePath FROM medications WHERE id = 'm1'").single().single())
		// виды, созданные в версии 1, остаются активными; напоминание выключено
		assertEquals(listOf(listOf("1", null, "0", "1", "09:00")), conn.rows("SELECT active, activatedAt, reminderEnabled, reminderIntervalDays, reminderTime FROM record_types"))
	}

	/**
	 * Открытие старой базы: Room применяет [HealthDatabase.MIGRATIONS] по цепочке от версии базы до текущей.
	 * Если миграция не зарегистрирована в билдере, открытие падает — здесь проверяем саму цепочку.
	 */
	@Test
	fun openingVersion1RunsWholeChainToVersion14() {
		assertEquals(listOf(1 to 2, 2 to 3, 3 to 4, 4 to 5, 5 to 6, 6 to 7, 7 to 8, 8 to 9, 9 to 10, 10 to 11, 11 to 12, 12 to 13, 13 to 14, 14 to 15, 15 to 16, 16 to 17), HealthDatabase.MIGRATIONS.map { it.startVersion to it.endVersion })

		conn = BundledSQLiteDriver().open(":memory:")
		SchemaTestUtil.createSchema(conn, schemaName, 1)
		var version = 1
		while (true) {
			val next = HealthDatabase.MIGRATIONS.firstOrNull { it.startVersion == version } ?: break
			next.migrate(conn)
			version = next.endVersion
		}
		assertEquals(17, version)

		val expected = BundledSQLiteDriver().open(":memory:")
		try {
			SchemaTestUtil.createSchema(expected, schemaName, 17)
			assertEquals(SchemaTestUtil.tables(expected), SchemaTestUtil.tables(conn))
			for (table in SchemaTestUtil.tables(expected)) {
				assertEquals(SchemaTestUtil.columns(expected, table), SchemaTestUtil.columns(conn, table), "колонки таблицы $table")
				assertEquals(SchemaTestUtil.indexes(expected, table), SchemaTestUtil.indexes(conn, table), "индексы таблицы $table")
			}
		} finally {
			expected.close()
		}
	}

	@Test
	fun migrate3to4AddsSnoozeColumnAndKeepsDoses() {
		conn = BundledSQLiteDriver().open(":memory:")
		SchemaTestUtil.createSchema(conn, schemaName, 3)
		conn.execSQL(
			"INSERT INTO dose_events (id, medicationId, scheduleId, plannedAt, takenAt, status, dosage, note, createdAt, updatedAt, deleted) " +
				"VALUES ('d1', 'm1', 's1', 1000, 1000, 'TAKEN', '2', '', 1, 1, 0)",
		)

		HealthDatabase.MIGRATION_3_4.migrate(conn)

		assertEquals(listOf(listOf("d1", "TAKEN", null)), conn.rows("SELECT id, status, snoozedUntil FROM dose_events"))
		val expected = BundledSQLiteDriver().open(":memory:")
		try {
			SchemaTestUtil.createSchema(expected, schemaName, 4)
			assertEquals(SchemaTestUtil.columns(expected, "dose_events"), SchemaTestUtil.columns(conn, "dose_events"))
		} finally {
			expected.close()
		}
	}

	@Test
	fun migrate4to5KeepsDosesAddsLocalSlotAndMovesRecordReminders() {
		conn = BundledSQLiteDriver().open(":memory:")
		SchemaTestUtil.createSchema(conn, schemaName, 4)
		conn.execSQL(
			"INSERT INTO dose_events (id, medicationId, scheduleId, plannedAt, takenAt, status, dosage, note, createdAt, updatedAt, deleted, snoozedUntil) " +
				"VALUES ('d1', 'm1', 's1', 1000000, 1000000, 'TAKEN', '2', '', 1, 1, 0, NULL)",
		)
		conn.execSQL(
			"INSERT INTO dose_events (id, medicationId, scheduleId, plannedAt, takenAt, status, dosage, note, createdAt, updatedAt, deleted, snoozedUntil) " +
				"VALUES ('d2', 'm1', NULL, NULL, 2000000, 'TAKEN', '1', '', 1, 1, 0, NULL)",
		)
		conn.execSQL(
			"INSERT INTO record_types (id, name, builtinKey, iconKey, fields, sortOrder, createdAt, updatedAt, deleted, active, activatedAt, reminderEnabled, reminderIntervalDays, reminderTime) " +
				"VALUES ('t1', 'Вес', 'WEIGHT', 'weight', '[]', 0, 1, 1, 0, 1, 86400000, 1, 3, '07:30')",
		)
		conn.execSQL(
			"INSERT INTO record_types (id, name, builtinKey, iconKey, fields, sortOrder, createdAt, updatedAt, deleted, active, activatedAt, reminderEnabled, reminderIntervalDays, reminderTime) " +
				"VALUES ('t2', 'Пульс', 'PULSE', 'pulse', '[]', 1, 1, 1, 0, 1, NULL, 0, 1, '09:00')",
		)

		HealthDatabase.MIGRATION_4_5.migrate(conn)

		// слот приёма получил локальное время, ручная отметка осталась без него
		assertEquals(listOf(listOf("d1", "TAKEN"), listOf("d2", "TAKEN")), conn.rows("SELECT id, status FROM dose_events ORDER BY id"))
		assertNull(conn.rows("SELECT plannedLocal FROM dose_events WHERE id = 'd2'").single().single())
		assertEquals(false, conn.rows("SELECT plannedLocal FROM dose_events WHERE id = 'd1'").single().single() == null)
		// напоминание «раз в 3 дня в 07:30» стало графиком измерения; выключенное — не создаёт график
		assertEquals(
			listOf(listOf("t1", "[\"07:30\"]", "EVERY_N_DAYS", "3", "1")),
			conn.rows("SELECT typeId, times, periodType, periodN, remindersEnabled FROM measurement_schedules"),
		)
		val expected = BundledSQLiteDriver().open(":memory:")
		try {
			SchemaTestUtil.createSchema(expected, schemaName, 5)
			for (table in SchemaTestUtil.tables(expected)) {
				assertEquals(SchemaTestUtil.columns(expected, table), SchemaTestUtil.columns(conn, table), "колонки таблицы $table")
				assertEquals(SchemaTestUtil.indexes(expected, table), SchemaTestUtil.indexes(conn, table), "индексы таблицы $table")
			}
		} finally {
			expected.close()
		}
	}

	@Test
	fun migrate5to6AddsEmptyRotationToExistingSchedules() {
		conn = BundledSQLiteDriver().open(":memory:")
		SchemaTestUtil.createSchema(conn, schemaName, 5)
		conn.execSQL(
			"INSERT INTO schedules (id, medicationId, dosage, dosageUnit, times, periodType, periodN, weekdayMask, takeDays, pauseDays, startDate, endDate, remindersEnabled, note, createdAt, updatedAt, deleted, timingNote) " +
				"VALUES ('s1', 'm1', '1', 'TABLET', '[\"08:00\"]', 'DAILY', NULL, NULL, NULL, NULL, 19000, NULL, 1, '', 1, 1, 0, 'BY_TIME')",
		)

		HealthDatabase.MIGRATION_5_6.migrate(conn)

		assertEquals(listOf(listOf("s1", "[]")), conn.rows("SELECT id, rotation FROM schedules"))
		val expected = BundledSQLiteDriver().open(":memory:")
		try {
			SchemaTestUtil.createSchema(expected, schemaName, 6)
			assertEquals(SchemaTestUtil.columns(expected, "schedules"), SchemaTestUtil.columns(conn, "schedules"))
		} finally {
			expected.close()
		}
	}

	@Test
	fun migrate6to7AddsCountToExistingMarks() {
		conn = BundledSQLiteDriver().open(":memory:")
		SchemaTestUtil.createSchema(conn, schemaName, 6)
		conn.execSQL("INSERT INTO symptom_entries (id, day, `key`, createdAt, updatedAt, deleted) VALUES ('e1', 20000, 'headache', 1, 1, 0)")

		HealthDatabase.MIGRATION_6_7.migrate(conn)

		assertEquals(listOf(listOf("e1", "1")), conn.rows("SELECT id, count FROM symptom_entries"))
		val expected = BundledSQLiteDriver().open(":memory:")
		try {
			SchemaTestUtil.createSchema(expected, schemaName, 8)
			assertEquals(SchemaTestUtil.columns(expected, "symptom_entries"), SchemaTestUtil.columns(conn, "symptom_entries"))
		} finally {
			expected.close()
		}
	}

	@Test
	fun migrate8to9AddsEmptyCourseAmountToExistingSchedules() {
		conn = BundledSQLiteDriver().open(":memory:")
		SchemaTestUtil.createSchema(conn, schemaName, 8)
		conn.execSQL(
			"INSERT INTO schedules (id, medicationId, dosage, dosageUnit, times, periodType, periodN, weekdayMask, takeDays, pauseDays, startDate, endDate, remindersEnabled, note, createdAt, updatedAt, deleted, timingNote, rotation) " +
				"VALUES ('s1', 'm1', '1', 'TABLET', '[\"08:00\"]', 'CYCLE', NULL, NULL, 30, 60, 19000, NULL, 1, '', 1, 1, 0, 'BY_TIME', '[]')",
		)

		HealthDatabase.MIGRATION_8_9.migrate(conn)

		assertEquals(listOf(listOf("s1", "30", null)), conn.rows("SELECT id, takeDays, takeAmount FROM schedules"))
		val expected = BundledSQLiteDriver().open(":memory:")
		try {
			SchemaTestUtil.createSchema(expected, schemaName, 9)
			assertEquals(SchemaTestUtil.columns(expected, "schedules"), SchemaTestUtil.columns(conn, "schedules"))
		} finally {
			expected.close()
		}
	}

	@Test
	fun migrate9to10KeepsSchedulesActive() {
		conn = BundledSQLiteDriver().open(":memory:")
		SchemaTestUtil.createSchema(conn, schemaName, 9)
		conn.execSQL(
			"INSERT INTO schedules (id, medicationId, dosage, dosageUnit, times, periodType, periodN, weekdayMask, takeDays, pauseDays, startDate, endDate, remindersEnabled, note, createdAt, updatedAt, deleted, timingNote, rotation, takeAmount) " +
				"VALUES ('s1', 'm1', '1', 'TABLET', '[\"08:00\"]', 'DAILY', NULL, NULL, NULL, NULL, 19000, NULL, 1, '', 1, 1, 0, 'BY_TIME', '[]', NULL)",
		)

		HealthDatabase.MIGRATION_9_10.migrate(conn)

		assertEquals(listOf(listOf("s1", null)), conn.rows("SELECT id, finishedAt FROM schedules"))
		val expected = BundledSQLiteDriver().open(":memory:")
		try {
			SchemaTestUtil.createSchema(expected, schemaName, 10)
			assertEquals(SchemaTestUtil.columns(expected, "schedules"), SchemaTestUtil.columns(conn, "schedules"))
		} finally {
			expected.close()
		}
	}

	@Test
	fun migrate10to11AddsEmptyStartFrom() {
		conn = BundledSQLiteDriver().open(":memory:")
		SchemaTestUtil.createSchema(conn, schemaName, 10)
		conn.execSQL(
			"INSERT INTO schedules (id, medicationId, dosage, dosageUnit, times, periodType, periodN, weekdayMask, takeDays, pauseDays, startDate, endDate, remindersEnabled, note, createdAt, updatedAt, deleted, timingNote, rotation, takeAmount, finishedAt) " +
				"VALUES ('s1', 'm1', '1', 'TABLET', '[\"08:00\"]', 'DAILY', NULL, NULL, NULL, NULL, 19000, NULL, 1, '', 1, 1, 0, 'BY_TIME', '[]', NULL, NULL)",
		)

		HealthDatabase.MIGRATION_10_11.migrate(conn)

		assertEquals(listOf(listOf("s1", null)), conn.rows("SELECT id, startFrom FROM schedules"))
		val expected = BundledSQLiteDriver().open(":memory:")
		try {
			SchemaTestUtil.createSchema(expected, schemaName, 11)
			assertEquals(SchemaTestUtil.columns(expected, "schedules"), SchemaTestUtil.columns(conn, "schedules"))
		} finally {
			expected.close()
		}
	}

	@Test
	fun migrate11to12AddsEmptyPauses() {
		conn = BundledSQLiteDriver().open(":memory:")
		SchemaTestUtil.createSchema(conn, schemaName, 11)
		conn.execSQL(
			"INSERT INTO schedules (id, medicationId, dosage, dosageUnit, times, periodType, periodN, weekdayMask, takeDays, pauseDays, startDate, endDate, remindersEnabled, note, createdAt, updatedAt, deleted, timingNote, rotation, takeAmount, finishedAt, startFrom) " +
				"VALUES ('s1', 'm1', '1', 'TABLET', '[\"08:00\"]', 'DAILY', NULL, NULL, NULL, NULL, 19000, NULL, 1, '', 1, 1, 0, 'BY_TIME', '[]', NULL, NULL, NULL)",
		)

		HealthDatabase.MIGRATION_11_12.migrate(conn)

		assertEquals(listOf(listOf("s1", "")), conn.rows("SELECT id, pauses FROM schedules"))
		val expected = BundledSQLiteDriver().open(":memory:")
		try {
			SchemaTestUtil.createSchema(expected, schemaName, 12)
			assertEquals(SchemaTestUtil.columns(expected, "schedules"), SchemaTestUtil.columns(conn, "schedules"))
		} finally {
			expected.close()
		}
	}

	@Test
	fun migrate12to13AddsLabPanelImage() {
		conn = BundledSQLiteDriver().open(":memory:")
		SchemaTestUtil.createSchema(conn, schemaName, 12)
		conn.execSQL("INSERT INTO lab_panels (id, date, name, laboratory, note, createdAt, updatedAt, deleted) VALUES ('p1', 19000, 'Тест-набор', '', '', 1, 1, 0)")

		HealthDatabase.MIGRATION_12_13.migrate(conn)

		assertEquals(listOf(listOf("p1", null)), conn.rows("SELECT id, imagePath FROM lab_panels"))
		val expected = BundledSQLiteDriver().open(":memory:")
		try {
			SchemaTestUtil.createSchema(expected, schemaName, 13)
			assertEquals(SchemaTestUtil.columns(expected, "lab_panels"), SchemaTestUtil.columns(conn, "lab_panels"))
		} finally {
			expected.close()
		}
	}

	@Test
	fun migrate14to15KeepsLabValuesAndAllowsTextResults() {
		conn = BundledSQLiteDriver().open(":memory:")
		SchemaTestUtil.createSchema(conn, schemaName, 14)
		conn.execSQL(
			"INSERT INTO lab_values (id, panelId, parameterName, value, unit, refMin, refMax, createdAt, updatedAt, deleted) " +
				"VALUES ('v1', 'p1', 'Тест-показатель', '5.4', 'ммоль/л', '3.9', '6.1', 1, 2, 0)",
		)

		HealthDatabase.MIGRATION_14_15.migrate(conn)

		assertEquals(
			listOf(listOf("v1", "5.4", "ммоль/л", "3.9", "6.1", "EXACT", "", "")),
			conn.rows("SELECT id, value, unit, refMin, refMax, comparator, text, specimen FROM lab_values"),
		)
		// Теперь можно без числа
		conn.execSQL(
			"INSERT INTO lab_values (id, panelId, parameterName, value, unit, refMin, refMax, createdAt, updatedAt, deleted, text) " +
				"VALUES ('v2', 'p1', 'Тест-качественный', NULL, '', NULL, NULL, 1, 1, 0, 'отрицательно')",
		)
		val expected = BundledSQLiteDriver().open(":memory:")
		try {
			SchemaTestUtil.createSchema(expected, schemaName, 15)
			assertEquals(SchemaTestUtil.columns(expected, "lab_values"), SchemaTestUtil.columns(conn, "lab_values"))
			assertEquals(SchemaTestUtil.indexes(expected, "lab_values"), SchemaTestUtil.indexes(conn, "lab_values"))
		} finally {
			expected.close()
		}
	}

	@Test
	fun migrate15to16AddsWordNormAndKeepsValues() {
		conn = BundledSQLiteDriver().open(":memory:")
		SchemaTestUtil.createSchema(conn, schemaName, 15)
		conn.execSQL(
			"INSERT INTO lab_values (id, panelId, parameterName, value, unit, refMin, refMax, createdAt, updatedAt, deleted, text) " +
				"VALUES ('v1', 'p1', 'Тест-цвет', NULL, '', NULL, NULL, 1, 2, 0, 'тестовый')",
		)

		HealthDatabase.MIGRATION_15_16.migrate(conn)

		assertEquals(listOf(listOf("v1", "тестовый", "")), conn.rows("SELECT id, text, refWords FROM lab_values"))
		val expected = BundledSQLiteDriver().open(":memory:")
		try {
			SchemaTestUtil.createSchema(expected, schemaName, 16)
			assertEquals(SchemaTestUtil.columns(expected, "lab_values"), SchemaTestUtil.columns(conn, "lab_values"))
		} finally {
			expected.close()
		}
	}

	@Test
	fun migrate16to17AddsNoNormAndKeepsValues() {
		conn = BundledSQLiteDriver().open(":memory:")
		SchemaTestUtil.createSchema(conn, schemaName, 16)
		conn.execSQL("INSERT INTO lab_values (id, panelId, parameterName, value, unit, refMin, refMax, createdAt, updatedAt, deleted) VALUES ('v1', 'p1', 'Тест', '5', '', '1', NULL, 1, 1, 0)")

		HealthDatabase.MIGRATION_16_17.migrate(conn)

		assertEquals(listOf(listOf("v1", "5", "1", "0")), conn.rows("SELECT id, value, refMin, noNorm FROM lab_values"))
		val expected = BundledSQLiteDriver().open(":memory:")
		try {
			SchemaTestUtil.createSchema(expected, schemaName, 17)
			assertEquals(SchemaTestUtil.columns(expected, "lab_values"), SchemaTestUtil.columns(conn, "lab_values"))
		} finally {
			expected.close()
		}
	}

	@Test
	fun migrate13to14AddsLabFilesAndKeepsPanels() {
		conn = BundledSQLiteDriver().open(":memory:")
		SchemaTestUtil.createSchema(conn, schemaName, 13)
		conn.execSQL("INSERT INTO lab_panels (id, date, name, laboratory, note, createdAt, updatedAt, deleted, imagePath) VALUES ('p1', 19000, 'Тест-набор', '', '', 1, 1, 0, NULL)")

		HealthDatabase.MIGRATION_13_14.migrate(conn)

		assertEquals(listOf(listOf("p1")), conn.rows("SELECT id FROM lab_panels"))
		assertEquals(emptyList(), conn.rows("SELECT id FROM lab_files"))
		val expected = BundledSQLiteDriver().open(":memory:")
		try {
			SchemaTestUtil.createSchema(expected, schemaName, 14)
			assertEquals(SchemaTestUtil.columns(expected, "lab_files"), SchemaTestUtil.columns(conn, "lab_files"))
			assertEquals(SchemaTestUtil.indexes(expected, "lab_files"), SchemaTestUtil.indexes(conn, "lab_files"))
		} finally {
			expected.close()
		}
	}

	@Test
	fun migrate2to3AddsLabTablesAndKeepsSettings() {
		conn = BundledSQLiteDriver().open(":memory:")
		SchemaTestUtil.createSchema(conn, schemaName, 2)
		conn.execSQL("INSERT INTO settings (key, value) VALUES ('visible_tabs', 'TODAY,RECORDS')")

		HealthDatabase.MIGRATION_2_3.migrate(conn)

		assertEquals(listOf(listOf("visible_tabs", "TODAY,RECORDS")), conn.rows("SELECT key, value FROM settings"))
		val expected = BundledSQLiteDriver().open(":memory:")
		try {
			SchemaTestUtil.createSchema(expected, schemaName, 3)
			assertEquals(SchemaTestUtil.tables(expected), SchemaTestUtil.tables(conn))
			for (table in SchemaTestUtil.tables(expected)) {
				assertEquals(SchemaTestUtil.columns(expected, table), SchemaTestUtil.columns(conn, table), "колонки таблицы $table")
				assertEquals(SchemaTestUtil.indexes(expected, table), SchemaTestUtil.indexes(conn, table), "индексы таблицы $table")
			}
		} finally {
			expected.close()
		}
	}

	@Test
	fun migratedSchemaMatchesVersion2() {
		conn = BundledSQLiteDriver().open(":memory:")
		SchemaTestUtil.createSchema(conn, schemaName, 1)
		HealthDatabase.MIGRATION_1_2.migrate(conn)

		val expected = BundledSQLiteDriver().open(":memory:")
		try {
			SchemaTestUtil.createSchema(expected, schemaName, 2)
			assertEquals(SchemaTestUtil.tables(expected), SchemaTestUtil.tables(conn))
			for (table in SchemaTestUtil.tables(expected)) {
				assertEquals(SchemaTestUtil.columns(expected, table), SchemaTestUtil.columns(conn, table), "колонки таблицы $table")
			}
		} finally {
			expected.close()
		}
	}
}
