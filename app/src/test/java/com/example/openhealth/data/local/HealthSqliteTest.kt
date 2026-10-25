package com.example.openhealth.data.local

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.example.openhealth.data.SchemaTestUtil
import com.example.openhealth.domain.DoseStatus
import com.example.openhealth.domain.DoseUnit
import com.example.openhealth.domain.FieldKind
import com.example.openhealth.domain.Medication
import com.example.openhealth.domain.MedicationForm
import com.example.openhealth.domain.PeriodType
import com.example.openhealth.domain.RecordField
import com.example.openhealth.domain.RecordReminder
import com.example.openhealth.domain.Schedule
import com.example.openhealth.domain.TimingNote
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

/**
 * Настоящий SQLite (bundled JVM): таблицы создаются по схеме Room версии 2 из app/schemas, данные пишутся и читаются
 * обратно через те же конвертеры и маппинги, что и в Room. Сами DAO-запросы проверяет компилятор Room (KSP) по этой же схеме;
 * Room-база на JVM без Android-контекста не собирается, поэтому здесь прямой SQL.
 */
class HealthSqliteTest {
	private val converters = Converters()
	private lateinit var conn: SQLiteConnection

	@BeforeTest
	fun setUp() {
		conn = BundledSQLiteDriver().open(":memory:")
		SchemaTestUtil.createSchema(conn, "com.example.openhealth.data.local.HealthDatabase", 4)
	}

	@AfterTest
	fun tearDown() {
		conn.close()
	}

	@Test
	fun medicationScheduleAndRecordAreReadBackUnchanged() {
		insertMedication(
			Medication(
				id = "m1", name = "Аспирин", form = MedicationForm.CAPSULE, strength = "500 мг", unit = DoseUnit.CAPSULE,
				stockAmount = BigDecimal("12.50"), stockUnit = DoseUnit.CAPSULE, lowStockThreshold = BigDecimal("5"),
				lowStockNotify = true, expiryDate = LocalDate.of(2027, 5, 31), imagePath = "medications/m1.jpg",
			),
		)
		insertSchedule(
			Schedule(
				id = "s1", medicationId = "m1", dosage = BigDecimal("0.5"), dosageUnit = DoseUnit.DROP,
				times = listOf(LocalTime.of(8, 0), LocalTime.of(20, 30)), periodType = PeriodType.EVERY_N_DAYS, periodN = 2,
				startDate = LocalDate.of(2026, 1, 30), timingNote = TimingNote.AFTER_MEAL, note = "с водой",
			),
		)
		insertRecordType(
			"t1", "Вес", "weight",
			listOf(RecordField("weight", "Вес", FieldKind.NUMBER, "кг", BigDecimal("1"), BigDecimal("500"), required = true)),
			active = true, reminder = RecordReminder(enabled = true, intervalDays = 3, time = LocalTime.of(7, 30)),
		)
		insertRecord("r1", "t1", recordedAt = 1_000L, values = mapOf("weight" to "72.25"))

		val med = select(
			"SELECT name, form, unit, stockAmount, stockUnit, lowStockThreshold, lowStockNotify, expiryDate, imagePath FROM medications WHERE deleted = 0",
		).single()
		assertEquals(
			listOf("Аспирин", "CAPSULE", "CAPSULE", "12.50", "CAPSULE", "5", "1", LocalDate.of(2027, 5, 31).toEpochDay().toString(), "medications/m1.jpg"),
			med,
		)
		assertEquals(0, BigDecimal("12.50").compareTo(converters.stringToBigDecimal(med[3])))

		val sched = select(
			"SELECT times, periodType, periodN, startDate, endDate, dosage, dosageUnit, timingNote, note FROM schedules WHERE deleted = 0",
		).single()
		assertEquals(listOf(LocalTime.of(8, 0), LocalTime.of(20, 30)), converters.jsonToTimes(sched[0]!!))
		assertEquals("EVERY_N_DAYS", sched[1])
		assertEquals("2", sched[2])
		assertEquals(LocalDate.of(2026, 1, 30), converters.epochDayToDate(sched[3]!!.toLong()))
		assertNull(sched[4])
		assertEquals(0, BigDecimal("0.5").compareTo(converters.stringToBigDecimal(sched[5])))
		assertEquals(listOf("DROP", "AFTER_MEAL", "с водой"), sched.drop(6))

		val type = select(
			"SELECT name, builtinKey, fields, active, activatedAt, reminderEnabled, reminderIntervalDays, reminderTime FROM record_types WHERE deleted = 0",
		).single()
		assertEquals(listOf("Вес", null), listOf(type[0], type[1]))
		val field = converters.jsonToFields(type[2]!!).single()
		assertEquals(RecordField("weight", "Вес", FieldKind.NUMBER, "кг", BigDecimal("1"), BigDecimal("500"), required = true), field)
		assertEquals(listOf("1", null, "1", "3", "07:30"), type.drop(3))

		val record = select("SELECT typeId, recordedAt, `values` FROM record_entries WHERE deleted = 0").single()
		assertEquals(listOf("t1", "1000"), record.take(2))
		assertEquals(mapOf("weight" to "72.25"), converters.jsonToValues(record[2]!!))
	}

	@Test
	fun softDeletedRowsAreExcludedByDeletedFilter() {
		insertMedication(Medication(id = "m1", name = "Один"))
		insertMedication(Medication(id = "m2", name = "Два", deleted = true))

		assertEquals(listOf("m1"), select("SELECT id FROM medications WHERE deleted = 0 ORDER BY id").map { it[0] })
		assertEquals(2, select("SELECT id FROM medications").size)
	}

	@Test
	fun domainMappingSurvivesSqlite() {
		insertMedication(Medication(id = "m9", name = "Витамин", form = MedicationForm.DROP, stockAmount = BigDecimal("0.10"), unit = DoseUnit.DROP))

		val row = select(
			"SELECT id, form, unit, stockAmount, lowStockThreshold, lowStockNotify, expiryDate, imagePath, deleted FROM medications",
		).single()
		assertEquals("m9", row[0])
		assertEquals(MedicationForm.DROP, MedicationForm.valueOf(row[1]!!))
		assertEquals(DoseUnit.DROP, DoseUnit.valueOf(row[2]!!))
		assertEquals(0, BigDecimal("0.10").compareTo(converters.stringToBigDecimal(row[3])))
		assertNull(row[4])
		assertEquals("0", row[5])
		assertNull(row[6])
		assertNull(row[7])
		assertFalse(row[8] == "1")
	}

	@Test
	fun settingsAreStoredByKeyAndOverwritten() {
		insertSetting("visible_tabs", "TODAY,RECORDS")
		insertSetting("visible_tabs", "RECORDS,TODAY")

		assertEquals(listOf("RECORDS,TODAY"), select("SELECT value FROM settings WHERE key = 'visible_tabs'").map { it[0] })
	}

	@Test
	fun labPanelAndValueAreReadBackWithExactDecimals() {
		exec(
			"INSERT INTO lab_panels (id, date, name, laboratory, note, createdAt, updatedAt, deleted) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
			"p1", LocalDate.of(2026, 1, 10).toEpochDay(), "Чекап", "Лаб-А", "натощак", 1L, 1L, false,
		)
		exec(
			"INSERT INTO lab_values (id, panelId, parameterName, value, unit, refMin, refMax, createdAt, updatedAt, deleted) " +
				"VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
			"v1", "p1", "Глюкоза", converters.bigDecimalToString(BigDecimal("5.50")), "ммоль/л",
			converters.bigDecimalToString(BigDecimal("3.9")), converters.bigDecimalToString(BigDecimal("5.5")), 1L, 1L, false,
		)
		exec(
			"INSERT INTO lab_values (id, panelId, parameterName, value, unit, refMin, refMax, createdAt, updatedAt, deleted) " +
				"VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
			"v2", "p1", "Холестерин", "4.1", "ммоль/л", null, null, 1L, 1L, true,
		)

		val value = select("SELECT value, refMin, refMax FROM lab_values WHERE deleted = 0").single()
		assertEquals(0, BigDecimal("5.50").compareTo(converters.stringToBigDecimal(value[0])))
		assertEquals(0, BigDecimal("3.9").compareTo(converters.stringToBigDecimal(value[1])))
		assertEquals(0, BigDecimal("5.5").compareTo(converters.stringToBigDecimal(value[2])))
		assertEquals(listOf("2026-01-10"), select("SELECT date FROM lab_panels").map { LocalDate.ofEpochDay(it[0]!!.toLong()).toString() })
	}

	@Test
	fun snoozedDoseKeepsSnoozeTimeAndStatus() {
		exec(
			"INSERT INTO dose_events (id, medicationId, scheduleId, plannedAt, takenAt, status, dosage, note, createdAt, updatedAt, deleted, snoozedUntil) " +
				"VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
			"d1", "m1", "s1", 1_000L, 1_000L, DoseStatus.SNOOZED, null, "", 1L, 1L, false, 1_900L,
		)

		val row = select("SELECT status, snoozedUntil FROM dose_events WHERE deleted = 0").single()
		assertEquals(listOf("SNOOZED", "1900"), row)
	}

	private fun insertSetting(key: String, value: String) = exec("INSERT OR REPLACE INTO settings (key, value) VALUES (?, ?)", key, value)

	private fun insertMedication(medication: Medication) {
		val e = medication.toEntity()
		exec(
			"INSERT INTO medications (id, name, form, strength, unit, note, stockAmount, stockUnit, lowStockThreshold, lowStockNotify, " +
				"createdAt, updatedAt, deleted, expiryDate, imagePath) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
			e.id, e.name, e.form, e.strength, e.unit, e.note, converters.bigDecimalToString(e.stockAmount), e.stockUnit,
			converters.bigDecimalToString(e.lowStockThreshold), e.lowStockNotify, e.createdAt, e.updatedAt, e.deleted,
			converters.dateToEpochDay(e.expiryDate), e.imagePath,
		)
	}

	private fun insertSchedule(schedule: Schedule) {
		val e = schedule.toEntity()
		exec(
			"INSERT INTO schedules (id, medicationId, dosage, dosageUnit, times, periodType, periodN, weekdayMask, takeDays, pauseDays, " +
				"startDate, endDate, remindersEnabled, note, createdAt, updatedAt, deleted, timingNote) " +
				"VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
			e.id, e.medicationId, converters.bigDecimalToString(e.dosage), e.dosageUnit, converters.timesToJson(e.times), e.periodType,
			e.periodN, e.weekdayMask, e.takeDays, e.pauseDays, converters.dateToEpochDay(e.startDate),
			converters.dateToEpochDay(e.endDate), e.remindersEnabled, e.note, e.createdAt, e.updatedAt, e.deleted, e.timingNote,
		)
	}

	private fun insertRecordType(id: String, name: String, icon: String, fields: List<RecordField>, active: Boolean, reminder: RecordReminder) = exec(
		"INSERT INTO record_types (id, name, builtinKey, iconKey, fields, sortOrder, createdAt, updatedAt, deleted, active, activatedAt, " +
			"reminderEnabled, reminderIntervalDays, reminderTime) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
		id, name, null, icon, converters.fieldsToJson(fields), 0, 0L, 0L, false,
		active, null, reminder.enabled, reminder.intervalDays, converters.timeToString(reminder.time),
	)

	private fun insertRecord(id: String, typeId: String, recordedAt: Long, values: Map<String, String>) = exec(
		"INSERT INTO record_entries (id, typeId, recordedAt, `values`, note, createdAt, updatedAt, deleted) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
		id, typeId, recordedAt, converters.valuesToJson(values), "", 0L, 0L, false,
	)

	private fun exec(sql: String, vararg args: Any?) {
		conn.prepare(sql).use { st ->
			args.forEachIndexed { i, v -> st.bindAny(i + 1, v) }
			st.step()
		}
	}

	private fun select(sql: String): List<List<String?>> {
		val out = ArrayList<List<String?>>()
		conn.prepare(sql).use { st ->
			while (st.step()) out += (0 until st.getColumnCount()).map { if (st.isNull(it)) null else st.getText(it) }
		}
		return out
	}

	private fun SQLiteStatement.bindAny(index: Int, v: Any?) {
		when (v) {
			null -> bindNull(index)
			is String -> bindText(index, v)
			is Long -> bindLong(index, v)
			is Int -> bindLong(index, v.toLong())
			is Boolean -> bindLong(index, if (v) 1 else 0)
			is Enum<*> -> bindText(index, v.name)
			else -> error("Нет привязки для ${v::class}")
		}
	}
}
