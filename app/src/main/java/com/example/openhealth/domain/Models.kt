package com.example.openhealth.domain

import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Форма препарата: от неё зависит базовая иконка, если картинка не задана. На расчёты не влияет. */
enum class MedicationForm {
	TABLET, CAPSULE, DROP, INJECTION, SYRUP, POWDER, OINTMENT, SPRAY, INHALER, PATCH,
	CREAM, GEL, SERUM, LOZENGE, SUPPOSITORY, SHAMPOO, OTHER,
}

/**
 * Единица приёма и остатка. Список расширяемый: новая единица — новая константа, сохранённое имя остаётся прежним.
 * Подписи — в строках UI.
 */
enum class DoseUnit {
	PIECE, TABLET, CAPSULE, ML, DROP, DOSE, AMPOULE, SACHET, PUFF, IU, MG, G, MCG, ML_SOLUTION, APPLICATION, OTHER,
}

/** Как график распределяет приёмы по дням. См. [ScheduleCalculator]. */
enum class PeriodType {
	DAILY, EVERY_N_DAYS, WEEKDAYS, CYCLE,

	/** Чередование: свой набор времён на каждый день цикла (1 приём, 2 приёма, пауза…), цикл повторяется. */
	ROTATION,
}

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
enum class BuiltinRecordType { WEIGHT, BLOOD_PRESSURE, PULSE, MOOD, EXERCISE, MEDICATION_INTAKE, TEMPERATURE, GLUCOSE, SATURATION, STEPS, SLEEP,
	BODY_FAT, BONE_MASS, LEAN_MASS, BODY_WATER, BASAL_METABOLISM, HEIGHT, RESPIRATORY_RATE, VO2_MAX, ACTIVE_CALORIES, DISTANCE }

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
	/** Уведомить, когда остатка хватает не больше чем на столько дней (по графикам); `null` — по числу дней не уведомлять. */
	val lowStockDays: Int? = null,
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
	/**
	 * Для [PeriodType.ROTATION]: времена приёма по дням цикла от [startDate]; пустой день — пауза. [times] при этом —
	 * объединение всех времён.
	 */
	val rotation: List<List<LocalTime>> = emptyList(),
	/**
	 * Для [PeriodType.CYCLE]: приём длится, пока не принято столько (в единицах дозировки), а не [takeDays] дней; [takeDays]
	 * тогда лишь оценка по плану. Две таблетки в один день сокращают курс на день.
	 */
	val takeAmount: BigDecimal? = null,
	/** Не хранится, а считается при чтении: фактические отрезки приёма курса по количеству ([ScheduleCalculator.resolveCourse]). */
	val takePhases: List<ClosedRange<LocalDate>>? = null,
	/**
	 * Момент «Завершить» (локальное время); `null` — график действует. Завершённый график лежит в архиве: приёмов с этого
	 * момента нет, а прошлые приёмы и отметки остаются в истории.
	 */
	val finishedAt: LocalDateTime? = null,
	/**
	 * Момент, с которого график действует (локальное время); `null` — с [startDate]. У графика, созданного взамен завершённого
	 * ([finishedAt] прежнего), это момент завершения: приёмов раньше него нет, они остались за прежним графиком.
	 * Период (чередование, цикл) по-прежнему считается от [startDate].
	 */
	val startFrom: LocalDateTime? = null,
	/**
	 * Периоды, когда график был в архиве и вернулся в работу: приёмов в них нет и не должно быть ([from] включительно,
	 * [SchedulePause.until] нет). В сводке эти дни пусты, как дни вне графика, а не «?».
	 */
	val pauses: List<SchedulePause> = emptyList(),
	val createdAt: Long = 0,
	val updatedAt: Long = 0,
	val deleted: Boolean = false,
) {
	/** График завершён и лежит в архиве. */
	val finished: Boolean get() = finishedAt != null

	/**
	 * График, возвращённый из архива в момент [at]: завершение снято, а время в архиве записано паузой — приёмов в нём нет.
	 * Возврат в ту же минуту (отмена «Завершить») паузы не оставляет.
	 */
	fun resumedAt(at: LocalDateTime): Schedule {
		val from = finishedAt
		return copy(finishedAt = null, pauses = if (from != null && at.isAfter(from)) pauses + SchedulePause(from, at) else pauses)
	}

	/** День, с которого график реально действует: [startFrom], если он позже [startDate]. */
	val effectiveStart: LocalDate get() = startFrom?.toLocalDate()?.takeIf { it.isAfter(startDate) } ?: startDate

	/**
	 * Совпадают ли настройки двух графиков (препарат, доза, время, период, даты, напоминания, заметки). Количества
	 * сравниваются по значению (`1.0` и `1` — одно и то же); служебные поля (метки времени, архив, курс) не учитываются.
	 */
	fun sameSettings(other: Schedule): Boolean =
		medicationId == other.medicationId && dosage.compareTo(other.dosage) == 0 && dosageUnit == other.dosageUnit &&
			times == other.times && periodType == other.periodType && periodN == other.periodN && weekdayMask == other.weekdayMask &&
			takeDays == other.takeDays && pauseDays == other.pauseDays && startDate == other.startDate && endDate == other.endDate &&
			remindersEnabled == other.remindersEnabled && timingNote == other.timingNote && note == other.note && rotation == other.rotation &&
			(takeAmount == null && other.takeAmount == null || takeAmount != null && other.takeAmount != null && takeAmount.compareTo(other.takeAmount) == 0)

	init {
		require(takeAmount == null || takeAmount.signum() > 0) { "Количество приёмов курса должно быть больше нуля" }
		require(endDate == null || !endDate.isBefore(startDate)) { "Конец графика раньше его начала" }
		when (periodType) {
			PeriodType.DAILY -> Unit
			PeriodType.EVERY_N_DAYS -> require((periodN ?: 0) >= 1) { "Для EVERY_N_DAYS нужен periodN >= 1" }
			PeriodType.WEEKDAYS -> require((weekdayMask ?: 0) in 1..0x7F) { "Для WEEKDAYS нужна непустая маска дней" }
			PeriodType.CYCLE -> require((takeDays ?: 0) >= 1 && (pauseDays ?: -1) >= 0) {
				"Для CYCLE нужны takeDays >= 1 и pauseDays >= 0"
			}
			PeriodType.ROTATION -> require(rotation.any { it.isNotEmpty() }) { "Для ROTATION нужен хотя бы один день с приёмом" }
		}
	}
}

/** Период, когда график не действовал: с [from] (включительно) до [until] (не включая), локальное время. */
data class SchedulePause(val from: LocalDateTime, val until: LocalDateTime) {
	/** Попадает ли плановый [moment] в паузу. */
	operator fun contains(moment: LocalDateTime): Boolean = !moment.isBefore(from) && moment.isBefore(until)

	/** Строка вида `2026-03-01T10:00/2026-03-05T09:30` для хранения и синхронизации. */
	fun toText(): String = "$from/$until"

	companion object {
		fun parse(text: String): SchedulePause? = text.split('/').takeIf { it.size == 2 }
			?.let { (a, b) -> runCatching { SchedulePause(LocalDateTime.parse(a), LocalDateTime.parse(b)) }.getOrNull() }

		/** Список паузами из строки, где они записаны через запятую; нечитаемые части пропускаются. */
		fun parseAll(text: String): List<SchedulePause> = text.split(',').mapNotNull { if (it.isBlank()) null else parse(it.trim()) }

		fun joinAll(pauses: List<SchedulePause>): String = pauses.joinToString(",") { it.toText() }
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
 * График измерения: те же периоды, что у графика приёма ([Schedule]), но для вида записи [typeId] (вес, давление…).
 * Запланированные измерения показываются в «Дневнике», пока по ним нет записи.
 */
data class MeasurementSchedule(
	val id: String,
	val typeId: String,
	val times: List<LocalTime>,
	val periodType: PeriodType,
	val periodN: Int? = null,
	val weekdayMask: Int? = null,
	val takeDays: Int? = null,
	val pauseDays: Int? = null,
	val startDate: LocalDate,
	val endDate: LocalDate? = null,
	val remindersEnabled: Boolean = true,
	val note: String = "",
	val createdAt: Long = 0,
	val updatedAt: Long = 0,
	val deleted: Boolean = false,
) {
	/** Тот же график как [Schedule] для расчётов периодов и напоминаний: вместо препарата — вид записи. */
	fun asSchedule(): Schedule = Schedule(
		id = id, medicationId = typeId, dosage = BigDecimal.ONE, dosageUnit = DoseUnit.PIECE, times = times,
		periodType = periodType, periodN = periodN, weekdayMask = weekdayMask, takeDays = takeDays, pauseDays = pauseDays,
		startDate = startDate, endDate = endDate, remindersEnabled = remindersEnabled, note = note,
		createdAt = createdAt, updatedAt = updatedAt, deleted = deleted,
	)
}

/**
 * Цвета интерфейса профиля: [APP] — как в настройках приложения, [MONET] — цвета системы (Android 12+), [CUSTOM] — схема Material 3,
 * построенная из выбранного цвета (`colorSeed`).
 */
enum class ProfileColorMode { APP, MONET, CUSTOM }

/** Пол профиля: от него зависят доступные симптомы и отслеживание цикла. */
enum class Sex { UNSPECIFIED, FEMALE, MALE }

/**
 * Чей профиль: человека (по умолчанию) или животного. Нормы из справочника берутся только для человека — у животных
 * свои нормы, их пользователь задаёт сам.
 */
enum class ProfileKind { HUMAN, ANIMAL }

/** Отметка (симптом, привычка, событие), сделанная на день [day]. [key] — ключ из каталога [Symptoms]; один симптом на день не повторяется. */
data class SymptomEntry(
	val id: String,
	val day: LocalDate,
	val key: String,
	/** Сколько раз за день: у отметок со счётчиком (кофе, интимная жизнь…); у остальных всегда 1. */
	val count: Int = 1,
	val createdAt: Long = 0,
	val updatedAt: Long = 0,
	val deleted: Boolean = false,
)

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
	val createdAt: Long = 0,
	val updatedAt: Long = 0,
	val deleted: Boolean = false,
)

/**
 * Одна запись вида. [values] — `fieldKey -> значение` в текстовом виде: числа записаны как [BigDecimal.toPlainString],
 * логические — `"true"`/`"false"`. Проверяется [RecordValidation].
 */
/** Пометка в заметке записи, пришедшей из Health Connect: по ней в списках показывается значок источника, а не текст. */
const val HEALTH_CONNECT_NOTE = "Health Connect"

data class RecordEntry(
	val id: String,
	val typeId: String,
	val recordedAt: Long,
	val values: Map<String, String> = emptyMap(),
	val note: String = "",
	val createdAt: Long = 0,
	val updatedAt: Long = 0,
	val deleted: Boolean = false,
) {
	/** Запись пришла из Health Connect. */
	val fromHealthConnect: Boolean get() = note == HEALTH_CONNECT_NOTE

	/** Заметка самого пользователя: пометка источника заметкой не считается. */
	val userNote: String get() = if (fromHealthConnect) "" else note
}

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
	val sex: Sex = Sex.UNSPECIFIED,
	val kind: ProfileKind = ProfileKind.HUMAN,
	val colorMode: ProfileColorMode = ProfileColorMode.APP,
	/** Исходный цвет схемы (ARGB) для [ProfileColorMode.CUSTOM]. */
	val colorSeed: Int? = null,
	/** Дата рождения: по ней выбираются нормы анализов для возраста; `null` — не указана (взрослый). */
	val birthDate: java.time.LocalDate? = null,
	/** Предполагаемая дата родов: пока беременность идёт, нормы — для её триместра; `null` — не беременна. */
	val pregnancyDue: java.time.LocalDate? = null,
	val createdAt: Long = 0,
	val updatedAt: Long = 0,
	val deleted: Boolean = false,
)
