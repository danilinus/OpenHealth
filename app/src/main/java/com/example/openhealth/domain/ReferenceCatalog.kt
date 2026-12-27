package com.example.openhealth.domain

import java.math.BigDecimal

/** Текст справочника на языке [language], иначе английский, русский или первый. */
private fun <T> Map<String, T>.on(language: String): T? = this[language] ?: this["en"] ?: this["ru"] ?: values.firstOrNull()

/** Норма поля измерения в справочнике: ключ — как в [ReferenceKeys.builtin]; [norms] — правила с условиями. */
data class CatalogMeasurement(val key: String, val norms: List<NormRule>) {
	fun zonesFor(context: NormContext): ReferenceZones? = Norms.pick(norms, context)?.zones
}

/**
 * Параметр анализа в справочнике. [code] — постоянный id; [names] — название по языкам (`ru`, `en`…); [aliases] — сокращения
 * и другие написания (HGB, Hb). [unit] — основная единица, в ней заданы [norms]. [molarMass] (г/моль) позволяет переводить
 * массовые единицы в молярные и обратно; [units] — особые единицы параметра: сколько основных единиц в одной такой.
 * [specimen] — материал (кровь, моча); у одного показателя в разных материалах — разные параметры справочника.
 * [norms] — нормы с условиями (пол, возраст, беременность, регион), выбирается самая точная подходящая.
 */
data class CatalogLab(
	val code: String,
	val names: Map<String, String>,
	val aliases: List<String> = emptyList(),
	val group: String? = null,
	val unit: String = "",
	val molarMass: BigDecimal? = null,
	val units: Map<String, BigDecimal> = emptyMap(),
	val norms: List<NormRule> = emptyList(),
	val specimen: LabSpecimen = LabSpecimen.UNKNOWN,
	/** Пояснение к параметру: что показывает, особенности сдачи. */
	val description: Map<String, String> = emptyMap(),
	/** Норма словами по языкам: допустимые результаты («соломенно-жёлтый», «прозрачная»). */
	val normWords: Map<String, List<String>> = emptyMap(),
) {
	/** Норма словами на языке [language] (или английская, русская); пусто — нормы словами нет. */
	fun words(language: String = UiLanguage.catalog): List<String> = normWords.on(language).orEmpty()

	/** Норма словами на том языке, на котором записан результат [text]: «yellow» и «жёлтый» — одна и та же норма. */
	fun wordsFor(text: String): List<String> = normWords.values.firstOrNull { LabQualitative.matches(text, it) } ?: words()

	/** Зоны для человека [context]; `null` — подходящей нормы в справочнике нет. */
	fun zonesFor(context: NormContext): ReferenceZones? = Norms.pick(norms, context)?.zones

	/** Название на языке [language]; если перевода нет — английское, русское или первое. */
	fun name(language: String): String = names.on(language) ?: code

	/** Все написания: названия на всех языках и сокращения. */
	val terms: List<String> get() = names.values.toList() + aliases
}

/**
 * Справочник референсов: нормы измерений и параметры анализов с названиями, сокращениями, переводами и единицами.
 * Встроен в приложение, обновления приходят с сервера ([version] растёт). Нормы — общие ориентиры; [regions] —
 * регионы со своими нормами (выбирается в настройках сервера), правила без региона действуют везде.
 */
data class ReferenceCatalog(
	val version: Int = 0,
	val groups: Map<String, Map<String, String>> = emptyMap(),
	val regions: Map<String, Map<String, String>> = emptyMap(),
	val measurements: List<CatalogMeasurement> = emptyList(),
	val labs: List<CatalogLab> = emptyList(),
) {
	private val byTerm: Map<String, CatalogLab> by lazy {
		buildMap { labs.forEach { lab -> (lab.terms + lab.code).forEach { putIfAbsent(normalize(it), lab) } } }
	}

	/** Параметр по точному названию или сокращению на любом языке (без учёта регистра, пробелов и «ё»). */
	fun find(name: String): CatalogLab? = byTerm[normalize(name)]

	/**
	 * Варианты одного показателя: параметры, чьё название или сокращение — [name] или начинается с «[name],» / «[name] (»:
	 * «Лимфоциты» → «Лимфоциты, %» и «Лимфоциты, абс.».
	 */
	fun variants(name: String): List<CatalogLab> {
		val n = normalize(name)
		if (n.isEmpty()) return emptyList()
		return searchTerms.filter { (_, terms) -> terms.any { it == n || it.startsWith("$n,") || it.startsWith("$n (") } }.map { it.first }
	}

	fun lab(code: String): CatalogLab? = labs.firstOrNull { it.code == code }

	/** Название региона на языке [language]. */
	fun regionName(region: String?, language: String): String? =
		regions[region]?.on(language)

	/** Название группы на языке [language]. */
	fun groupName(group: String?, language: String): String? =
		groups[group]?.on(language)

	/**
	 * Поиск по мере ввода: сначала полное совпадение, затем начало названия, начало слова, вхождение и, для запросов от
	 * четырёх букв, начало с одной опечаткой. Внутри одного ранга — короткие названия выше.
	 */
	fun search(query: String, language: String, limit: Int = 8): List<CatalogLab> {
		val q = normalize(query)
		if (q.isEmpty()) return emptyList()
		return searchTerms.mapNotNull { (lab, terms) -> terms.minOf { rank(q, it) }.takeIf { it < NO_MATCH }?.let { lab to it } }
			.sortedWith(compareBy({ it.second }, { it.first.name(language).length }))
			.take(limit)
			.map { it.first }
	}

	/** Написания каждого параметра, уже приведённые к виду поиска: поиск идёт на каждую букву ввода. */
	private val searchTerms: List<Pair<CatalogLab, List<String>>> by lazy {
		labs.map { lab -> lab to (lab.terms + lab.code).map(::normalize).distinct() }
	}

	companion object {
		private const val NO_MATCH = 9

		fun normalize(text: String): String {
			val out = StringBuilder(text.length)
			var space = false
			for (c in text.trim()) {
				if (c.isWhitespace()) {
					space = true
					continue
				}
				// «NEUT %» и «NEUT%», «LYM #» и «LYM#» — одно и то же
				if (space && c != '%' && c != '#') out.append(' ')
				space = false
				val lower = c.lowercaseChar()
				out.append(if (lower == 'ё') 'е' else lower)
			}
			return out.toString()
		}

		private fun rank(q: String, term: String): Int = when {
			term == q -> 0
			term.startsWith(q) -> 1
			term.split(' ', '-', '(', ',').any { it.startsWith(q) } -> 2
			term.contains(q) -> 3
			q.length >= 4 && term.length >= q.length && typos(q, term.take(q.length)) <= 1 -> 4
			else -> NO_MATCH
		}

		/** Расстояние Левенштейна для коротких строк. */
		private fun typos(a: String, b: String): Int {
			var prev = IntArray(b.length + 1) { it }
			for (i in 1..a.length) {
				val cur = IntArray(b.length + 1)
				cur[0] = i
				for (j in 1..b.length) cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
				prev = cur
			}
			return prev[b.length]
		}
	}
}

object CatalogRules {
	/**
	 * Нормы справочника [catalog] для человека [context] в нормы профиля [book]. Правки пользователя (`custom`) не трогаются;
	 * значения, пришедшие из справочника раньше, обновляются; недостающие добавляются. Название справочных — на языке
	 * [language] (языке интерфейса).
	 * Параметр профиля совпадает со справочным по коду, названию или сокращению.
	 */
	fun apply(book: ReferenceBook, catalog: ReferenceCatalog, context: NormContext, language: String): ReferenceBook {
		val measurements = book.measurements.toMutableMap()
		catalog.measurements.forEach { item ->
			val zones = item.zonesFor(context) ?: return@forEach
			if (measurements[item.key]?.custom != true) measurements[item.key] = MeasurementReference(zones, custom = false)
		}
		val labs = book.labs.toMutableList()
		catalog.labs.forEach { lab ->
			val zones = lab.zonesFor(context) ?: return@forEach
			val index = labs.indexOfFirst { it.code == lab.code || catalog.find(it.name)?.code == lab.code }
			when {
				index < 0 -> labs += LabReference(lab.name(language), lab.unit, zones, lab.code, custom = false)
				!labs[index].custom -> labs[index] = LabReference(lab.name(language), lab.unit, zones, lab.code, custom = false)
			}
		}
		return ReferenceBook(measurements, labs)
	}

	/**
	 * Референс параметра [name] в [book]: по названию, а если не нашёлся — через справочник (сокращение «HGB» найдёт
	 * «Гемоглобин» профиля).
	 */
	fun findLab(book: ReferenceBook, name: String, catalog: ReferenceCatalog?): LabReference? {
		book.lab(name)?.let { return it }
		val code = catalog?.find(name)?.code ?: return null
		return book.labs.firstOrNull { it.code == code || catalog.find(it.name)?.code == code }
	}
}
