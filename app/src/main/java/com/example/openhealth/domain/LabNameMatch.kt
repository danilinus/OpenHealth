package com.example.openhealth.domain

/**
 * Сопоставление названия из бланка с параметром справочника. Бланки пишут по-разному: «Лимфоциты (LYMPH)»,
 * «Нейтрофильные гранулоциты (NEUT %)», «СОЭ (метод …), венозная кровь». Кандидаты собираются из названия целиком, без
 * скобок, из сокращений в скобках, до запятой и из вариантов показателя («Лимфоциты» → «Лимфоциты, %» и «…, абс.»);
 * выбирается тот, чья единица подходит к единице бланка и чей материал совпадает.
 */
object LabNameMatch {
	/** Все параметры, на которые указывает название [name], в порядке уверенности. */
	fun candidates(name: String, catalog: ReferenceCatalog): List<CatalogLab> {
		val bare = name.replace(Regex("\\(.*?\\)|\\[.*?]"), " ").trim().replace(Regex("\\s+"), " ")
		val inParens = Regex("\\((.*?)\\)").findAll(name).map { it.groupValues[1].trim() }.filter { it.isNotEmpty() }.toList()
		val head = name.split('(', ',').first().trim()
		val direct = (listOf(name, bare) + inParens + head).filter { it.isNotEmpty() }.mapNotNull { catalog.find(it) }
		val variants = listOf(bare, head).filter { it.isNotEmpty() }.distinct().flatMap { catalog.variants(it) }
		return (direct + variants).distinctBy { it.code }
	}

	/** Насколько единица бланка [unit] подходит параметру: 0 — переводится, 1 — неизвестно, 2 — не подходит. */
	fun unitFit(lab: CatalogLab, unit: String): Int = when {
		unit.isBlank() || LabUnits.find(unit) == null || lab.unit.isBlank() || LabUnits.find(lab.unit) == null -> 1
		LabUnits.convertible(unit, lab.unit, lab) -> 0
		else -> 2
	}

	/**
	 * Параметр для строки бланка. [names] — написания по убыванию точности (с материалом и без). Значение не из крови
	 * связывается только с параметром того же материала. Числу с единицей, которая не переводится ни в один кандидат,
	 * параметр не назначается — выберет человек ([suggest]); результату словами («не обнаружено») единица не важна.
	 */
	fun pick(names: List<String>, catalog: ReferenceCatalog, specimen: LabSpecimen, unit: String, text: Boolean): CatalogLab? {
		val other = specimen != LabSpecimen.UNKNOWN && !specimen.isBlood
		val all = names.flatMap { candidates(it, catalog) }.distinctBy { it.code }
			.filter { !other || it.specimen == specimen }
		// Для крови и без материала — сначала параметры крови: «Глюкоза» — не «Глюкоза (моча)»
		fun foreign(lab: CatalogLab) = if (!other && lab.specimen != LabSpecimen.UNKNOWN && !lab.specimen.isBlood) 1 else 0
		val best = all.minWithOrNull(compareBy({ foreign(it) }, { unitFit(it, unit) })) ?: return null
		return best.takeIf { text || unitFit(it, unit) < 2 }
	}

	/**
	 * Похожие параметры для названия, которое не нашлось: кандидаты и поиск по словам названия. Сначала — того же
	 * материала и с подходящей единицей.
	 */
	fun suggest(name: String, unit: String, specimen: LabSpecimen, catalog: ReferenceCatalog, language: String = "ru", limit: Int = 5): List<CatalogLab> {
		val bare = name.replace(Regex("\\(.*?\\)|\\[.*?]"), " ").trim().replace(Regex("\\s+"), " ")
		val inParens = Regex("\\((.*?)\\)").findAll(name).map { it.groupValues[1].trim() }.toList()
		val words = bare.split(Regex("[\\s,]+")).filter { w -> w.count { it.isLetter() } >= 4 }
		// Основа слова без окончания: «Лимфоцитики» → «Лимфоцит»
		val stems = words.filter { it.length >= 7 }.map { it.dropLast(3) }
		val queries = (listOf(bare) + inParens + words + stems).filter { it.isNotBlank() }.distinct()
		val pool = (candidates(name, catalog) + queries.flatMap { catalog.search(it, language, limit = 6) }).distinctBy { it.code }
		val other = specimen != LabSpecimen.UNKNOWN && !specimen.isBlood
		fun specimenFit(lab: CatalogLab): Int = when {
			other -> if (lab.specimen == specimen) 0 else 1
			specimen.isBlood -> if (lab.specimen == LabSpecimen.UNKNOWN || lab.specimen.isBlood) 0 else 1
			else -> 0
		}
		val ownWords = ReferenceCatalog.normalize(name).split(Regex("[^\\p{L}\\p{N}%#]+")).filter { it.length >= 2 }
		// Сходство: самое длинное общее начало слов названия и слов параметра
		fun likeness(lab: CatalogLab): Int = lab.terms.maxOfOrNull { term ->
			val termWords = ReferenceCatalog.normalize(term).split(Regex("[^\\p{L}\\p{N}%#]+"))
			ownWords.maxOfOrNull { w -> termWords.maxOfOrNull { t -> w.commonPrefixWith(t).length } ?: 0 } ?: 0
		} ?: 0
		return pool.withIndex()
			.sortedWith(compareBy({ specimenFit(it.value) }, { -minOf(likeness(it.value), 6) }, { unitFit(it.value, unit) }, { it.index }))
			.map { it.value }
			.take(limit)
	}
}
