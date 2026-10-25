package com.example.openhealth.domain

/** Вкладки профиля внизу экрана: проверка набора, порядка и хранение. */
object ProfileTabs {
	/** Все вкладки в порядке по умолчанию. */
	val DEFAULT: List<ProfileTab> = ProfileTab.entries

	/** Меньше двух видимых вкладок нельзя: нижняя панель с одной вкладкой не нужна. */
	const val MIN_VISIBLE = 2

	/** Префикс формата хранения. Строки без него — старый формат (только имена через запятую). */
	private const val FORMAT_V2 = "v2|"

	/** Проверяет набор видимых вкладок и возвращает его без повторов, в том порядке, в каком переданы. */
	fun validate(tabs: List<ProfileTab>): List<ProfileTab> {
		val distinct = tabs.distinct()
		require(distinct.size >= MIN_VISIBLE) { "Видимых вкладок должно быть не меньше $MIN_VISIBLE" }
		return distinct
	}

	/** Строка для хранения: формат v2, имена через запятую в порядке показа. Скрытые вкладки в строку не попадают. */
	fun encode(tabs: List<ProfileTab>): String = FORMAT_V2 + validate(tabs).joinToString(",") { it.name }

	/**
	 * Разбор сохранённой строки. Неизвестные имена пропускаются.
	 * - v2: порядок и набор как сохранены (пользователь мог скрыть вкладки, новые вкладки не появляются сами).
	 * - старый формат: сохранённый порядок, а вкладки, которых в строке не было (появились позже), добавляются в конец
	 *   в порядке [DEFAULT].
	 * Если видимых вкладок меньше [MIN_VISIBLE] — [DEFAULT].
	 */
	fun decode(raw: String?): List<ProfileTab> {
		if (raw.isNullOrBlank()) return DEFAULT
		val isV2 = raw.startsWith(FORMAT_V2)
		val stored = parse(if (isV2) raw.removePrefix(FORMAT_V2) else raw)
		if (stored.size < MIN_VISIBLE) return DEFAULT
		return if (isV2) stored else stored + DEFAULT.filter { it !in stored }
	}

	private fun parse(names: String): List<ProfileTab> =
		names.split(",").mapNotNull { name -> ProfileTab.entries.firstOrNull { it.name == name.trim() } }.distinct()
}
