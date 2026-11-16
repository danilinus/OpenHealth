package com.example.openhealth.domain

import java.math.BigDecimal

/** Шаблон встроенного вида: готовые поля, из которых создаётся вид при активации. */
data class RecordTemplate(
	val key: BuiltinRecordType,
	val name: String,
	val iconKey: String,
	val sortOrder: Int,
	val fields: List<RecordField>,
)

/** Каталог встроенных шаблонов видов записей. По умолчанию все они неактивны. */
object BuiltinRecordTypes {
	/**
	 * Названия видов и полей — русские: они сохраняются в базе профиля как данные по умолчанию.
	 */
	val templates: List<RecordTemplate> = listOf(
		RecordTemplate(
			BuiltinRecordType.WEIGHT, "Вес", "weight", 0,
			listOf(field("weight", "Вес", FieldKind.NUMBER, "кг", 1, 500, required = true)),
		),
		RecordTemplate(
			BuiltinRecordType.BLOOD_PRESSURE, "Давление", "blood_pressure", 1,
			listOf(
				field("systolic", "Систолическое", FieldKind.NUMBER, "мм рт. ст.", 40, 300, required = true),
				field("diastolic", "Диастолическое", FieldKind.NUMBER, "мм рт. ст.", 20, 200, required = true),
				field("pulse", "Пульс", FieldKind.NUMBER, "уд/мин", 20, 250),
			),
		),
		RecordTemplate(
			BuiltinRecordType.PULSE, "Пульс", "pulse", 2,
			listOf(field("pulse", "Пульс", FieldKind.NUMBER, "уд/мин", 20, 250, required = true)),
		),
		RecordTemplate(
			BuiltinRecordType.MOOD, "Настроение", "mood", 3,
			listOf(
				field("score", "Оценка", FieldKind.SCALE, null, 1, 5, required = true),
				field("note", "Заметка", FieldKind.TEXT),
			),
		),
		RecordTemplate(
			BuiltinRecordType.EXERCISE, "Упражнения", "exercise", 4,
			listOf(
				field("name", "Упражнение", FieldKind.TEXT, required = true),
				field("durationMin", "Длительность", FieldKind.NUMBER, "мин", 1, 1440),
			),
		),
		RecordTemplate(
			BuiltinRecordType.MEDICATION_INTAKE, "Приём лекарства", "medication", 5,
			listOf(
				field("medication", "Препарат", FieldKind.TEXT, required = true),
				field("dosage", "Доза", FieldKind.NUMBER, null, 0, 10000),
			),
		),
		// Измерения, которые не включены в новом профиле: добавляются через «Добавить → Измерение»
		RecordTemplate(
			BuiltinRecordType.TEMPERATURE, "Температура", "temperature", 6,
			listOf(field("temperature", "Температура", FieldKind.NUMBER, "°C", 30, 45, required = true)),
		),
		RecordTemplate(
			BuiltinRecordType.GLUCOSE, "Сахар в крови", "glucose", 7,
			listOf(field("glucose", "Глюкоза", FieldKind.NUMBER, "ммоль/л", 1, 40, required = true)),
		),
		RecordTemplate(
			BuiltinRecordType.SATURATION, "Сатурация", "saturation", 8,
			listOf(field("saturation", "SpO₂", FieldKind.NUMBER, "%", 50, 100, required = true)),
		),
		// Шаги и сон приходят из Health Connect (часы, браслеты), вручную их вносят редко
		RecordTemplate(
			BuiltinRecordType.STEPS, "Шаги", "steps", 9,
			listOf(field("steps", "Шаги", FieldKind.NUMBER, "шагов", 0, 200000, required = true)),
		),
		RecordTemplate(
			BuiltinRecordType.SLEEP, "Сон", "sleep", 10,
			listOf(field("sleepMin", "Длительность", FieldKind.NUMBER, "мин", 0, 1440, required = true)),
		),
		// Состав тела и прочее из Health Connect (умные весы, часы)
		RecordTemplate(
			BuiltinRecordType.BODY_FAT, "Процент жира", "body_fat", 11,
			listOf(field("bodyFat", "Жир", FieldKind.NUMBER, "%", 1, 80, required = true)),
		),
		RecordTemplate(
			BuiltinRecordType.BONE_MASS, "Костная масса", "bone_mass", 12,
			listOf(field("boneMass", "Костная масса", FieldKind.NUMBER, "кг", 0, 30, required = true)),
		),
		RecordTemplate(
			BuiltinRecordType.LEAN_MASS, "Мышечная масса", "lean_mass", 13,
			listOf(field("leanMass", "Масса без жира", FieldKind.NUMBER, "кг", 1, 300, required = true)),
		),
		RecordTemplate(
			BuiltinRecordType.BODY_WATER, "Вода в теле", "body_water", 14,
			listOf(field("bodyWater", "Вода", FieldKind.NUMBER, "кг", 1, 200, required = true)),
		),
		RecordTemplate(
			BuiltinRecordType.BASAL_METABOLISM, "Основной обмен", "basal_metabolism", 15,
			listOf(field("bmr", "Основной обмен", FieldKind.NUMBER, "ккал/сут", 100, 10000, required = true)),
		),
		RecordTemplate(
			BuiltinRecordType.HEIGHT, "Рост", "height", 16,
			listOf(field("height", "Рост", FieldKind.NUMBER, "см", 30, 260, required = true)),
		),
		RecordTemplate(
			BuiltinRecordType.RESPIRATORY_RATE, "Частота дыхания", "respiratory_rate", 17,
			listOf(field("respiratoryRate", "Дыхание", FieldKind.NUMBER, "в мин", 1, 100, required = true)),
		),
		RecordTemplate(
			BuiltinRecordType.VO2_MAX, "VO₂ max", "vo2_max", 18,
			listOf(field("vo2Max", "VO₂ max", FieldKind.NUMBER, "мл/кг/мин", 5, 100, required = true)),
		),
		RecordTemplate(
			BuiltinRecordType.ACTIVE_CALORIES, "Активные калории", "active_calories", 19,
			listOf(field("activeKcal", "Активные калории", FieldKind.NUMBER, "ккал", 0, 20000, required = true)),
		),
		RecordTemplate(
			BuiltinRecordType.DISTANCE, "Дистанция", "distance", 20,
			listOf(field("distanceKm", "Дистанция", FieldKind.NUMBER, "км", 0, 500, required = true)),
		),
	)

	/** Виды, которые включены в новом профиле сразу. */
	private val defaultKeys = setOf(
		BuiltinRecordType.WEIGHT, BuiltinRecordType.BLOOD_PRESSURE, BuiltinRecordType.PULSE, BuiltinRecordType.MOOD, BuiltinRecordType.EXERCISE,
	)

	/**
	 * Виды, включённые по умолчанию в новом профиле: вес, давление, пульс, настроение, упражнения. «Приём лекарства»
	 * дублирует отметки приёма и оставлен только для старых данных; температура, сахар и сатурация добавляются по желанию.
	 */
	val defaults: List<RecordTemplate> get() = templates.filter { it.key in defaultKeys }

	/** Вид записи, созданный из шаблона [template] и сразу активный. [id] — новый UUID, [now] — момент активации. */
	fun instantiate(template: RecordTemplate, id: String, now: Long): RecordType = RecordType(
		id = id,
		name = template.name,
		builtinKey = template.key,
		iconKey = template.iconKey,
		fields = template.fields,
		sortOrder = template.sortOrder,
		active = true,
		activatedAt = now,
		createdAt = now,
		updatedAt = now,
	)

	/** Шаблон по ключу встроенного вида. */
	fun template(key: BuiltinRecordType): RecordTemplate = templates.first { it.key == key }

	private fun field(key: String, label: String, kind: FieldKind, unit: String? = null, min: Int? = null, max: Int? = null, required: Boolean = false) =
		RecordField(key, label, kind, unit, min?.let { BigDecimal(it) }, max?.let { BigDecimal(it) }, required)
}
