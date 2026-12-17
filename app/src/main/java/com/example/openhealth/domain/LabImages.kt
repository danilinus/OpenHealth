package com.example.openhealth.domain

/**
 * Картинка набора по лаборатории: у нового набора без картинки она подставляется сама, как только введена лаборатория.
 * Сначала — картинка, к которой пользователь привязал эту лабораторию (список названий у картинки), затем — картинка
 * последнего набора с той же лабораторией.
 */
object LabImages {
	/** Название для сравнения: без регистра, кавычек, лишних пробелов, «ё» как «е». */
	fun normalize(name: String): String =
		name.lowercase().replace('ё', 'е').replace(Regex("[«»\"“”„']"), " ").replace(Regex("\\s+"), " ").trim()

	/**
	 * Картинка для лаборатории [laboratory]; `null` — подходящей нет. [names] — картинка → названия лабораторий,
	 * [panels] — наборы профиля, [exists] — файл картинки на месте.
	 */
	fun forLaboratory(
		laboratory: String,
		panels: List<LabPanel>,
		names: Map<String, List<String>>,
		exists: (String) -> Boolean = { true },
	): String? {
		val key = normalize(laboratory)
		if (key.isEmpty()) return null
		names.entries.firstOrNull { (path, list) -> exists(path) && list.any { normalize(it) == key } }?.let { return it.key }
		return panels.filter { !it.deleted && it.imagePath != null && normalize(it.laboratory) == key }
			.sortedWith(compareByDescending<LabPanel> { it.date }.thenByDescending { it.updatedAt })
			.firstOrNull { exists(it.imagePath!!) }?.imagePath
	}

	/** Названия из поля ввода: через запятую или с новой строки, без пустых и повторов. */
	fun parseNames(text: String): List<String> =
		text.split(',', ';', '\n').map { it.trim() }.filter { it.isNotEmpty() }.distinctBy(::normalize)
}
