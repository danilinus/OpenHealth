package com.example.openhealth.domain

/**
 * Показ единиц. В данных единицы хранятся кириллицей («ммоль/л») на любом языке интерфейса — так записи одинаковы на всех
 * устройствах профиля. В нерусском интерфейсе они показываются международными обозначениями («mmol/L»).
 */
object UnitText {
	private val WORDS = mapOf(
		"кг" to "kg", "г" to "g", "мг" to "mg", "мкг" to "µg", "нг" to "ng", "пг" to "pg",
		"л" to "L", "дл" to "dL", "мл" to "mL", "мкл" to "µL", "фл" to "fL",
		"моль" to "mol", "ммоль" to "mmol", "мкмоль" to "µmol", "нмоль" to "nmol", "пмоль" to "pmol",
		"Ед" to "U", "мЕд" to "mU", "мкЕд" to "µU", "кЕд" to "kU", "МЕ" to "IU", "мОсм" to "mOsm",
		"м" to "m", "см" to "cm", "мм" to "mm", "км" to "km", "ккал" to "kcal", "кПа" to "kPa",
		"с" to "s", "мин" to "min", "ч" to "h", "сут" to "24h",
		"копий" to "copies", "кл" to "cells", "млн" to "10⁶", "тыс" to "10³",
	)
	private val WORD = Regex("[а-яА-ЯёЁ]+")

	/** Единица [unit] латиницей; без известного перевода (своя единица пользователя) — как есть. */
	fun latin(unit: String): String {
		val text = unit.replace("мм рт. ст.", "mmHg").replace("1,73", "1.73")
		var known = true
		val result = WORD.replace(text) { match -> WORDS[match.value] ?: match.value.also { known = false } }
		return if (known) result else unit
	}

	/** Единица для показа на языке интерфейса. */
	fun display(unit: String, russian: Boolean = UiLanguage.isRussian): String = if (russian) unit else latin(unit)

	/** Обратно к виду, который хранится: [text] совпал с показом одной из [known] — берётся она, иначе текст как есть. */
	fun stored(text: String, known: List<String>, russian: Boolean = UiLanguage.isRussian): String =
		if (russian) text else known.firstOrNull { latin(it) == text.trim() } ?: text
}
