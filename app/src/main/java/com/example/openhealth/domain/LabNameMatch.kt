package com.example.openhealth.domain

/**
 * Сопоставление названия из бланка с параметром справочника. Бланки пишут по-разному: «Лимфоциты (LYMPH)»,
 * «Нейтрофильные гранулоциты (NEUT %)», «СОЭ (метод …), венозная кровь». Кандидаты собираются из названия целиком, без
 * скобок, из сокращений в скобках, до запятой и из вариантов показателя («Лимфоциты» → «Лимфоциты, %» и «…, абс.»);
 * выбирается тот, чья единица подходит к единице бланка и чей материал совпадает. Если точного написания нет — сравнение
 * по словам ([byWords]): без порядка слов, знаков, окончаний и с сокращениями («Нейтрофилы сегмент. абс.»).
 */
object LabNameMatch {
	/** Все параметры, на которые указывает название [name], в порядке уверенности. */
	fun candidates(name: String, catalog: ReferenceCatalog): List<CatalogLab> {
		val bare = name.replace(Regex("\\(.*?\\)|\\[.*?]"), " ").trim().replace(Regex("\\s+"), " ")
		val inParens = Regex("\\((.*?)\\)").findAll(name).map { it.groupValues[1].trim() }.filter { it.isNotEmpty() }.toList()
		val head = name.split('(', ',').first().trim()
		val direct = (listOf(name, bare) + inParens + head).filter { it.isNotEmpty() }.mapNotNull { catalog.find(it) }
		// «Моноциты%» с единицей ×10⁹/л (опечатка бланка) — тоже к вариантам «Моноцитов»
		val variants = listOf(bare, head, bare.trimEnd('%', '#', ' ', ',')).filter { it.isNotEmpty() }.distinct().flatMap { catalog.variants(it) }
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
		fun fits(lab: CatalogLab) = !other || lab.specimen == specimen
		// Для крови и без материала — сначала параметры крови: «Глюкоза» — не «Глюкоза (моча)»
		fun foreign(lab: CatalogLab) = if (!other && lab.specimen != LabSpecimen.UNKNOWN && !lab.specimen.isBlood) 1 else 0
		// При равной единице — точное написание из бланка: «Лейкоциты (по Нечипоренко)», а не вариант «Лейкоциты (тест-полоска)»
		val exact = names.mapNotNull { catalog.find(it)?.code }.toSet()
		// Параметр тест-полоски — только если о ней сказано: «Эритроциты (кол)» — не «Эритроциты (тест-полоска)»
		fun strip(lab: CatalogLab) = if ("полоск" in lab.name("ru") && names.none { "полоск" in it }) 1 else 0
		fun best(pool: List<CatalogLab>) = pool.minWithOrNull(compareBy({ foreign(it) }, { unitFit(it, unit) }, { if (it.code in exact) 0 else 1 }, { strip(it) }))
			?.takeIf { text || unitFit(it, unit) < 2 }
		return best(names.flatMap { candidates(it, catalog) }.distinctBy { it.code }.filter(::fits))
			?: best(names.flatMap { byWords(it, catalog) }.distinctBy { it.code }.filter(::fits))
	}

	/**
	 * Параметры, чьё название или сокращение состоит из тех же слов, что и [name] (целиком, без скобок или до запятой):
	 * порядок слов, регистр, знаки («***», «–», запятые, скобки) и окончания («эпителия» — «эпителий») не важны, слово
	 * с точкой — сокращение («сегмент.», «абс.»), слова материала («в моче», «крови») и предлоги необязательны.
	 * «Цилиндры гиалиновые» — «Гиалиновые цилиндры в моче», «Нейтрофилы палочк. абс.» — «Палочкоядерные нейтрофилы, абс.».
	 */
	fun byWords(name: String, catalog: ReferenceCatalog): List<CatalogLab> {
		val bare = name.replace(Regex("\\(.*?\\)|\\[.*?]"), " ")
		val head = name.split(',').first()
		val queries = listOf(name, bare, head).map(::words).filter { it.isNotEmpty() }.distinct()
		if (queries.isEmpty()) return emptyList()
		return termWords(catalog).filter { (_, terms) -> terms.any { t -> queries.any { q -> sameWords(q, t) } } }.map { it.first }
	}

	/** Слова написаний каждого параметра: считаются один раз на справочник, а не на каждую строку бланка. */
	@Volatile private var cache: Pair<ReferenceCatalog, List<Pair<CatalogLab, List<List<Word>>>>>? = null

	private fun termWords(catalog: ReferenceCatalog): List<Pair<CatalogLab, List<List<Word>>>> {
		cache?.let { (c, words) -> if (c === catalog) return words }
		val words = catalog.labs.map { lab -> lab to (lab.terms + lab.code).map(::words).filter { it.isNotEmpty() } }
		cache = catalog to words
		return words
	}

	/** Слово названия: [text] без точки и признак сокращения (была точка). */
	private data class Word(val text: String, val short: Boolean)

	private val FILLER = setOf(
		"в", "во", "на", "по", "и", "с", "со", "к", "of", "in", "the",
		"моча", "мочи", "моче", "мочу", "кровь", "крови", "сыворотка", "сыворотки", "сыворотке", "плазма", "плазмы", "плазме",
		"мазок", "мазка", "мазке", "кал", "кала", "кале", "urine", "blood", "serum", "plasma",
	)

	private fun words(text: String): List<Word> =
		ReferenceCatalog.normalize(text).split(Regex("[^\\p{L}\\p{N}%#.]+"))
			.flatMap { part -> part.split(Regex("(?<=\\.)(?=\\p{L})")) }
			.map { Word(it.trim('.'), it.endsWith('.')) }
			.filter { w -> w.text.isNotEmpty() && w.text !in FILLER && (w.text.length > 1 || w.text.any { it.isDigit() }) }

	/** Каждое слово бланка нашлось в написании и каждое слово написания — в бланке. */
	private fun sameWords(query: List<Word>, term: List<Word>): Boolean =
		query.all { q -> term.any { t -> same(q, t) } } && term.all { t -> query.any { q -> same(q, t) } }

	private fun same(a: Word, b: Word): Boolean {
		if (a.text == b.text) return true
		// Сокращение с точкой: «сегмент.» — «сегментоядерные», «средн.» — «среднее»
		if (a.short && a.text.length >= 3 && b.text.startsWith(a.text)) return true
		if (b.short && b.text.length >= 3 && a.text.startsWith(b.text)) return true
		// Другое окончание: общее начало длиной почти во всё слово («эпителия» — «эпителий», «плоского» — «плоский»)
		val shorter = minOf(a.text.length, b.text.length)
		return shorter >= 5 && a.text.commonPrefixWith(b.text).length >= maxOf(4, shorter - 2)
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
		val pool = (candidates(name, catalog) + byWords(name, catalog) + queries.flatMap { catalog.search(it, language, limit = 6) }).distinctBy { it.code }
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
