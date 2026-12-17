package com.example.openhealth.data.local

import com.example.openhealth.domain.LabStats
import com.example.openhealth.domain.LabFile
import com.example.openhealth.data.HealthRepository
import com.example.openhealth.domain.BuiltinRecordType
import com.example.openhealth.domain.BuiltinRecordTypes
import com.example.openhealth.domain.DoseActions
import com.example.openhealth.domain.DoseAttribution
import com.example.openhealth.domain.DoseKey
import com.example.openhealth.domain.DoseEvent
import com.example.openhealth.domain.DoseStatus
import com.example.openhealth.domain.LabPanel
import com.example.openhealth.domain.LabValue
import com.example.openhealth.domain.Medication
import com.example.openhealth.domain.PlannedDose
import com.example.openhealth.domain.ProfileTab
import com.example.openhealth.domain.ProfileTabs
import com.example.openhealth.domain.RecordEntry
import com.example.openhealth.domain.RecordType
import com.example.openhealth.domain.Schedule
import com.example.openhealth.domain.ScheduleCalculator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import com.example.openhealth.domain.MeasurementSchedule
import com.example.openhealth.domain.SymptomEntry
import java.util.UUID

/**
 * Реализация [HealthRepository] поверх Room-базы профиля.
 * [now] — время в epoch millis (метки удаления, отметки), [newId] — новые UUID, [zone] — часовой пояс для перевода
 * плановых моментов в epoch millis (плановые моменты в базе хранятся как millis, в домене — как локальное время).
 */
class LocalHealthRepository(
	private val dao: HealthDao,
	private val now: () -> Long = System::currentTimeMillis,
	private val newId: () -> String = { UUID.randomUUID().toString() },
	private val zone: ZoneId = ZoneId.systemDefault(),
) : HealthRepository {
	override fun observeMedications(): Flow<List<Medication>> =
		dao.observeMedications().map { list -> list.map { it.toDomain() } }

	override suspend fun saveMedication(medication: Medication) = dao.upsertMedication(medication.toEntity())

	override suspend fun deleteMedication(id: String) = dao.deleteMedicationWithSchedules(id, now())

	override fun observeSchedules(medicationId: String?): Flow<List<Schedule>> =
		combine(dao.observeSchedules(medicationId), dao.observeAmountCourseEvents()) { list, events -> resolveCourses(list.map { it.toDomain() }, events) }

	/** Графикам с курсом по количеству добавляет фактические отрезки приёма: по принятому, а не по календарю. */
	private fun resolveCourses(schedules: List<Schedule>, events: List<DoseEventEntity>): List<Schedule> {
		if (schedules.none { it.takeAmount != null }) return schedules
		val today = LocalDate.now()
		val byId = events.groupBy { it.scheduleId }
		return schedules.map { schedule ->
			if (schedule.takeAmount == null) schedule else {
				val taken = byId[schedule.id].orEmpty().groupBy { courseDay(it) }
					.mapValues { (_, list) -> list.fold(BigDecimal.ZERO) { sum, event -> sum.add(event.dosage ?: schedule.dosage) } }
				ScheduleCalculator.resolveCourse(schedule, taken, today)
			}
		}
	}

	private fun courseDay(event: DoseEventEntity): LocalDate =
		event.plannedLocal?.let { LocalDateTime.ofInstant(Instant.ofEpochMilli(it), ZoneOffset.UTC).toLocalDate() } ?: fromMillis(event.takenAt).toLocalDate()

	override suspend fun saveSchedule(schedule: Schedule) = dao.upsertSchedule(schedule.toEntity())

	override suspend fun deleteSchedule(id: String) = dao.markScheduleDeleted(id, now())

	override fun observeDoseEvents(from: Long, to: Long): Flow<List<DoseEvent>> =
		dao.observeDoseEvents(millisToLocal(from, zone), millisToLocal(to, zone), from, to).map { list -> list.map { it.toDomain(zone) } }

	override suspend fun saveDoseEvent(event: DoseEvent) = dao.upsertDoseEvent(event.toEntity(zone))

	override suspend fun deleteDoseEvent(id: String) = dao.markDoseEventDeleted(id, now())

	override suspend fun doseFor(scheduleId: String, plannedAt: Long): DoseEvent? =
		dao.doseFor(scheduleId, millisToLocal(plannedAt, zone))?.toDomain(zone)

	override suspend fun editPlannedDose(scheduleId: String, medicationId: String, plannedAt: Long, dosage: BigDecimal, note: String) {
		val existing = dao.doseFor(scheduleId, millisToLocal(plannedAt, zone))?.toDomain(zone)
		check(existing == null || existing.status == DoseStatus.PLANNED || existing.status == DoseStatus.SNOOZED) { "Приём уже отмечен" }
		val time = now()
		dao.upsertDoseEvent(
			DoseEvent(
				id = existing?.id ?: DoseKey(scheduleId, medicationId, plannedAt).eventId(zone), medicationId = medicationId, scheduleId = scheduleId, plannedAt = plannedAt,
				// отложенный приём остаётся отложенным: правка дозы отсрочку не снимает
				takenAt = time, status = existing?.status ?: DoseStatus.PLANNED, dosage = dosage, note = note,
				snoozedUntil = existing?.snoozedUntil, createdAt = existing?.createdAt ?: time, updatedAt = time,
			).toEntity(zone),
		)
	}

	override suspend fun snoozeDose(key: DoseKey, untilMillis: Long) {
		val existing = dao.doseFor(key.scheduleId, millisToLocal(key.plannedAt, zone))?.toDomain(zone)
		dao.upsertDoseEvent(DoseActions.snooze(existing, key, untilMillis, now(), existing?.id ?: key.eventId(zone)).toEntity(zone))
	}

	override suspend fun markTaken(key: DoseKey, takenAt: Long, dosage: BigDecimal?, note: String) {
		val existing = dao.doseFor(key.scheduleId, millisToLocal(key.plannedAt, zone))?.toDomain(zone)
		dao.upsertDoseEvent(DoseActions.take(existing, key, takenAt, dosage, note, now(), existing?.id ?: key.eventId(zone)).toEntity(zone))
	}

	override suspend fun markSkipped(key: DoseKey, note: String) {
		val existing = dao.doseFor(key.scheduleId, millisToLocal(key.plannedAt, zone))?.toDomain(zone)
		dao.upsertDoseEvent(DoseActions.skip(existing, key, note, now(), existing?.id ?: key.eventId(zone)).toEntity(zone))
	}

	override suspend fun clearSnooze(key: DoseKey) {
		val existing = dao.doseFor(key.scheduleId, millisToLocal(key.plannedAt, zone))?.toDomain(zone) ?: return
		DoseActions.clearSnooze(existing, now())?.let { dao.upsertDoseEvent(it.toEntity(zone)) }
	}

	override suspend fun plannedDoses(from: LocalDate, to: LocalDate): List<PlannedDose> {
		val events = dao.plannedDosesBetween(localKey(from.atStartOfDay()), localKey(to.plusDays(1).atStartOfDay()))
			.associateBy { it.scheduleId to it.plannedLocal }
		return resolveCourses(dao.observeSchedules(null).first().map { it.toDomain() }, dao.observeAmountCourseEvents().first()).flatMap { schedule ->
			ScheduleCalculator.plannedMoments(schedule, from, to).map { moment ->
				PlannedDose(schedule.id, schedule.medicationId, moment, events[schedule.id to localKey(moment)]?.status)
			}
		}
	}

	override suspend fun markOverdueDoses(lookbackDays: Long): Int {
		val nowMillis = now()
		val nowLocal = fromMillis(nowMillis)
		val threshold = observeNightThreshold().first()
		val from = nowLocal.toLocalDate().minusDays(lookbackDays)
		val to = nowLocal.toLocalDate()
		val events = dao.plannedDosesBetween(localKey(from.atStartOfDay()), localKey(to.plusDays(1).atStartOfDay()))
			.associateBy { it.scheduleId to it.plannedLocal }
		var changed = 0
		for (schedule in resolveCourses(dao.observeSchedules(null).first().map { it.toDomain() }, dao.observeAmountCourseEvents().first())) {
			val planned = ScheduleCalculator.plannedMoments(schedule, from, to)
			val statusOf = { moment: LocalDateTime -> events[schedule.id to localKey(moment)]?.status }
			for (moment in DoseAttribution.overdue(planned, statusOf, nowLocal, threshold)) {
				val millis = toMillis(moment)
				val existing = events[schedule.id to localKey(moment)]?.toDomain(zone)
				val missed = existing?.copy(status = DoseStatus.MISSED, takenAt = nowMillis, updatedAt = nowMillis)
					?: DoseEvent(
						id = DoseKey(schedule.id, schedule.medicationId, millis).eventId(zone), medicationId = schedule.medicationId, scheduleId = schedule.id, plannedAt = millis,
						takenAt = nowMillis, status = DoseStatus.MISSED, createdAt = nowMillis, updatedAt = nowMillis,
					)
				dao.upsertDoseEvent(missed.toEntity(zone))
				changed++
			}
		}
		return changed
	}

	override fun observeNightThreshold(): Flow<LocalTime> = dao.observeSetting(NIGHT_THRESHOLD_KEY).map { setting ->
		setting?.value?.let(LocalTime::parse) ?: DoseAttribution.DEFAULT_THRESHOLD
	}

	override suspend fun saveNightThreshold(time: LocalTime) = dao.upsertSetting(SettingEntity(NIGHT_THRESHOLD_KEY, time.toString()))

	override fun observeLabStaleMonths(): Flow<Int> = dao.observeSetting(LAB_STALE_MONTHS_KEY).map { setting ->
		setting?.value?.toIntOrNull()?.coerceAtLeast(0) ?: LabStats.DEFAULT_STALE_MONTHS
	}

	override fun observeLabImageNames(): Flow<Map<String, List<String>>> = dao.observeSetting(LAB_IMAGE_NAMES_KEY).map { setting ->
		setting?.value?.let { runCatching { imageNamesJson.decodeFromString(imageNamesSerializer, it) }.getOrNull() }.orEmpty()
	}

	override suspend fun saveLabImageNames(names: Map<String, List<String>>) =
		dao.upsertSetting(SettingEntity(LAB_IMAGE_NAMES_KEY, imageNamesJson.encodeToString(imageNamesSerializer, names.filterValues { it.isNotEmpty() })))

	override suspend fun saveLabStaleMonths(months: Int) = dao.upsertSetting(SettingEntity(LAB_STALE_MONTHS_KEY, months.coerceAtLeast(0).toString()))

	override fun observeRecordTypes(activeOnly: Boolean): Flow<List<RecordType>> =
		dao.observeRecordTypes(activeOnly).map { list -> list.map { it.toDomain() } }

	override suspend fun saveRecordType(type: RecordType) = dao.upsertRecordType(type.toEntity())

	override suspend fun deleteRecordType(id: String) = dao.deleteRecordTypeWithRecords(id, now())

	override suspend fun activateTemplate(key: BuiltinRecordType): RecordType {
		val time = now()
		val existing = dao.findBuiltinRecordType(key)?.toDomain()
		val type = when {
			existing == null -> BuiltinRecordTypes.instantiate(BuiltinRecordTypes.template(key), newId(), time)
			existing.active -> existing
			else -> existing.copy(active = true, activatedAt = time, updatedAt = time)
		}
		dao.upsertRecordType(type.toEntity())
		return type
	}

	override fun observeRecords(typeId: String?, from: Long, to: Long): Flow<List<RecordEntry>> =
		dao.observeRecords(typeId, from, to).map { list -> list.map { it.toDomain() } }

	override suspend fun saveRecord(record: RecordEntry) = dao.upsertRecord(record.toEntity())

	override suspend fun findRecord(id: String): RecordEntry? = dao.recordById(id)?.toDomain()

	override suspend fun deleteRecord(id: String) = dao.markRecordDeleted(id, now())

	override fun observeLabPanels(): Flow<List<LabPanel>> =
		dao.observeLabPanels().map { list -> list.map { it.toDomain() } }

	override suspend fun saveLabPanel(panel: LabPanel) = dao.upsertLabPanel(panel.toEntity())

	override suspend fun deleteLabPanel(id: String) = dao.deleteLabPanelWithValues(id, now())

	override fun observeLabFiles(): Flow<List<LabFile>> = dao.observeLabFiles().map { list -> list.map { it.toDomain() } }

	override suspend fun saveLabFile(file: LabFile) = dao.upsertLabFile(file.toEntity())

	override suspend fun deleteLabFile(id: String) = dao.markLabFileDeleted(id, now())

	override fun observeLabValues(): Flow<List<LabValue>> =
		dao.observeLabValues().map { list -> list.map { it.toDomain() } }

	override suspend fun saveLabValue(value: LabValue) = dao.upsertLabValue(value.toEntity())

	override suspend fun deleteLabValue(id: String) = dao.markLabValueDeleted(id, now())

	override fun observeVisibleTabs(): Flow<List<ProfileTab>> =
		dao.observeSetting(VISIBLE_TABS_KEY).map { ProfileTabs.decode(it?.value) }

	override suspend fun saveVisibleTabs(tabs: List<ProfileTab>) =
		dao.upsertSetting(SettingEntity(VISIBLE_TABS_KEY, ProfileTabs.encode(tabs)))

	/** Ключ слота — локальное время (см. [DoseEventEntity.plannedLocal]): не меняется вместе с часовым поясом. */
	private fun localKey(local: LocalDateTime): Long = local.toInstant(ZoneOffset.UTC).toEpochMilli()

	override suspend fun allDoseEvents(): List<DoseEvent> = dao.allDoseEvents().map { it.toDomain(zone) }

	override fun observeLastChange(): Flow<Long> = dao.observeLastChange().map { it ?: 0L }

	override fun observeTakenCounts(): Flow<Map<String, Int>> = dao.observeTakenCounts().map { rows -> rows.associate { it.scheduleId to it.n } }

	override fun observeMeasurementSchedules(typeId: String?): Flow<List<MeasurementSchedule>> =
		dao.observeMeasurementSchedules(typeId).map { list -> list.map { it.toDomain() } }

	override suspend fun saveMeasurementSchedule(schedule: MeasurementSchedule) = dao.upsertMeasurementSchedule(schedule.toEntity())

	override suspend fun deleteMeasurementSchedule(id: String) = dao.markMeasurementScheduleDeleted(id, now())

	override suspend fun deleteMeasurementSchedulesFor(typeId: String) = dao.markMeasurementSchedulesDeletedFor(typeId, now())

	override fun observeSymptoms(from: LocalDate, to: LocalDate): Flow<List<SymptomEntry>> =
		dao.observeSymptoms(from.toEpochDay(), to.toEpochDay()).map { list -> list.map { it.toDomain() } }

	override suspend fun setSymptom(day: LocalDate, key: String, count: Int) {
		val existing = dao.findSymptom(day.toEpochDay(), key)
		val time = now()
		when {
			count > 0 && existing == null -> dao.upsertSymptom(SymptomEntry(newId(), day, key, count, createdAt = time, updatedAt = time).toEntity())
			count > 0 && existing != null -> dao.upsertSymptom(existing.copy(count = count, deleted = false, updatedAt = time))
			existing != null && !existing.deleted -> dao.upsertSymptom(existing.copy(deleted = true, updatedAt = time))
		}
	}

	override fun observeFavoriteSymptoms(): Flow<List<String>> =
		dao.observeSetting(FAVORITE_SYMPTOMS_KEY).map { it?.value.orEmpty().split(',').filter { key -> key.isNotBlank() } }

	override suspend fun saveFavoriteSymptoms(keys: List<String>) = dao.upsertSetting(SettingEntity(FAVORITE_SYMPTOMS_KEY, keys.joinToString(",")))

	override fun observeReferences(): Flow<com.example.openhealth.domain.ReferenceBook> =
		dao.observeSetting(REFERENCES_KEY).map { com.example.openhealth.data.ReferenceCodec.decode(it?.value) }

	override suspend fun saveReferences(book: com.example.openhealth.domain.ReferenceBook) =
		dao.upsertSetting(SettingEntity(REFERENCES_KEY, com.example.openhealth.data.ReferenceCodec.encode(book)))

	override fun observeSkippedMeasurements(): Flow<Set<String>> =
		dao.observeSetting(SKIPPED_MEASUREMENTS_KEY).map { it?.value.orEmpty().split(NEWLINE).filter { key -> key.isNotBlank() }.toSet() }

	override suspend fun saveSkippedMeasurements(keys: Set<String>) =
		dao.upsertSetting(SettingEntity(SKIPPED_MEASUREMENTS_KEY, keys.sorted().joinToString(NEWLINE.toString())))

	override fun observeSummaryPeriods(): Flow<Map<String, Int>> = dao.observeSetting(SUMMARY_PERIODS_KEY).map { decodePeriods(it?.value) }

	override suspend fun saveSummaryPeriod(itemId: String, days: Int) {
		val current = decodePeriods(dao.settingNow(SUMMARY_PERIODS_KEY)?.value) + (itemId to days)
		dao.upsertSetting(SettingEntity(SUMMARY_PERIODS_KEY, current.entries.joinToString(";") { "${it.key}=${it.value}" }))
	}

	private fun decodePeriods(value: String?): Map<String, Int> = value.orEmpty().split(';').mapNotNull { part ->
		val (id, days) = part.split('=').takeIf { it.size == 2 } ?: return@mapNotNull null
		days.toIntOrNull()?.let { id to it }
	}.toMap()

	private fun toMillis(local: LocalDateTime): Long = local.atZone(zone).toInstant().toEpochMilli()

	private fun fromMillis(millis: Long): LocalDateTime = Instant.ofEpochMilli(millis).atZone(zone).toLocalDateTime()

	companion object {
		const val VISIBLE_TABS_KEY = "visible_tabs"
		const val NIGHT_THRESHOLD_KEY = "night_threshold"
		const val LAB_STALE_MONTHS_KEY = "lab_stale_months"
		const val LAB_IMAGE_NAMES_KEY = "lab_image_names"
		private val imageNamesJson = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
		private val imageNamesSerializer = kotlinx.serialization.builtins.MapSerializer(
			kotlinx.serialization.serializer<String>(),
			kotlinx.serialization.builtins.ListSerializer(kotlinx.serialization.serializer<String>()),
		)
		const val SUMMARY_PERIODS_KEY = "summary_periods"
		const val REFERENCES_KEY = "references"
		const val FAVORITE_SYMPTOMS_KEY = "favorite_symptoms"
		const val SKIPPED_MEASUREMENTS_KEY = "skipped_measurements"
		private const val NEWLINE = '\n'
	}
}
