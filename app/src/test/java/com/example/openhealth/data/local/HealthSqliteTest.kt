package com.example.openhealth.data.local

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.example.openhealth.domain.FieldKind
import com.example.openhealth.domain.Medication
import com.example.openhealth.domain.MedicationForm
import com.example.openhealth.domain.PeriodType
import com.example.openhealth.domain.RecordField
import com.example.openhealth.domain.Schedule
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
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
 * Настоящий SQLite (bundled JVM): таблицы создаются по схеме Room из app/schemas, данные пишутся и читаются
 * обратно через те же конвертеры, что и в Room. Сами DAO-запросы проверяет компилятор Room (KSP) по этой же схеме;
 * Room-база на JVM без Android-контекста не собирается, поэтому здесь прямой SQL.
 */
class HealthSqliteTest {
	private val schemaFile = File("schemas/com.example.openhealth.data.local.HealthDatabase/1.json")
	private val converters = Converters()
	private lateinit var conn: SQLiteConnection

	@BeforeTest
	fun setUp() {
		conn = BundledSQLiteDriver().open(":memory:")
		createSchema(conn)
	}

	@AfterTest
	fun tearDown() {
		conn.close()
	}

	@Test
	fun medicationScheduleAndRecordAreReadBackUnchanged() {
		insertMedication(
			MedicationEntity(
				id = "m1", name = "Аспирин", form = MedicationForm.CAPSULE, strength = "500 мг", unit = "капс.", note = "",
				stockAmount = BigDecimal("12.50"), stockUnit = "капс.", lowStockThreshold = BigDecimal("5"), lowStockNotify = true,
				createdAt = 100, updatedAt = 100, deleted = false,
			),
		)
		insertSchedule(
			ScheduleEntity(
				id = "s1", medicationId = "m1", dosage = BigDecimal("0.5"), dosageUnit = "капс.",
				times = listOf(LocalTime.of(8, 0), LocalTime.of(20, 30)), periodType = PeriodType.EVERY_N_DAYS,
				periodN = 2, weekdayMask = null, takeDays = null, pauseDays = null,
				startDate = LocalDate.of(2026, 1, 30), endDate = null, remindersEnabled = true, note = "",
				createdAt = 100, updatedAt = 100, deleted = false,
			),
		)
		insertRecordType(
			"t1", "Вес", "weight", listOf(RecordField("weight", "Вес", FieldKind.NUMBER, "кг", BigDecimal("1"), BigDecimal("500"), required = true)),
		)
		insertRecord("r1", "t1", recordedAt = 1_000L, values = mapOf("weight" to "72.25"))

		val med = select("SELECT name, form, stockAmount, lowStockThreshold, lowStockNotify FROM medications WHERE deleted = 0").single()
		assertEquals(listOf("Аспирин", "CAPSULE", "12.50", "5", "1"), med)
		assertEquals(0, BigDecimal("12.50").compareTo(converters.stringToBigDecimal(med[2])))

		val sched = select("SELECT times, periodType, periodN, startDate, endDate, dosage FROM schedules WHERE deleted = 0").single()
		assertEquals(listOf(LocalTime.of(8, 0), LocalTime.of(20, 30)), converters.jsonToTimes(sched[0]!!))
		assertEquals("EVERY_N_DAYS", sched[1])
		assertEquals("2", sched[2])
		assertEquals(LocalDate.of(2026, 1, 30), converters.epochDayToDate(sched[3]!!.toLong()))
		assertNull(sched[4])
		assertEquals(0, BigDecimal("0.5").compareTo(converters.stringToBigDecimal(sched[5])))

		val type = select("SELECT name, builtinKey, fields FROM record_types WHERE deleted = 0").single()
		assertEquals(listOf("Вес", null), listOf(type[0], type[1]))
		val field = converters.jsonToFields(type[2]!!).single()
		assertEquals(RecordField("weight", "Вес", FieldKind.NUMBER, "кг", BigDecimal("1"), BigDecimal("500"), required = true), field)

		val record = select("SELECT typeId, recordedAt, `values` FROM record_entries WHERE deleted = 0").single()
		assertEquals(listOf("t1", "1000"), record.take(2))
		assertEquals(mapOf("weight" to "72.25"), converters.jsonToValues(record[2]!!))
	}

	@Test
	fun softDeletedRowsAreExcludedByDeletedFilter() {
		insertMedication(medicationEntity("m1", deleted = false))
		insertMedication(medicationEntity("m2", deleted = true))

		assertEquals(listOf("m1"), select("SELECT id FROM medications WHERE deleted = 0 ORDER BY id").map { it[0] })
		assertEquals(2, select("SELECT id FROM medications").size)
	}

	@Test
	fun domainMappingSurvivesSqlite() {
		val domain = Medication(id = "m9", name = "Витамин", form = MedicationForm.DROP, stockAmount = BigDecimal("0.10"), lowStockThreshold = null)
		insertMedication(domain.toEntity())

		val row = select("SELECT id, name, form, stockAmount, lowStockThreshold, lowStockNotify, createdAt, updatedAt, deleted FROM medications").single()
		val read = MedicationEntity(
			id = row[0]!!, name = row[1]!!, form = MedicationForm.valueOf(row[2]!!), strength = "", unit = "", note = "",
			stockAmount = converters.stringToBigDecimal(row[3]), stockUnit = "",
			lowStockThreshold = converters.stringToBigDecimal(row[4]), lowStockNotify = row[5] == "1",
			createdAt = row[6]!!.toLong(), updatedAt = row[7]!!.toLong(), deleted = row[8] == "1",
		)
		assertEquals(domain.id, read.id)
		assertEquals(domain.form, read.form)
		assertEquals(0, domain.stockAmount!!.compareTo(read.stockAmount))
		assertNull(read.lowStockThreshold)
		assertFalse(read.deleted)
	}

	private fun medicationEntity(id: String, deleted: Boolean) = MedicationEntity(
		id = id, name = id, form = MedicationForm.OTHER, strength = "", unit = "", note = "", stockAmount = null, stockUnit = "",
		lowStockThreshold = null, lowStockNotify = false, createdAt = 0, updatedAt = 0, deleted = deleted,
	)

	private fun insertMedication(e: MedicationEntity) = exec(
		"INSERT INTO medications (id, name, form, strength, unit, note, stockAmount, stockUnit, lowStockThreshold, lowStockNotify, createdAt, updatedAt, deleted) " +
			"VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
		e.id, e.name, e.form, e.strength, e.unit, e.note, converters.bigDecimalToString(e.stockAmount), e.stockUnit,
		converters.bigDecimalToString(e.lowStockThreshold), e.lowStockNotify, e.createdAt, e.updatedAt, e.deleted,
	)

	private fun insertSchedule(e: ScheduleEntity) = exec(
		"INSERT INTO schedules (id, medicationId, dosage, dosageUnit, times, periodType, periodN, weekdayMask, takeDays, pauseDays, " +
			"startDate, endDate, remindersEnabled, note, createdAt, updatedAt, deleted) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
		e.id, e.medicationId, converters.bigDecimalToString(e.dosage), e.dosageUnit, converters.timesToJson(e.times), e.periodType,
		e.periodN, e.weekdayMask, e.takeDays, e.pauseDays, converters.dateToEpochDay(e.startDate), converters.dateToEpochDay(e.endDate),
		e.remindersEnabled, e.note, e.createdAt, e.updatedAt, e.deleted,
	)

	private fun insertRecordType(id: String, name: String, icon: String, fields: List<RecordField>) = exec(
		"INSERT INTO record_types (id, name, builtinKey, iconKey, fields, sortOrder, createdAt, updatedAt, deleted) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
		id, name, null, icon, converters.fieldsToJson(fields), 0, 0L, 0L, false,
	)

	private fun insertRecord(id: String, typeId: String, recordedAt: Long, values: Map<String, String>) = exec(
		"INSERT INTO record_entries (id, typeId, recordedAt, `values`, note, createdAt, updatedAt, deleted) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
		id, typeId, recordedAt, converters.valuesToJson(values), "", 0L, 0L, false,
	)

	private fun createSchema(conn: SQLiteConnection) {
		val database = Json.parseToJsonElement(schemaFile.readText()).jsonObject["database"]!!.jsonObject
		for (entity in database["entities"]!!.jsonArray.map { it.jsonObject }) {
			val table = entity["tableName"]!!.jsonPrimitive.content
			conn.execSQL(entity["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", table))
			entity["indices"]?.jsonArray?.forEach {
				conn.execSQL(it.jsonObject["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", table))
			}
		}
	}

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
