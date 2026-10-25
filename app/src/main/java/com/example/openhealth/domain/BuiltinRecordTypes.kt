package com.example.openhealth.domain

import java.math.BigDecimal

/** Встроенные виды записей, которые создаются в каждом новом профиле. */
object BuiltinRecordTypes {
	/**
	 * Пять встроенных видов. [newId] даёт UUID для каждого вида, [now] — время создания (epoch millis).
	 * Названия видов и полей — русские: они сохраняются в базе профиля как данные по умолчанию.
	 */
	fun create(newId: () -> String, now: Long): List<RecordType> {
		fun field(key: String, label: String, kind: FieldKind, unit: String? = null, min: Int? = null, max: Int? = null, required: Boolean = false) =
			RecordField(key, label, kind, unit, min?.let { BigDecimal(it) }, max?.let { BigDecimal(it) }, required)

		fun type(builtin: BuiltinRecordType, name: String, icon: String, sortOrder: Int, fields: List<RecordField>) =
			RecordType(newId(), name, builtin, icon, fields, sortOrder, now, now)

		return listOf(
			type(
				BuiltinRecordType.WEIGHT, "Вес", "weight", 0,
				listOf(field("weight", "Вес", FieldKind.NUMBER, "кг", 1, 500, required = true)),
			),
			type(
				BuiltinRecordType.BLOOD_PRESSURE, "Давление", "blood_pressure", 1,
				listOf(
					field("systolic", "Систолическое", FieldKind.NUMBER, "мм рт. ст.", 40, 300, required = true),
					field("diastolic", "Диастолическое", FieldKind.NUMBER, "мм рт. ст.", 20, 200, required = true),
					field("pulse", "Пульс", FieldKind.NUMBER, "уд/мин", 20, 250),
				),
			),
			type(
				BuiltinRecordType.PULSE, "Пульс", "pulse", 2,
				listOf(field("pulse", "Пульс", FieldKind.NUMBER, "уд/мин", 20, 250, required = true)),
			),
			type(
				BuiltinRecordType.MOOD, "Настроение", "mood", 3,
				listOf(
					field("score", "Оценка", FieldKind.SCALE, null, 1, 5, required = true),
					field("note", "Заметка", FieldKind.TEXT),
				),
			),
			type(
				BuiltinRecordType.EXERCISE, "Упражнения", "exercise", 4,
				listOf(
					field("name", "Упражнение", FieldKind.TEXT, required = true),
					field("durationMin", "Длительность", FieldKind.NUMBER, "мин", 1, 1440),
				),
			),
		)
	}
}
