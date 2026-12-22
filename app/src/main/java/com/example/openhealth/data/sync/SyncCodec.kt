package com.example.openhealth.data.sync

import com.example.openhealth.domain.LabComparator
import com.example.openhealth.domain.LabFile
import com.example.openhealth.domain.BuiltinRecordType
import com.example.openhealth.domain.DoseEvent
import com.example.openhealth.domain.DoseStatus
import com.example.openhealth.domain.DoseUnit
import com.example.openhealth.domain.FieldKind
import com.example.openhealth.domain.LabPanel
import com.example.openhealth.domain.LabValue
import com.example.openhealth.domain.MeasurementSchedule
import com.example.openhealth.domain.Medication
import com.example.openhealth.domain.MedicationForm
import com.example.openhealth.domain.PeriodType
import com.example.openhealth.domain.ProfileTab
import com.example.openhealth.domain.RecordEntry
import com.example.openhealth.domain.RecordField
import com.example.openhealth.domain.RecordType
import com.example.openhealth.domain.Schedule
import com.example.openhealth.domain.SchedulePause
import com.example.openhealth.domain.Sex
import com.example.openhealth.domain.SymptomEntry
import com.example.openhealth.domain.TimingNote
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * Профиль целиком в виде документов для сервера. Документ — одна сущность в JSON; числа с дробной частью — строками
 * (`BigDecimal`), даты — числом дней от 1970, плановый момент приёма — локальным временем (без часового пояса: так слот
 * графика совпадает на устройствах в разных поясах). Картинки (аватар, фото препаратов) пока не синхронизируются.
 *
 * Типы документов: `meta` (имя, пол), `settings`, `medications`, `schedules`, `doseEvents`, `recordTypes`, `records`,
 * `measurementSchedules`, `symptoms`, `labPanels`, `labValues`, `labFiles`.
 */
object SyncCodec {
	private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

	const val META = "meta"
	const val SETTINGS = "settings"
	const val MEDICATIONS = "medications"
	const val SCHEDULES = "schedules"
	const val DOSE_EVENTS = "doseEvents"
	const val RECORD_TYPES = "recordTypes"
	const val RECORDS = "records"
	const val MEASUREMENT_SCHEDULES = "measurementSchedules"
	const val SYMPTOMS = "symptoms"
	const val LAB_PANELS = "labPanels"
	const val LAB_VALUES = "labValues"
	const val LAB_FILES = "labFiles"

	/** Имя и пол профиля. */
	@Serializable
	data class MetaDoc(
		val name: String,
		val sex: String,
		val colorMode: String = "APP",
		val colorSeed: Int? = null,
		val avatar: String? = null,
		val kind: String = "HUMAN",
		val birthDate: String? = null,
		val pregnancyDue: String? = null,
	)

	/** Настройки профиля: ночной порог, вкладки, периоды сводки, избранные отметки. */
	@Serializable
	data class SettingsDoc(
		val nightThreshold: String,
		val visibleTabs: List<String>,
		val summaryPeriods: Map<String, Int> = emptyMap(),
		val favoriteSymptoms: List<String> = emptyList(),
		val skippedMeasurements: List<String> = emptyList(),
		/** Свои референсы профиля ([com.example.openhealth.data.ReferenceCodec]); `null` — документ старой версии, свои не трогаем. */
		val references: String? = null,
		/** Срок «устаревших» показателей анализов в месяцах; `null` — документ старой версии, срок не трогаем. */
		val labStaleMonths: Int? = null,
	)

	@Serializable
	data class MedicationDoc(
		val id: String, val name: String, val form: String, val strength: String, val unit: String, val note: String,
		val stockAmount: String?, val stockUnit: String, val lowStockThreshold: String?, val lowStockNotify: Boolean,
		val expiryDate: Long?, val createdAt: Long, val updatedAt: Long,
		/** Картинка препарата — имя файла на сервере (отпечаток содержимого); `null` — картинки нет. */
		val image: String? = null,
		val lowStockDays: Int? = null,
	)

	@Serializable
	data class ScheduleDoc(
		val id: String, val medicationId: String, val dosage: String, val dosageUnit: String, val times: List<String>,
		val periodType: String, val periodN: Int?, val weekdayMask: Int?, val takeDays: Int?, val pauseDays: Int?,
		val startDate: Long, val endDate: Long?, val remindersEnabled: Boolean, val timingNote: String, val note: String,
		val rotation: List<List<String>>, val createdAt: Long, val updatedAt: Long, val takeAmount: String? = null,
		/** Момент завершения графика, локальное время ISO; `null` — действует. */
		val finishedAt: String? = null,
		/** Момент начала графика, созданного взамен завершённого, локальное время ISO; `null` — с даты начала. */
		val startFrom: String? = null,
		/** Паузы графика ([SchedulePause.toText]); пусто — пауз не было. */
		val pauses: List<String> = emptyList(),
	)

	@Serializable
	data class DoseEventDoc(
		val id: String, val medicationId: String, val scheduleId: String?, val plannedLocal: String?, val takenAt: Long,
		val status: String, val dosage: String?, val note: String, val snoozedUntil: Long?, val createdAt: Long, val updatedAt: Long,
	)

	@Serializable
	data class FieldDoc(val key: String, val label: String, val kind: String, val unit: String?, val min: String?, val max: String?, val required: Boolean)

	@Serializable
	data class RecordTypeDoc(
		val id: String, val name: String, val builtinKey: String?, val iconKey: String, val fields: List<FieldDoc>, val sortOrder: Int,
		val active: Boolean, val activatedAt: Long?, val createdAt: Long, val updatedAt: Long,
	)

	@Serializable
	data class RecordDoc(val id: String, val typeId: String, val recordedAt: Long, val values: Map<String, String>, val note: String, val createdAt: Long, val updatedAt: Long)

	@Serializable
	data class MeasurementScheduleDoc(
		val id: String, val typeId: String, val times: List<String>, val periodType: String, val periodN: Int?, val weekdayMask: Int?,
		val takeDays: Int?, val pauseDays: Int?, val startDate: Long, val endDate: Long?, val remindersEnabled: Boolean, val note: String,
		val createdAt: Long, val updatedAt: Long,
	)

	@Serializable
	data class SymptomDoc(val day: Long, val key: String, val count: Int, val createdAt: Long, val updatedAt: Long)

	@Serializable
	data class LabPanelDoc(
		val id: String, val date: Long, val name: String, val laboratory: String, val note: String, val createdAt: Long, val updatedAt: Long,
		/** Имя файла картинки набора на сервере; `null` — картинки нет. */
		val image: String? = null,
	)

	@Serializable
	data class LabValueDoc(
		val id: String, val panelId: String, val parameterName: String, val value: String?, val unit: String,
		val refMin: String?, val refMax: String?, val createdAt: Long, val updatedAt: Long,
		val comparator: String = "EXACT", val text: String = "", val specimen: String = "",
		val refWords: List<String> = emptyList(), val noNorm: Boolean = false,
	)

	/** Файл набора анализов: подпись и тип; сами байты лежат на сервере отдельно под именем [file] (см. [ImageSync]). */
	@Serializable
	data class LabFileDoc(
		val id: String, val panelId: String, val name: String, val mime: String, val size: Long, val createdAt: Long, val updatedAt: Long,
		val file: String? = null,
	)

	/** Всё содержимое профиля, из которого получаются документы. */
	data class Snapshot(
		val name: String,
		val sex: Sex,
		val settings: Settings,
		val kind: com.example.openhealth.domain.ProfileKind = com.example.openhealth.domain.ProfileKind.HUMAN,
		val colorMode: com.example.openhealth.domain.ProfileColorMode = com.example.openhealth.domain.ProfileColorMode.APP,
		val colorSeed: Int? = null,
		/** Имя файла аватара на сервере (см. [ImageSync]); `null` — аватара нет. */
		val avatar: String? = null,
		val birthDate: java.time.LocalDate? = null,
		val pregnancyDue: java.time.LocalDate? = null,
		/** Имена файлов картинок препаратов на сервере: id препарата → имя. */
		val medicationImages: Map<String, String> = emptyMap(),
		/** Имена файлов картинок наборов анализов на сервере: id набора → имя. */
		val labImages: Map<String, String> = emptyMap(),
		val medications: List<Medication> = emptyList(),
		val schedules: List<Schedule> = emptyList(),
		val doseEvents: List<DoseEvent> = emptyList(),
		val recordTypes: List<RecordType> = emptyList(),
		val records: List<RecordEntry> = emptyList(),
		val measurementSchedules: List<MeasurementSchedule> = emptyList(),
		val symptoms: List<SymptomEntry> = emptyList(),
		val labPanels: List<LabPanel> = emptyList(),
		val labValues: List<LabValue> = emptyList(),
		val labFiles: List<LabFile> = emptyList(),
		/** Имена файлов наборов на сервере: id файла → имя. */
		val labFileNames: Map<String, String> = emptyMap(),
	)

	data class Settings(
		val nightThreshold: LocalTime,
		val visibleTabs: List<ProfileTab>,
		val summaryPeriods: Map<String, Int>,
		val favoriteSymptoms: List<String>,
		val skippedMeasurements: List<String> = emptyList(),
		val references: String? = null,
		val labStaleMonths: Int? = null,
	)

	/** Отметка за день как документ: id составной (день и ключ), чтобы один и тот же симптом не дублировался. */
	fun symptomId(day: LocalDate, key: String): String = "${day.toEpochDay()}-$key"

	fun toDocs(snapshot: Snapshot, zone: ZoneId = ZoneId.systemDefault()): List<SyncDoc> = buildList {
		add(SyncDoc(META, "profile", json.encodeToString(MetaDoc.serializer(), MetaDoc(snapshot.name, snapshot.sex.name, snapshot.colorMode.name, snapshot.colorSeed, snapshot.avatar, snapshot.kind.name, snapshot.birthDate?.toString(), snapshot.pregnancyDue?.toString()))))
		val s = snapshot.settings
		add(
			SyncDoc(
				SETTINGS, "profile",
				json.encodeToString(
					SettingsDoc.serializer(),
					SettingsDoc(s.nightThreshold.toString(), s.visibleTabs.map { it.name }, s.summaryPeriods.toSortedMap(), s.favoriteSymptoms, s.skippedMeasurements.sorted(), s.references, s.labStaleMonths),
				),
			),
		)
		snapshot.medications.sortedBy { it.id }.forEach { add(SyncDoc(MEDICATIONS, it.id, json.encodeToString(MedicationDoc.serializer(), medicationDoc(it, snapshot.medicationImages[it.id])))) }
		snapshot.schedules.sortedBy { it.id }.forEach { add(SyncDoc(SCHEDULES, it.id, json.encodeToString(ScheduleDoc.serializer(), scheduleDoc(it)))) }
		snapshot.doseEvents.sortedBy { it.id }.forEach { add(SyncDoc(DOSE_EVENTS, it.id, json.encodeToString(DoseEventDoc.serializer(), doseEventDoc(it, zone)))) }
		snapshot.recordTypes.sortedBy { it.id }.forEach { add(SyncDoc(RECORD_TYPES, it.id, json.encodeToString(RecordTypeDoc.serializer(), recordTypeDoc(it)))) }
		snapshot.records.sortedBy { it.id }.forEach {
			add(SyncDoc(RECORDS, it.id, json.encodeToString(RecordDoc.serializer(), RecordDoc(it.id, it.typeId, it.recordedAt, it.values.toSortedMap(), it.note, it.createdAt, it.updatedAt))))
		}
		snapshot.measurementSchedules.sortedBy { it.id }.forEach {
			add(SyncDoc(MEASUREMENT_SCHEDULES, it.id, json.encodeToString(MeasurementScheduleDoc.serializer(), measurementScheduleDoc(it))))
		}
		snapshot.symptoms.sortedBy { symptomId(it.day, it.key) }.forEach {
			add(SyncDoc(SYMPTOMS, symptomId(it.day, it.key), json.encodeToString(SymptomDoc.serializer(), SymptomDoc(it.day.toEpochDay(), it.key, it.count, it.createdAt, it.updatedAt))))
		}
		snapshot.labPanels.sortedBy { it.id }.forEach {
			add(SyncDoc(LAB_PANELS, it.id, json.encodeToString(LabPanelDoc.serializer(), LabPanelDoc(it.id, it.date.toEpochDay(), it.name, it.laboratory, it.note, it.createdAt, it.updatedAt, snapshot.labImages[it.id]))))
		}
		snapshot.labValues.sortedBy { it.id }.forEach {
			add(
				SyncDoc(
					LAB_VALUES, it.id,
					json.encodeToString(LabValueDoc.serializer(), LabValueDoc(it.id, it.panelId, it.parameterName, it.value?.toPlainString(), it.unit, it.refMin?.toPlainString(), it.refMax?.toPlainString(), it.createdAt, it.updatedAt, it.comparator.name, it.text, it.specimen, it.refWords, it.noNorm)),
				),
			)
		}
		snapshot.labFiles.sortedBy { it.id }.forEach {
			add(SyncDoc(LAB_FILES, it.id, json.encodeToString(LabFileDoc.serializer(), LabFileDoc(it.id, it.panelId, it.name, it.mime, it.size, it.createdAt, it.updatedAt, snapshot.labFileNames[it.id]))))
		}
	}

	private fun medicationDoc(m: Medication, image: String?) = MedicationDoc(
		m.id, m.name, m.form.name, m.strength, m.unit.name, m.note, m.stockAmount?.toPlainString(), m.stockUnit.name,
		m.lowStockThreshold?.toPlainString(), m.lowStockNotify, m.expiryDate?.toEpochDay(), m.createdAt, m.updatedAt, image, m.lowStockDays,
	)

	private fun scheduleDoc(s: Schedule) = ScheduleDoc(
		s.id, s.medicationId, s.dosage.toPlainString(), s.dosageUnit.name, s.times.map { it.toString() }, s.periodType.name, s.periodN,
		s.weekdayMask, s.takeDays, s.pauseDays, s.startDate.toEpochDay(), s.endDate?.toEpochDay(), s.remindersEnabled, s.timingNote.name, s.note,
		s.rotation.map { day -> day.map { it.toString() } }, s.createdAt, s.updatedAt, s.takeAmount?.toPlainString(),
		s.finishedAt?.toString(), s.startFrom?.toString(), s.pauses.map { it.toText() },
	)

	private fun doseEventDoc(e: DoseEvent, zone: ZoneId) = DoseEventDoc(
		e.id, e.medicationId, e.scheduleId, e.plannedAt?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDateTime().toString() },
		e.takenAt, e.status.name, e.dosage?.toPlainString(), e.note, e.snoozedUntil, e.createdAt, e.updatedAt,
	)

	private fun recordTypeDoc(t: RecordType) = RecordTypeDoc(
		t.id, t.name, t.builtinKey?.name, t.iconKey,
		t.fields.map { FieldDoc(it.key, it.label, it.kind.name, it.unit, it.min?.toPlainString(), it.max?.toPlainString(), it.required) },
		t.sortOrder, t.active, t.activatedAt, t.createdAt, t.updatedAt,
	)

	private fun measurementScheduleDoc(s: MeasurementSchedule) = MeasurementScheduleDoc(
		s.id, s.typeId, s.times.map { it.toString() }, s.periodType.name, s.periodN, s.weekdayMask, s.takeDays, s.pauseDays,
		s.startDate.toEpochDay(), s.endDate?.toEpochDay(), s.remindersEnabled, s.note, s.createdAt, s.updatedAt,
	)

	// ---- обратно: документ → сущность (повреждённые или неизвестные документы пропускаются)

	fun meta(doc: SyncDoc): MetaDoc? = decode(doc) { json.decodeFromString(MetaDoc.serializer(), it) }

	fun settings(doc: SyncDoc): Settings? = decode(doc) {
		val d = json.decodeFromString(SettingsDoc.serializer(), it)
		Settings(
			nightThreshold = LocalTime.parse(d.nightThreshold),
			visibleTabs = d.visibleTabs.mapNotNull { name -> enumOrNull<ProfileTab>(name) },
			summaryPeriods = d.summaryPeriods,
			favoriteSymptoms = d.favoriteSymptoms,
			skippedMeasurements = d.skippedMeasurements,
			references = d.references,
			labStaleMonths = d.labStaleMonths,
		)
	}

	/** Имя файла картинки препарата на сервере из документа препарата; `null` — картинки нет. */
	fun medicationImage(doc: SyncDoc): String? = decode(doc) { json.decodeFromString(MedicationDoc.serializer(), it).image }

	fun medication(doc: SyncDoc): Medication? = decode(doc) {
		val d = json.decodeFromString(MedicationDoc.serializer(), it)
		Medication(
			id = d.id, name = d.name, form = enumOr(d.form, MedicationForm.OTHER), strength = d.strength, unit = enumOr(d.unit, DoseUnit.OTHER),
			note = d.note, stockAmount = d.stockAmount?.let(::BigDecimal), stockUnit = enumOr(d.stockUnit, DoseUnit.OTHER),
			lowStockThreshold = d.lowStockThreshold?.let(::BigDecimal), lowStockNotify = d.lowStockNotify, lowStockDays = d.lowStockDays,
			expiryDate = d.expiryDate?.let(LocalDate::ofEpochDay), createdAt = d.createdAt, updatedAt = d.updatedAt,
		)
	}

	fun schedule(doc: SyncDoc): Schedule? = decode(doc) {
		val d = json.decodeFromString(ScheduleDoc.serializer(), it)
		Schedule(
			id = d.id, medicationId = d.medicationId, dosage = BigDecimal(d.dosage), dosageUnit = enumOr(d.dosageUnit, DoseUnit.OTHER),
			times = d.times.map(LocalTime::parse), periodType = enumOr(d.periodType, PeriodType.DAILY), periodN = d.periodN,
			weekdayMask = d.weekdayMask, takeDays = d.takeDays, pauseDays = d.pauseDays, startDate = LocalDate.ofEpochDay(d.startDate),
			endDate = d.endDate?.let(LocalDate::ofEpochDay), remindersEnabled = d.remindersEnabled, timingNote = enumOr(d.timingNote, TimingNote.BY_TIME),
			note = d.note, rotation = d.rotation.map { day -> day.map(LocalTime::parse) }, takeAmount = d.takeAmount?.let(::BigDecimal),
			finishedAt = d.finishedAt?.let(LocalDateTime::parse), startFrom = d.startFrom?.let(LocalDateTime::parse),
			pauses = d.pauses.mapNotNull(SchedulePause::parse),
			createdAt = d.createdAt, updatedAt = d.updatedAt,
		)
	}

	fun doseEvent(doc: SyncDoc, zone: ZoneId = ZoneId.systemDefault()): DoseEvent? = decode(doc) {
		val d = json.decodeFromString(DoseEventDoc.serializer(), it)
		DoseEvent(
			id = d.id, medicationId = d.medicationId, scheduleId = d.scheduleId,
			plannedAt = d.plannedLocal?.let { local -> LocalDateTime.parse(local).atZone(zone).toInstant().toEpochMilli() },
			takenAt = d.takenAt, status = enumOr(d.status, DoseStatus.TAKEN), dosage = d.dosage?.let(::BigDecimal), note = d.note,
			snoozedUntil = d.snoozedUntil, createdAt = d.createdAt, updatedAt = d.updatedAt,
		)
	}

	fun recordType(doc: SyncDoc): RecordType? = decode(doc) {
		val d = json.decodeFromString(RecordTypeDoc.serializer(), it)
		RecordType(
			id = d.id, name = d.name, builtinKey = d.builtinKey?.let { key -> enumOrNull<BuiltinRecordType>(key) }, iconKey = d.iconKey,
			fields = d.fields.map { f -> RecordField(f.key, f.label, enumOr(f.kind, FieldKind.TEXT), f.unit, f.min?.let(::BigDecimal), f.max?.let(::BigDecimal), f.required) },
			sortOrder = d.sortOrder, active = d.active, activatedAt = d.activatedAt, createdAt = d.createdAt, updatedAt = d.updatedAt,
		)
	}

	fun record(doc: SyncDoc): RecordEntry? = decode(doc) {
		val d = json.decodeFromString(RecordDoc.serializer(), it)
		RecordEntry(d.id, d.typeId, d.recordedAt, d.values, d.note, d.createdAt, d.updatedAt)
	}

	fun measurementSchedule(doc: SyncDoc): MeasurementSchedule? = decode(doc) {
		val d = json.decodeFromString(MeasurementScheduleDoc.serializer(), it)
		MeasurementSchedule(
			id = d.id, typeId = d.typeId, times = d.times.map(LocalTime::parse), periodType = enumOr(d.periodType, PeriodType.DAILY), periodN = d.periodN,
			weekdayMask = d.weekdayMask, takeDays = d.takeDays, pauseDays = d.pauseDays, startDate = LocalDate.ofEpochDay(d.startDate),
			endDate = d.endDate?.let(LocalDate::ofEpochDay), remindersEnabled = d.remindersEnabled, note = d.note, createdAt = d.createdAt, updatedAt = d.updatedAt,
		)
	}

	fun symptom(doc: SyncDoc): SymptomEntry? = decode(doc) {
		val d = json.decodeFromString(SymptomDoc.serializer(), it)
		SymptomEntry(id = doc.id, day = LocalDate.ofEpochDay(d.day), key = d.key, count = d.count, createdAt = d.createdAt, updatedAt = d.updatedAt)
	}

	/** Имя файла картинки набора анализов на сервере из его документа; `null` — картинки нет. */
	fun labPanelImage(doc: SyncDoc): String? = decode(doc) { json.decodeFromString(LabPanelDoc.serializer(), it).image }

	fun labPanel(doc: SyncDoc): LabPanel? = decode(doc) {
		val d = json.decodeFromString(LabPanelDoc.serializer(), it)
		LabPanel(d.id, LocalDate.ofEpochDay(d.date), d.name, d.laboratory, d.note, d.createdAt, d.updatedAt)
	}

	fun labValue(doc: SyncDoc): LabValue? = decode(doc) {
		val d = json.decodeFromString(LabValueDoc.serializer(), it)
		LabValue(
			d.id, d.panelId, d.parameterName, d.value?.let(::BigDecimal), d.unit, d.refMin?.let(::BigDecimal), d.refMax?.let(::BigDecimal), d.createdAt, d.updatedAt,
			comparator = runCatching { LabComparator.valueOf(d.comparator) }.getOrDefault(LabComparator.EXACT),
			text = if (d.value == null && d.text.isBlank()) "?" else d.text, specimen = d.specimen, refWords = d.refWords, noNorm = d.noNorm,
		)
	}

	/** Имя файла набора на сервере из его документа; `null` — байтов нет (файл слишком большой или не загружен). */
	fun labFileName(doc: SyncDoc): String? = decode(doc) { json.decodeFromString(LabFileDoc.serializer(), it).file }

	/** Файл набора без пути: путь на этом устройстве подставляет [SyncManager] после скачивания. */
	fun labFile(doc: SyncDoc): LabFile? = decode(doc) {
		val d = json.decodeFromString(LabFileDoc.serializer(), it)
		LabFile(d.id, d.panelId, d.name, d.mime, null, d.size, d.createdAt, d.updatedAt)
	}

	/** Ключ и день отметки из id документа `symptoms` (`<день>-<ключ>`); `null`, если id другой формы. */
	fun symptomKey(id: String): Pair<LocalDate, String>? {
		val day = id.substringBefore('-').toLongOrNull() ?: return null
		return LocalDate.ofEpochDay(day) to id.substringAfter('-')
	}

	private inline fun <T> decode(doc: SyncDoc, block: (String) -> T): T? = try { block(doc.data) } catch (e: Exception) { null }

	private inline fun <reified E : Enum<E>> enumOrNull(name: String): E? = enumValues<E>().firstOrNull { it.name == name }

	private inline fun <reified E : Enum<E>> enumOr(name: String, default: E): E = enumOrNull<E>(name) ?: default
}
