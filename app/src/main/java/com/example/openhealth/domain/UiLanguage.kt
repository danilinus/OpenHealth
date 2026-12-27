package com.example.openhealth.domain

import java.util.Locale

/**
 * Язык интерфейса для текста, который не лежит в строках приложения: единицы, названия из справочника анализов.
 * Android ставит [Locale.getDefault] по языку, выбранному для приложения.
 */
object UiLanguage {
	val isRussian: Boolean get() = Locale.getDefault().language == "ru"

	/** Язык названий справочника анализов: в нём есть русский и английский. */
	val catalog: String get() = if (isRussian) "ru" else "en"
}
