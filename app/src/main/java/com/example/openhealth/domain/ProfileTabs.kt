package com.example.openhealth.domain

/** Вкладки профиля внизу экрана: проверка набора и порядка. */
object ProfileTabs {
	/** Все вкладки в порядке по умолчанию. */
	val DEFAULT: List<ProfileTab> = ProfileTab.entries

	/** Меньше двух видимых вкладок нельзя: нижняя панель с одной вкладкой не нужна. */
	const val MIN_VISIBLE = 2

	/** Проверяет набор видимых вкладок и возвращает его без повторов, в том порядке, в каком переданы. */
	fun validate(tabs: List<ProfileTab>): List<ProfileTab> {
		val distinct = tabs.distinct()
		require(distinct.size >= MIN_VISIBLE) { "Видимых вкладок должно быть не меньше $MIN_VISIBLE" }
		return distinct
	}

	/** Строка для хранения: имена через запятую, в порядке показа. */
	fun encode(tabs: List<ProfileTab>): String = validate(tabs).joinToString(",") { it.name }

	/** Разбор сохранённой строки. Неизвестные имена пропускаются; если вкладок меньше [MIN_VISIBLE] — [DEFAULT]. */
	fun decode(raw: String?): List<ProfileTab> {
		val tabs = raw.orEmpty().split(",").mapNotNull { name -> ProfileTab.entries.firstOrNull { it.name == name } }.distinct()
		return if (tabs.size >= MIN_VISIBLE) tabs else DEFAULT
	}
}
