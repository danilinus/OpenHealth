package com.example.openhealth.domain

import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime

/** Форма препарата: на расчёты не влияет, нужна для подписи и значка. */
enum class MedicationForm { TABLET, CAPSULE, DROP, INJECTION, SYRUP, POWDER, OTHER }

/** Как график распределяет приёмы по дням. См. [ScheduleCalculator]. */
enum class PeriodType { DAILY, EVERY_N_DAYS, WEEKDAYS, CYCLE }

enum class DoseStatus { TAKEN, SKIPPED, MISSED }

enum class FieldKind { NUMBER, TEXT, BOOLEAN, SCALE }

/** Встроенные виды записей; у пользовательских видов `builtinKey` равен null. */
enum class BuiltinRecordType { WEIGHT, BLOOD_PRESSURE, PULSE, MOOD, EXERCISE }

/** Где живёт профиль. REMOTE пока не реализован, зарезервирован под синхронизацию. */
enum class StorageMode { LOCAL, REMOTE }

/**
 * Препарат. [stockAmount] — остаток в единицах [stockUnit]; `null` — остаток не ведётся.
 * Для всех полей-величин используется [BigDecimal], сравнения только через `compareTo`.
 */
data class Medication(
	val id: String,
	val name: String,
	val form: MedicationForm = MedicationForm.TABLET,
	val strength: String = "",
	val unit: String = "",
	val note: String = "",
	val stockAmount: BigDecimal? = null,
	val stockUnit: String = "",
	val lowStockThreshold: BigDecimal? = null,
	val lowStockNotify: Boolean = false,
	val createdAt: Long = 0,
	val updatedAt: Long = 0,
	val deleted: Boolean = false,
)

/**
 * Назначенный график приёма. Параметры периода заполняются только для своего [periodType]:
 * [periodN] — для EVERY_N_DAYS, [weekdayMask] — для WEEKDAYS, [takeDays]/[pauseDays] — для CYCLE.
 * Проверяется при создании, поэтому некорректный график не существует.
 */
data class Schedule(
	val id: String,
	val medicationId: String,
	val dosage: BigDecimal,
	val dosageUnit: String = "",
	val times: List<LocalTime>,
	val periodType: PeriodType,
	val periodN: Int? = null,
	/** Биты дней недели: бит 0 — понедельник, бит 6 — воскресенье (см. [ScheduleCalculator.weekdayMask]). */
	val weekdayMask: Int? = null,
	val takeDays: Int? = null,
	val pauseDays: Int? = null,
	val startDate: LocalDate,
	/** `null` — бессрочно. Включительно. */
	val endDate: LocalDate? = null,
	val remindersEnabled: Boolean = true,
	val note: String = "",
	val createdAt: Long = 0,
	val updatedAt: Long = 0,
	val deleted: Boolean = false,
) {
	init {
		require(endDate == null || !endDate.isBefore(startDate)) { "Конец графика раньше его начала" }
		when (periodType) {
			PeriodType.DAILY -> Unit
			PeriodType.EVERY_N_DAYS -> require((periodN ?: 0) >= 1) { "Для EVERY_N_DAYS нужен periodN >= 1" }
			PeriodType.WEEKDAYS -> require((weekdayMask ?: 0) in 1..0x7F) { "Для WEEKDAYS нужна непустая маска дней" }
			PeriodType.CYCLE -> require((takeDays ?: 0) >= 1 && (pauseDays ?: -1) >= 0) {
				"Для CYCLE нужны takeDays >= 1 и pauseDays >= 0"
			}
		}
	}
}

/**
 * Факт приёма или пропуска. [plannedAt] — запланированный момент (null для ручной записи без графика),
 * [takenAt] — момент фактической отметки. Оба в epoch millis.
 */
data class DoseEvent(
	val id: String,
	val medicationId: String,
	val scheduleId: String? = null,
	val plannedAt: Long? = null,
	val takenAt: Long,
	val status: DoseStatus = DoseStatus.TAKEN,
	val dosage: BigDecimal? = null,
	val note: String = "",
	val createdAt: Long = 0,
	val updatedAt: Long = 0,
	val deleted: Boolean = false,
)

/** Поле вида записи. [min]/[max] — границы для NUMBER и SCALE; [required] — поле нельзя оставить пустым. */
data class RecordField(
	val key: String,
	val label: String,
	val kind: FieldKind,
	val unit: String? = null,
	val min: BigDecimal? = null,
	val max: BigDecimal? = null,
	val required: Boolean = false,
)

/** Вид записи (дневника): набор полей. Встроенные виды создаёт [BuiltinRecordTypes]. */
data class RecordType(
	val id: String,
	val name: String,
	val builtinKey: BuiltinRecordType? = null,
	val iconKey: String = "",
	val fields: List<RecordField>,
	val sortOrder: Int = 0,
	val createdAt: Long = 0,
	val updatedAt: Long = 0,
	val deleted: Boolean = false,
)

/**
 * Одна запись вида. [values] — `fieldKey -> значение` в текстовом виде: числа записаны как [BigDecimal.toPlainString],
 * логические — `"true"`/`"false"`. Проверяется [RecordValidation].
 */
data class RecordEntry(
	val id: String,
	val typeId: String,
	val recordedAt: Long,
	val values: Map<String, String> = emptyMap(),
	val note: String = "",
	val createdAt: Long = 0,
	val updatedAt: Long = 0,
	val deleted: Boolean = false,
)

/** Профиль: отдельная база данных со своим списком препаратов, графиков и записей. */
data class Profile(
	val id: String,
	val name: String,
	val storageMode: StorageMode = StorageMode.LOCAL,
	val serverUrl: String? = null,
	val createdAt: Long = 0,
	val updatedAt: Long = 0,
	val deleted: Boolean = false,
)
