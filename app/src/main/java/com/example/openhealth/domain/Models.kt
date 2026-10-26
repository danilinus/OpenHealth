package com.example.openhealth.domain

import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime

/** Форма препарата: от неё зависит базовая иконка, если картинка не задана. На расчёты не влияет. */
enum class MedicationForm {
	TABLET, CAPSULE, DROP, INJECTION, SYRUP, POWDER, OINTMENT, SPRAY, INHALER, PATCH,
	CREAM, GEL, SERUM, LOZENGE, SUPPOSITORY, OTHER,
}

/**
 * Единица приёма и остатка. Список расширяемый: новая единица — новая константа, сохранённое имя остаётся прежним.
 * Подписи — в строках UI.
 */
enum class DoseUnit {
	PIECE, TABLET, CAPSULE, ML, DROP, DOSE, AMPOULE, SACHET, PUFF, IU, MG, G, MCG, ML_SOLUTION, APPLICATION, OTHER,
}

/** Как график распределяет приёмы по дням. См. [ScheduleCalculator]. */
enum class PeriodType { DAILY, EVERY_N_DAYS, WEEKDAYS, CYCLE }

/** Заметка-шаблон о времени приёма; свой текст хранится отдельно в [Schedule.note]. */
enum class TimingNote {
	BEFORE_SLEEP, AFTER_MEAL, BEFORE_MEAL, DURING_MEAL, FASTING, MORNING, EVENING, AS_NEEDED, BY_TIME, OTHER,
}

/**
 * PLANNED — приём отредактирован заранее, но ещё не отмечен. SNOOZED — «отложен» до [DoseEvent.snoozedUntil].
 * Оба считаются ожидающими. TAKEN, SKIPPED, MISSED — итоговые.
 */
enum class DoseStatus { TAKEN, SKIPPED, MISSED, PLANNED, SNOOZED }

enum class FieldKind { NUMBER, TEXT, BOOLEAN, SCALE }

/** Встроенные виды записей (шаблоны); у пользовательских видов `builtinKey` равен null. */
enum class BuiltinRecordType { WEIGHT, BLOOD_PRESSURE, PULSE, MOOD, EXERCISE, MEDICATION_INTAKE, TEMPERATURE, GLUCOSE, SATURATION }

/** Вкладки профиля, которые можно показывать внизу. Порядок задаёт пользователь. */
enum class ProfileTab { TODAY, MEDICATIONS, SCHEDULES, RECORDS, LABS, SUMMARY }

/** Где живёт профиль. REMOTE пока не реализован, зарезервирован под синхронизацию. */
enum class StorageMode { LOCAL, REMOTE }

/**
 * Препарат. [stockAmount] — остаток в единицах [stockUnit]; `null` — остаток не ведётся.
 * Остаток важен только при [lowStockNotify] = true: UI не заполняет его, если уведомление выключено.
 * [expiryDate] — срок годности, `null` — не указан. [imagePath] — картинка, `null` — иконка по [form].
 * Для величин используется [BigDecimal], сравнения только через `compareTo`.
 */
data class Medication(
	val id: String,
	val name: String,
	val form: MedicationForm = MedicationForm.TABLET,
	val strength: String = "",
	val unit: DoseUnit = DoseUnit.TABLET,
	val note: String = "",
	val stockAmount: BigDecimal? = null,
	val stockUnit: DoseUnit = DoseUnit.TABLET,
	val lowStockThreshold: BigDecimal? = null,
	val lowStockNotify: Boolean = false,
	val expiryDate: LocalDate? = null,
	val imagePath: String? = null,
	val createdAt: Long = 0,
	val updatedAt: Long = 0,
	val deleted: Boolean = false,
)

/**
 * Назначенный график приёма. У одного препарата графиков может быть сколько угодно.
 * Параметры периода заполняются только для своего [periodType]:
 * [periodN] — для EVERY_N_DAYS, [weekdayMask] — для WEEKDAYS, [takeDays]/[pauseDays] — для CYCLE.
 * Проверяется при создании, поэтому некорректный график не существует.
 */
data class Schedule(
	val id: String,
	val medicationId: String,
	val dosage: BigDecimal,
	val dosageUnit: DoseUnit = DoseUnit.TABLET,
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
	val timingNote: TimingNote = TimingNote.BY_TIME,
	/** Свой текст: нужен при [TimingNote.OTHER], но можно добавить и к любому шаблону. */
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
	/** Для SNOOZED: момент, на который приём отложен (epoch millis). Отображается вместо плановых. */
	val snoozedUntil: Long? = null,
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

/**
 * Напоминание о записи вида: каждые [intervalDays] дней в [time]. Отсчёт идёт от последней записи вида
 * или от момента активации (см. [RecordReminders]).
 */
data class RecordReminder(
	val enabled: Boolean = false,
	val intervalDays: Int = 1,
	val time: LocalTime = LocalTime.of(9, 0),
) {
	init {
		require(intervalDays >= 1) { "Интервал напоминания — не меньше одного дня" }
	}
}

/**
 * Вид записи (дневника): набор полей. Встроенные виды создаются из шаблона при активации
 * ([BuiltinRecordTypes.instantiate]); неактивные виды хранятся, но не показываются. [activatedAt] — момент активации.
 */
data class RecordType(
	val id: String,
	val name: String,
	val builtinKey: BuiltinRecordType? = null,
	val iconKey: String = "",
	val fields: List<RecordField>,
	val sortOrder: Int = 0,
	val active: Boolean = false,
	val activatedAt: Long? = null,
	val reminder: RecordReminder = RecordReminder(),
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

/**
 * Профиль: отдельная база данных со своим списком препаратов, графиков и записей.
 * [avatarPath] — файл картинки в filesDir, `null` — инициалы на цветной основе. [lastOpenedAt] — `null`, если ещё не открывали.
 */
data class Profile(
	val id: String,
	val name: String,
	val storageMode: StorageMode = StorageMode.LOCAL,
	val serverUrl: String? = null,
	val avatarPath: String? = null,
	val lastOpenedAt: Long? = null,
	val createdAt: Long = 0,
	val updatedAt: Long = 0,
	val deleted: Boolean = false,
)
