package com.example.openhealth.data.report

import com.example.openhealth.domain.BuiltinRecordType
import com.example.openhealth.domain.BuiltinRecordTypes
import com.example.openhealth.domain.DoseUnit
import com.example.openhealth.domain.LabPanel
import com.example.openhealth.domain.LabValue
import com.example.openhealth.domain.Medication
import com.example.openhealth.domain.RecordEntry
import com.example.openhealth.domain.RecordType
import com.example.openhealth.domain.ReferenceBook
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReportTablesTest {
	private val zone = ZoneId.of("UTC")
	private val from = LocalDate.of(2026, 3, 1)
	private val labels = ReportLabels(
		"Дата", "Время", "Доза", "Отметка", "Заметка", "АД", "Показатель", "Норма", "Отметки", "Другие", "Да", "Нет", "ru",
		day = { d, year -> if (year) "$d" else "${d.dayOfMonth}.${d.monthValue}" },
		shortDay = { "$it" }, outcome = { it.name }, doseUnit = { "таб." }, symptom = { it }, specimen = { null },
		range = { min, max, _ -> if (min == null && max == null) null else "${min ?: ""}-${max ?: ""}" },
		special = { f, v -> if (f.key == "sleepMin") "${v.toInt() / 60} ч" else null },
		isTotal = { it.key == "steps" },
	)
	private val tables = ReportTables(labels, zone)
	private val options = ReportOptions(emptySet(), emptySet(), emptySet())

	private fun type(key: BuiltinRecordType) =
		BuiltinRecordTypes.templates.first { it.key == key }.let { RecordType(key.name, it.name, key, fields = it.fields) }

	private fun entry(type: RecordType, day: Int, hour: Int, vararg values: Pair<String, String>, note: String = "") = RecordEntry(
		"$day-$hour", type.id, LocalDateTime.of(2026, 3, day, hour, 5).atZone(zone).toInstant().toEpochMilli(), mapOf(*values), note,
	)

	private fun ReportTable.texts() = rows.map { r -> r.cells.map { it.text } }

	@Test
	fun pressureIsOneColumnAsInPaperDiary() {
		val bp = type(BuiltinRecordType.BLOOD_PRESSURE)
		val records = listOf(
			entry(bp, 6, 9, "systolic" to "121", "diastolic" to "77"),
			entry(bp, 3, 8, "systolic" to "111", "diastolic" to "71", "pulse" to "66"),
		)
		val table = tables.records(bp, records, options.copy(time = false), years = false)!!
		assertEquals(listOf("Дата", "АД, мм рт. ст.", "Пульс, уд/мин"), table.columns)
		assertEquals(listOf(listOf("3.3", "111/71", "66"), listOf("6.3", "121/77", "")), table.texts())
		assertEquals("6.3", tables.records(bp, records, options.copy(newestFirst = true), false)!!.texts().first().first())
	}

	@Test
	fun timeAndNotesAreOptional() {
		val weight = type(BuiltinRecordType.WEIGHT)
		val records = listOf(entry(weight, 3, 8, "weight" to "70.50", note = "после сна"))
		assertEquals(listOf(listOf("3.3", "08:05", "70.5", "после сна")), tables.records(weight, records, options.copy(notes = true), false)!!.texts())
		// Пустые заметки столбца не занимают
		assertEquals(3, tables.records(weight, listOf(entry(weight, 3, 8, "weight" to "70")), options.copy(notes = true), false)!!.columns.size)
		assertNull(tables.records(weight, emptyList(), options, false))
	}

	@Test
	fun dailyModeAveragesValuesAndSumsSteps() {
		val pulse = type(BuiltinRecordType.PULSE)
		val steps = type(BuiltinRecordType.STEPS)
		val daily = options.copy(daily = true)
		assertEquals(listOf(listOf("3.3", "66")), tables.records(pulse, listOf(entry(pulse, 3, 8, "pulse" to "60"), entry(pulse, 3, 20, "pulse" to "71")), daily, false)!!.texts())
		assertEquals(listOf(listOf("3.3", "3000")), tables.records(steps, listOf(entry(steps, 3, 8, "steps" to "1000"), entry(steps, 3, 20, "steps" to "2000")), daily, false)!!.texts())
	}

	@Test
	fun dosesShowAmountOnlyWhenTaken() {
		val med = Medication("m", "Тестин", strength = "5 мг")
		fun dose(day: Int, outcome: DoseOutcome, amount: String) = ReportDose(from.withDayOfMonth(day), LocalTime.of(11, 0), BigDecimal(amount), DoseUnit.TABLET, outcome)
		val item = ReportMedication(med, listOf(dose(2, DoseOutcome.SKIPPED, "1"), dose(1, DoseOutcome.TAKEN, "2.0")), MedicationLine("Тестин", 2, 1, 1))
		val table = tables.doses(item, options, false)!!
		assertEquals("Тестин, 5 мг", table.title)
		assertEquals(listOf(listOf("1.3", "11:00", "2 таб.", "TAKEN"), listOf("2.3", "11:00", "–", "SKIPPED")), table.texts())
	}

	@Test
	fun labsPutPanelsInColumnsAndMarkOutside() {
		val panels = listOf(LabPanel("b", from.plusDays(9), "Тест", "Лаб"), LabPanel("a", from, "Тест"))
		fun value(id: String, panel: String, name: String, number: String) = LabValue(id, panel, name, BigDecimal(number), "г/л", BigDecimal("10"), BigDecimal("20"))
		val values = listOf(value("1", "a", "Тестовый", "15"), value("2", "b", "Тестовый", "25"), value("3", "b", "Второй", "5"))
		val source = ReportSource(from, from.plusDays(30), emptyList(), emptyList(), panels, values, emptyList(), ReferenceBook(), null)
		val table = tables.labs(source, panels).single()
		assertEquals(listOf("Показатель", "Норма", "2026-03-01", "2026-03-10\nЛаб"), table.columns)
		assertEquals(listOf(listOf("Тестовый, г/л", "10-20", "15", "25 ↑"), listOf("Второй, г/л", "10-20", "", "5 ↓")), table.texts())
		assertTrue(table.rows[0].cells[3].strong && !table.rows[0].cells[2].strong)
		// Пять наборов в одну таблицу не лезут — вторая таблица
		val many = (0..4).map { LabPanel("p$it", from.plusDays(it.toLong()), "Тест") }
		val all = many.map { value("v${it.id}", it.id, "Тестовый", "12") }
		assertEquals(2, tables.labs(source.copy(panels = many, labValues = all), many).size)
	}

	@Test
	fun onlyChosenItemsGetIntoReport() {
		val bp = type(BuiltinRecordType.BLOOD_PRESSURE)
		val weight = type(BuiltinRecordType.WEIGHT)
		val source = ReportSource(
			from, from.plusDays(30), emptyList(),
			listOf(bp to listOf(entry(bp, 3, 8, "systolic" to "111", "diastolic" to "71")), weight to listOf(entry(weight, 3, 8, "weight" to "70"))),
			emptyList(), emptyList(), emptyList(), ReferenceBook(), null,
		)
		assertEquals(listOf("Вес"), tables.build(source, options.copy(types = setOf(weight.id))).map { it.title })
		assertTrue(tables.build(source, options.copy(types = setOf(weight.id), tables = false)).isEmpty())
	}
}
