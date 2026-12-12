package com.example.openhealth.data.sync

import com.example.openhealth.domain.DoseEvent
import com.example.openhealth.domain.DoseStatus
import com.example.openhealth.domain.DoseUnit
import com.example.openhealth.domain.Medication
import com.example.openhealth.domain.MedicationForm
import com.example.openhealth.domain.PeriodType
import com.example.openhealth.domain.ProfileTab
import com.example.openhealth.domain.Schedule
import com.example.openhealth.domain.Sex
import com.example.openhealth.domain.SymptomEntry
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class SyncCodecTest {
	private val moscow = ZoneId.of("Europe/Moscow")
	private val berlin = ZoneId.of("Europe/Berlin")
	private val settings = SyncCodec.Settings(LocalTime.of(5, 0), listOf(ProfileTab.TODAY, ProfileTab.SUMMARY), mapOf("m1" to 30), listOf("headache"))

	@Test
	fun medicationAndRotationScheduleSurviveARoundTrip() {
		val medication = Medication(
			id = "m1", name = "Тест-А", form = MedicationForm.SHAMPOO, unit = DoseUnit.APPLICATION, stockAmount = BigDecimal("12.50"),
			stockUnit = DoseUnit.APPLICATION, lowStockThreshold = BigDecimal("2"), lowStockNotify = true, expiryDate = LocalDate.of(2027, 1, 31),
			createdAt = 5, updatedAt = 6,
		)
		val morning = LocalTime.of(9, 0)
		val evening = LocalTime.of(21, 0)
		val schedule = Schedule(
			id = "s1", medicationId = "m1", dosage = BigDecimal("0.5"), times = listOf(morning, evening), periodType = PeriodType.ROTATION,
			startDate = LocalDate.of(2026, 3, 1), rotation = listOf(listOf(morning), listOf(morning, evening)), createdAt = 1, updatedAt = 2,
		)
		val docs = SyncCodec.toDocs(SyncCodec.Snapshot("Тест", Sex.FEMALE, settings, medications = listOf(medication), schedules = listOf(schedule)))
		assertEquals(medication, SyncCodec.medication(docs.first { it.type == SyncCodec.MEDICATIONS }))
		assertEquals(schedule, SyncCodec.schedule(docs.first { it.type == SyncCodec.SCHEDULES }))
		assertEquals(SyncCodec.MetaDoc("Тест", "FEMALE"), SyncCodec.meta(docs.first { it.type == SyncCodec.META }))
		assertEquals(settings, SyncCodec.settings(docs.first { it.type == SyncCodec.SETTINGS }))
	}

	@Test
	fun doseSlotKeepsItsLocalTimeInAnotherZone() {
		val planned = LocalDateTime.of(2026, 3, 10, 21, 0).atZone(moscow).toInstant().toEpochMilli()
		val event = DoseEvent(id = "d1", medicationId = "m1", scheduleId = "s1", plannedAt = planned, takenAt = 7, status = DoseStatus.TAKEN, dosage = BigDecimal.ONE)
		val doc = SyncCodec.toDocs(SyncCodec.Snapshot("Тест", Sex.UNSPECIFIED, settings, doseEvents = listOf(event)), moscow).first { it.type == SyncCodec.DOSE_EVENTS }
		// на устройстве в другом поясе слот остаётся 21:00 по местному времени
		val read = SyncCodec.doseEvent(doc, berlin)!!
		assertEquals(LocalDateTime.of(2026, 3, 10, 21, 0).atZone(berlin).toInstant().toEpochMilli(), read.plannedAt)
	}

	@Test
	fun symptomIdsAreStableAndParseable() {
		val day = LocalDate.of(2026, 5, 1)
		val id = SyncCodec.symptomId(day, "flow_light")
		assertEquals(day to "flow_light", SyncCodec.symptomKey(id))
		val docs = SyncCodec.toDocs(SyncCodec.Snapshot("Тест", Sex.FEMALE, settings, symptoms = listOf(SymptomEntry("x", day, "coffee", count = 3))))
		val entry = SyncCodec.symptom(docs.first { it.type == SyncCodec.SYMPTOMS })
		assertNotNull(entry)
		assertEquals(3, entry.count)
	}

	@Test
	fun documentsAreDeterministic() {
		val a = Medication(id = "a", name = "А")
		val b = Medication(id = "b", name = "Б")
		val first = SyncCodec.toDocs(SyncCodec.Snapshot("Тест", Sex.MALE, settings, medications = listOf(a, b)))
		val second = SyncCodec.toDocs(SyncCodec.Snapshot("Тест", Sex.MALE, settings, medications = listOf(b, a)))
		assertEquals(first, second)
	}

	@Test
	fun imageNamesTravelInDocumentsWithoutPaths() {
		val medication = Medication(id = "m1", name = "Тест-Б", imagePath = "/data/user/0/app/files/medications/local-path.jpg")
		val docs = SyncCodec.toDocs(
			SyncCodec.Snapshot("Тест", Sex.FEMALE, settings, avatar = "aa.jpg", medicationImages = mapOf("m1" to "bb.jpg"), medications = listOf(medication)),
		)
		val med = docs.single { it.type == SyncCodec.MEDICATIONS }
		assertEquals("bb.jpg", SyncCodec.medicationImage(med))
		assertEquals(false, med.data.contains("local-path"))
		assertEquals("aa.jpg", SyncCodec.meta(docs.single { it.type == SyncCodec.META })?.avatar)
		// документ без картинки (старая версия приложения) читается как «картинки нет»
		val old = SyncDoc(SyncCodec.MEDICATIONS, "m1", med.data.replace("\"image\":\"bb.jpg\"", "\"image\":null"))
		assertEquals(null, SyncCodec.medicationImage(old))
	}

	@Test
	fun labPanelImageTravelsAsNameWithoutPath() {
		val panel = com.example.openhealth.domain.LabPanel("p1", java.time.LocalDate.of(2026, 1, 10), "Тест-набор", imagePath = "/data/user/0/app/files/labs/local-path.jpg")
		val docs = SyncCodec.toDocs(SyncCodec.Snapshot("Тест", Sex.FEMALE, settings, labImages = mapOf("p1" to "cc.jpg"), labPanels = listOf(panel)))
		val doc = docs.single { it.type == SyncCodec.LAB_PANELS }
		assertEquals("cc.jpg", SyncCodec.labPanelImage(doc))
		assertEquals(false, doc.data.contains("local-path"))
		// документ старой версии без поля читается как «картинки нет»
		val old = SyncDoc(SyncCodec.LAB_PANELS, "p1", doc.data.replace(",\"image\":\"cc.jpg\"", ""))
		assertEquals(null, SyncCodec.labPanelImage(old))
		assertEquals("Тест-набор", SyncCodec.labPanel(old)?.name)
	}

	@Test
	fun labValueTravelsWithSignTextAndSpecimen() {
		val bound = com.example.openhealth.domain.LabValue("v1", "p1", "Тест-показатель", java.math.BigDecimal("0.6"), "мг/л", null, java.math.BigDecimal("5"), 1, 2, comparator = com.example.openhealth.domain.LabComparator.LESS, specimen = "serum")
		val word = com.example.openhealth.domain.LabValue("v2", "p1", "Тест-качественный", null, text = "отрицательно", createdAt = 1, updatedAt = 2)
		val docs = SyncCodec.toDocs(SyncCodec.Snapshot("Тест", Sex.FEMALE, settings, labValues = listOf(bound, word))).filter { it.type == SyncCodec.LAB_VALUES }
		assertEquals(listOf(bound, word), docs.map { SyncCodec.labValue(it) })
		// Документ прежнего формата (только число) читается как точное число
		val old = SyncDoc(SyncCodec.LAB_VALUES, "v3", "{\"id\":\"v3\",\"panelId\":\"p1\",\"parameterName\":\"Тест\",\"value\":\"1.5\",\"unit\":\"\",\"refMin\":null,\"refMax\":null,\"createdAt\":1,\"updatedAt\":1}")
		assertEquals(com.example.openhealth.domain.LabComparator.EXACT, SyncCodec.labValue(old)?.comparator)
		assertEquals(java.math.BigDecimal("1.5"), SyncCodec.labValue(old)?.value)
	}

	@Test
	fun labFileTravelsWithNameTypeAndServerFileWithoutPath() {
		val file = com.example.openhealth.domain.LabFile("f1", "p1", "бланк.pdf", "application/pdf", "/data/user/0/app/files/labfiles/local.pdf", 607, 1, 2)
		val docs = SyncCodec.toDocs(SyncCodec.Snapshot("Тест", Sex.FEMALE, settings, labFiles = listOf(file), labFileNames = mapOf("f1" to "dd.pdf")))
		val doc = docs.single { it.type == SyncCodec.LAB_FILES }
		assertEquals("dd.pdf", SyncCodec.labFileName(doc))
		assertEquals(false, doc.data.contains("local.pdf"))
		assertEquals(file.copy(path = null), SyncCodec.labFile(doc))
		// файл больше предела сервера: документ без имени — байты остаются на устройстве
		val big = SyncCodec.toDocs(SyncCodec.Snapshot("Тест", Sex.FEMALE, settings, labFiles = listOf(file))).single { it.type == SyncCodec.LAB_FILES }
		assertEquals(null, SyncCodec.labFileName(big))
	}
}
