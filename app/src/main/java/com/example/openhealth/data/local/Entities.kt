package com.example.openhealth.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.openhealth.domain.BuiltinRecordType
import com.example.openhealth.domain.DoseEvent
import com.example.openhealth.domain.DoseStatus
import com.example.openhealth.domain.DoseUnit
import com.example.openhealth.domain.Medication
import com.example.openhealth.domain.MedicationForm
import com.example.openhealth.domain.PeriodType
import com.example.openhealth.domain.RecordEntry
import com.example.openhealth.domain.RecordField
import com.example.openhealth.domain.RecordReminder
import com.example.openhealth.domain.RecordType
import com.example.openhealth.domain.Schedule
import com.example.openhealth.domain.TimingNote
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime

// Все сущности имеют строковый UUID, updatedAt (epoch millis) и мягкое удаление deleted — задел под синхронизацию.
// Поля с BigDecimal, датами и списками хранятся через конвертеры из Converters.
// Колонки, добавленные в версии 2, имеют defaultValue, совпадающий с ALTER TABLE в миграции (см. HealthDatabase.MIGRATION_1_2).

@Entity(tableName = "medications", indices = [Index("deleted")])
data class MedicationEntity(
	@PrimaryKey val id: String,
	val name: String,
	val form: MedicationForm,
	val strength: String,
	val unit: DoseUnit,
	val note: String,
	val stockAmount: BigDecimal?,
	val stockUnit: DoseUnit,
	val lowStockThreshold: BigDecimal?,
	val lowStockNotify: Boolean,
	val createdAt: Long,
	val updatedAt: Long,
	val deleted: Boolean,
	val expiryDate: LocalDate?,
	val imagePath: String?,
)

@Entity(tableName = "schedules", indices = [Index("medicationId"), Index("deleted")])
data class ScheduleEntity(
	@PrimaryKey val id: String,
	val medicationId: String,
	val dosage: BigDecimal,
	val dosageUnit: DoseUnit,
	val times: List<LocalTime>,
	val periodType: PeriodType,
	val periodN: Int?,
	val weekdayMask: Int?,
	val takeDays: Int?,
	val pauseDays: Int?,
	val startDate: LocalDate,
	val endDate: LocalDate?,
	val remindersEnabled: Boolean,
	val note: String,
	val createdAt: Long,
	val updatedAt: Long,
	val deleted: Boolean,
	@ColumnInfo(defaultValue = "'BY_TIME'") val timingNote: TimingNote,
)

@Entity(tableName = "dose_events", indices = [Index("medicationId"), Index("takenAt"), Index("deleted")])
data class DoseEventEntity(
	@PrimaryKey val id: String,
	val medicationId: String,
	val scheduleId: String?,
	val plannedAt: Long?,
	val takenAt: Long,
	val status: DoseStatus,
	val dosage: BigDecimal?,
	val note: String,
	val createdAt: Long,
	val updatedAt: Long,
	val deleted: Boolean,
	val snoozedUntil: Long?,
)

@Entity(tableName = "record_types", indices = [Index("deleted")])
data class RecordTypeEntity(
	@PrimaryKey val id: String,
	val name: String,
	val builtinKey: BuiltinRecordType?,
	val iconKey: String,
	val fields: List<RecordField>,
	val sortOrder: Int,
	val createdAt: Long,
	val updatedAt: Long,
	val deleted: Boolean,
	@ColumnInfo(defaultValue = "1") val active: Boolean,
	val activatedAt: Long?,
	@ColumnInfo(defaultValue = "0") val reminderEnabled: Boolean,
	@ColumnInfo(defaultValue = "1") val reminderIntervalDays: Int,
	@ColumnInfo(defaultValue = "'09:00'") val reminderTime: LocalTime,
)

@Entity(tableName = "record_entries", indices = [Index("typeId", "recordedAt"), Index("deleted")])
data class RecordEntryEntity(
	@PrimaryKey val id: String,
	val typeId: String,
	val recordedAt: Long,
	val values: Map<String, String>,
	val note: String,
	val createdAt: Long,
	val updatedAt: Long,
	val deleted: Boolean,
)

/** Настройки профиля «ключ — значение» (например, видимые вкладки). */
@Entity(tableName = "settings")
data class SettingEntity(
	@PrimaryKey val key: String,
	val value: String,
)

fun MedicationEntity.toDomain() = Medication(
	id = id, name = name, form = form, strength = strength, unit = unit, note = note,
	stockAmount = stockAmount, stockUnit = stockUnit, lowStockThreshold = lowStockThreshold, lowStockNotify = lowStockNotify,
	expiryDate = expiryDate, imagePath = imagePath,
	createdAt = createdAt, updatedAt = updatedAt, deleted = deleted,
)

fun Medication.toEntity() = MedicationEntity(
	id = id, name = name, form = form, strength = strength, unit = unit, note = note,
	stockAmount = stockAmount, stockUnit = stockUnit, lowStockThreshold = lowStockThreshold, lowStockNotify = lowStockNotify,
	createdAt = createdAt, updatedAt = updatedAt, deleted = deleted, expiryDate = expiryDate, imagePath = imagePath,
)

fun ScheduleEntity.toDomain() = Schedule(
	id = id, medicationId = medicationId, dosage = dosage, dosageUnit = dosageUnit, times = times, periodType = periodType,
	periodN = periodN, weekdayMask = weekdayMask, takeDays = takeDays, pauseDays = pauseDays,
	startDate = startDate, endDate = endDate, remindersEnabled = remindersEnabled, timingNote = timingNote, note = note,
	createdAt = createdAt, updatedAt = updatedAt, deleted = deleted,
)

fun Schedule.toEntity() = ScheduleEntity(
	id = id, medicationId = medicationId, dosage = dosage, dosageUnit = dosageUnit, times = times, periodType = periodType,
	periodN = periodN, weekdayMask = weekdayMask, takeDays = takeDays, pauseDays = pauseDays,
	startDate = startDate, endDate = endDate, remindersEnabled = remindersEnabled, timingNote = timingNote, note = note,
	createdAt = createdAt, updatedAt = updatedAt, deleted = deleted,
)

fun DoseEventEntity.toDomain() = DoseEvent(
	id = id, medicationId = medicationId, scheduleId = scheduleId, plannedAt = plannedAt, takenAt = takenAt,
	status = status, dosage = dosage, note = note, snoozedUntil = snoozedUntil, createdAt = createdAt, updatedAt = updatedAt, deleted = deleted,
)

fun DoseEvent.toEntity() = DoseEventEntity(
	id = id, medicationId = medicationId, scheduleId = scheduleId, plannedAt = plannedAt, takenAt = takenAt,
	status = status, dosage = dosage, note = note, snoozedUntil = snoozedUntil, createdAt = createdAt, updatedAt = updatedAt, deleted = deleted,
)

fun RecordTypeEntity.toDomain() = RecordType(
	id = id, name = name, builtinKey = builtinKey, iconKey = iconKey, fields = fields, sortOrder = sortOrder,
	active = active, activatedAt = activatedAt,
	reminder = RecordReminder(enabled = reminderEnabled, intervalDays = reminderIntervalDays, time = reminderTime),
	createdAt = createdAt, updatedAt = updatedAt, deleted = deleted,
)

fun RecordType.toEntity() = RecordTypeEntity(
	id = id, name = name, builtinKey = builtinKey, iconKey = iconKey, fields = fields, sortOrder = sortOrder,
	createdAt = createdAt, updatedAt = updatedAt, deleted = deleted,
	active = active, activatedAt = activatedAt,
	reminderEnabled = reminder.enabled, reminderIntervalDays = reminder.intervalDays, reminderTime = reminder.time,
)

fun RecordEntryEntity.toDomain() = RecordEntry(
	id = id, typeId = typeId, recordedAt = recordedAt, values = values, note = note,
	createdAt = createdAt, updatedAt = updatedAt, deleted = deleted,
)

fun RecordEntry.toEntity() = RecordEntryEntity(
	id = id, typeId = typeId, recordedAt = recordedAt, values = values, note = note,
	createdAt = createdAt, updatedAt = updatedAt, deleted = deleted,
)
