package com.example.openhealth.domain

import java.math.BigDecimal

/**
 * Встроенные референсы — нижний уровень ([ReferenceRules]): общие ориентиры для взрослых. Где общей нормы нет (вес,
 * состав тела — у каждого свои), граница не задана (`null`), её задаёт пользователь. Нормы анализов зависят от
 * лаборатории, пола и возраста: границы из бланка, введённые в значение анализа, всегда главнее этих.
 *
 * Позже эти данные будут подтягиваться с сервера; пока — только встроенные.
 */
object BuiltinReferences {
	val book: ReferenceBook by lazy {
		ReferenceBook(
			measurements = mapOf(
				ReferenceKeys.builtin(BuiltinRecordType.BLOOD_PRESSURE, "systolic") to range("90", "129"),
				ReferenceKeys.builtin(BuiltinRecordType.BLOOD_PRESSURE, "diastolic") to range("60", "84"),
				ReferenceKeys.builtin(BuiltinRecordType.BLOOD_PRESSURE, "pulse") to range("60", "100"),
				ReferenceKeys.builtin(BuiltinRecordType.PULSE, "pulse") to range("60", "100"),
				ReferenceKeys.builtin(BuiltinRecordType.TEMPERATURE, "temperature") to range("36.0", "37.0"),
				ReferenceKeys.builtin(BuiltinRecordType.GLUCOSE, "glucose") to range("3.9", "5.5"),
				ReferenceKeys.builtin(BuiltinRecordType.SATURATION, "saturation") to range("95", "100"),
				ReferenceKeys.builtin(BuiltinRecordType.RESPIRATORY_RATE, "respiratoryRate") to range("12", "20"),
				ReferenceKeys.builtin(BuiltinRecordType.SLEEP, "sleepMin") to range("420", "540"),
				ReferenceKeys.builtin(BuiltinRecordType.STEPS, "steps") to range("8000", null),
			),
			labs = listOf(
				lab("Гемоглобин", "г/л", "120", "160"),
				lab("Эритроциты", "×10¹²/л", "3.8", "5.5"),
				lab("Лейкоциты", "×10⁹/л", "4.0", "9.0"),
				lab("Тромбоциты", "×10⁹/л", "150", "400"),
				lab("Гематокрит", "%", "35", "49"),
				lab("СОЭ", "мм/ч", "2", "15"),
				lab("Глюкоза", "ммоль/л", "3.9", "5.5"),
				lab("Гликированный гемоглобин (HbA1c)", "%", "4.0", "6.0"),
				lab("Холестерин общий", "ммоль/л", null, "5.2"),
				lab("ЛПНП", "ммоль/л", null, "3.0"),
				lab("ЛПВП", "ммоль/л", "1.0", null),
				lab("Триглицериды", "ммоль/л", null, "1.7"),
				lab("АЛТ", "Ед/л", null, "41"),
				lab("АСТ", "Ед/л", null, "40"),
				lab("Билирубин общий", "мкмоль/л", "3.4", "20.5"),
				lab("Креатинин", "мкмоль/л", "62", "115"),
				lab("Мочевина", "ммоль/л", "2.5", "8.3"),
				lab("Мочевая кислота", "мкмоль/л", "200", "420"),
				lab("Общий белок", "г/л", "64", "83"),
				lab("С-реактивный белок", "мг/л", null, "5"),
				lab("Железо", "мкмоль/л", "9", "30"),
				lab("Ферритин", "нг/мл", "20", "250"),
				lab("Калий", "ммоль/л", "3.5", "5.1"),
				lab("Натрий", "ммоль/л", "136", "145"),
				lab("ТТГ", "мЕд/л", "0.4", "4.0"),
				lab("Т4 свободный", "пмоль/л", "9", "19"),
				lab("Витамин D (25-OH)", "нг/мл", "30", "100"),
				lab("Витамин B12", "пг/мл", "190", "900"),
			),
		)
	}

	private fun range(min: String?, max: String?) = ReferenceRange(min?.let(::BigDecimal), max?.let(::BigDecimal))

	private fun lab(name: String, unit: String, min: String?, max: String?) = LabReference(name, unit, range(min, max))
}
