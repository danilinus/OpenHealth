package com.example.openhealth.domain

import java.math.BigDecimal
import java.time.LocalDate

/**
 * Строка бланка, распознанная как значение анализа. [name] — как в справочнике, если параметр найден ([catalogCode]),
 * иначе как в бланке; [source] — исходная строка бланка для проверки. [comparator] — в бланке «< 0,5» или «> 90»:
 * число — граница, а не точный результат. [text] — результат не числом («отрицательно»), тогда [value] — `null`.
 */
data class RecognizedValue(
	val name: String,
	val value: BigDecimal?,
	val unit: String,
	val refMin: BigDecimal?,
	val refMax: BigDecimal?,
	val source: String,
	val catalogCode: String? = null,
	val comparator: LabComparator = LabComparator.EXACT,
	val text: String = "",
) {
	/** В бланке граница («< 0,5»), а не точное число. */
	val approximate: Boolean get() = comparator != LabComparator.EXACT
}

/** Бланк целиком: дата взятия биоматериала и лаборатория, если нашлись, значения по порядку бланка. */
data class LabReport(
	val date: LocalDate?,
	val laboratory: String?,
	val values: List<RecognizedValue>,
)

/**
 * Разбор текста бланка анализов (PDF с текстовым слоем) в значения набора. Строка — ячейки таблицы слева направо
 * (их разделяют широкие пробелы в PDF); если ячейка одна, строка разбирается по словам. Значение — первая ячейка
 * с числом после названия; дальше единица и норма в любом порядке: «130 - 160», «3,9–6,1», «< 5,2», «до 15», «> 90».
 * Строки без числового результата («отрицательно»), шапки, подвалы, даты и нормы для групп («Женщины: 120 - 150»)
 * пропускаются. Результат всегда проверяет человек: разбор не угадывает, а отбрасывает сомнительное.
 */
object LabReportParser {
	private const val NUM = """\d+(?:[.,]\d+)?"""
	private val VALUE_CELL = Regex("""^([<>≤≥]?)\s*($NUM)\s*[↑↓*!]{0,2}\s*(?:[HLhl]|[НВнв])?$""")
	private val VALUE_TOKEN = Regex("""^([<>≤≥]?)($NUM)[↑↓*!]{0,2}$""")
	private val RANGE_BOTH = Regex("""(?<![\d.,^*])($NUM)\s*(?:-|–|—|\.\.\.?|…)\s*($NUM)(?![\d^*])""")
	private val RANGE_MAX = Regex("""(?:<=|<|≤|до|менее|ниже)\s*($NUM)""", RegexOption.IGNORE_CASE)
	private val RANGE_MIN = Regex("""(?:>=|>|≥|от|более|выше)\s*($NUM)""", RegexOption.IGNORE_CASE)
	private val FLAGS = Regex("""(?i)(выше нормы|ниже нормы|в норме|повышен[оа]?|понижен[оа]?|[↑↓!])""")
	private val UNIT_TOKEN = Regex("""^[%‰]$|^(?=.*[\p{L}/%])[\p{L}µμ×*^/%‰\d⁰-⁹¹²³.,]{1,16}$""")
	private val DATE = Regex("""(\d{2})[./](\d{2})[./](\d{4})""")
	private val NUMBERING = Regex("""^\s*\d{1,3}[.)]\s+""")
	/** Результаты словом: отрицательно / положительно / (не) обнаружено / следы / 1+…4+ / норма? нет — норма не результат. */
	private val QUALITATIVE = Regex(
		"""(?i)(отрицательн(?:о|ый|ая)|положительн(?:о|ый|ая)|не\s+обнаружен[оыа]?|обнаружен[оыа]?|следы|сомнительн(?:о|ый)|[1-4]\s?\+{1,4}|\+{1,4}|negative|positive|not\s+detected|detected)""",
	)

	/**
	 * Слова шапки, подвала и пояснений: строка с ними не значение анализа. Слово сравнивается с началом слова строки
	 * («пол» — только отдельным словом, чтобы не отбросить «Аполипопротеин»).
	 */
	private val STOP_WORDS = Regex(
		"(?<![\\p{L}])(дата|пол|фио|тел|врач|время|номер|адрес|заказ|инн|огрн|норма|нормы)(?![\\p{L}])|" +
			"(?<![\\p{L}])(пациент|рожд|возраст|страниц|лиценз|мужчин|женщин|дет[иея]|беремен|референс|интервал|" +
			"исследовани|результат|единиц|комментар|подпис|лаборант|бланк|выдан)",
		RegexOption.IGNORE_CASE,
	)
	private val STOP_MARKS = listOf("http", "www", "@", "№", "стр.", "ф.и.о")

	/** Известные сети лабораторий (публичные названия): подставляются в поле «Лаборатория». */
	private val LABORATORIES = listOf(
		"Инвитро" to listOf("инвитро", "invitro"),
		"Гемотест" to listOf("гемотест", "gemotest"),
		"KDL" to listOf("kdl", "кдл"),
		"Хеликс" to listOf("хеликс", "helix"),
		"CMD" to listOf("cmd", "цмд"),
		"Ситилаб" to listOf("ситилаб", "citilab"),
		"Синэво" to listOf("синэво", "synevo"),
		"Lab4U" to listOf("lab4u"),
		"ДНКОМ" to listOf("днком", "dnkom"),
		"ЛабКвест" to listOf("лабквест", "labquest"),
	)

	fun parse(lines: List<List<String>>, catalog: ReferenceCatalog? = null): LabReport {
		val values = LinkedHashMap<String, RecognizedValue>()
		for (cells in lines) {
			val value = parseLine(cells, catalog) ?: continue
			// Один параметр дважды (повтор на второй странице) — берётся первый
			values.putIfAbsent(value.catalogCode ?: ReferenceCatalog.normalize(value.name), value)
		}
		val texts = lines.map { it.joinToString(" ") }
		return LabReport(findDate(texts), findLaboratory(texts), values.values.toList())
	}

	/** Значение из одной строки бланка или `null`, если это не значение анализа. */
	fun parseLine(cells: List<String>, catalog: ReferenceCatalog? = null): RecognizedValue? {
		val parts = cells.map { it.trim() }.filter { it.isNotEmpty() }
		if (parts.isEmpty()) return null
		val source = parts.joinToString(" ")
		qualitative(parts, catalog)?.let { return it }
		if (!source.any { it.isDigit() }) return null
		val split = byCells(parts) ?: byWords(source) ?: return null
		val name = cleanName(split.name) ?: return null
		val rest = parseRest(split.rest, strict = split.strict) ?: return null
		val value = number(split.number) ?: return null
		val lab = catalog?.let { findInCatalog(name, it) }
		return RecognizedValue(
			name = lab?.name("ru") ?: name,
			value = value,
			unit = rest.unit,
			refMin = rest.min,
			refMax = rest.max,
			source = source,
			catalogCode = lab?.code,
			comparator = LabComparator.of(split.sign),
		)
	}

	/**
	 * Результат словом: «HBsAg — отрицательно», «Белок в моче — не обнаружено», «Кетоны — 1+». Берётся, только если
	 * слово из известного списка и название похоже на параметр: случайный текст бланка так не попадёт.
	 */
	private fun qualitative(parts: List<String>, catalog: ReferenceCatalog?): RecognizedValue? {
		// Только ячейка сразу за названием: слово дальше — это норма («Глюкоза | 5,4 | ммоль/л | отрицательно»)
		if (parts.size < 2) return null
		val word = QUALITATIVE.matchEntire(parts[1].trim()) ?: return null
		val name = cleanName(parts[0]) ?: return null
		val lab = catalog?.let { findInCatalog(name, it) }
		return RecognizedValue(lab?.name("ru") ?: name, null, "", null, null, parts.joinToString(" "), lab?.code, text = word.value.lowercase())
	}

	private class Split(val name: String, val sign: String, val number: String, val rest: String, val strict: Boolean)

	/** По ячейкам таблицы: значение — первая ячейка (после названия), которая целиком число. */
	private fun byCells(parts: List<String>): Split? {
		if (parts.size < 2) return null
		for (i in 1 until parts.size) {
			val m = VALUE_CELL.matchEntire(parts[i]) ?: continue
			return Split(parts.subList(0, i).joinToString(" "), m.groupValues[1], m.groupValues[2], parts.drop(i + 1).joinToString(" "), strict = false)
		}
		return null
	}

	/** По словам: первое число, после которого остаток — единица и (или) норма; так «CA 19-9 12,5 Ед/мл» даёт 12,5. */
	private fun byWords(line: String): Split? {
		val tokens = line.split(Regex("\\s+"))
		for (i in 1 until tokens.size) {
			val m = VALUE_TOKEN.matchEntire(tokens[i]) ?: continue
			val name = tokens.subList(0, i).joinToString(" ")
			val rest = tokens.drop(i + 1).joinToString(" ")
			if (parseRest(rest, strict = true) == null) continue
			return Split(name, m.groupValues[1], m.groupValues[2], rest, strict = true)
		}
		return null
	}

	private class Rest(val unit: String, val min: BigDecimal?, val max: BigDecimal?)

	/**
	 * Единица и норма после значения. [strict] — строка без ячеек: остаток должен целиком состоять из единицы и нормы,
	 * иначе число было частью названия.
	 */
	private fun parseRest(text: String, strict: Boolean): Rest? {
		var rest = FLAGS.replace(text, " ")
		var min: BigDecimal? = null
		var max: BigDecimal? = null
		val both = RANGE_BOTH.find(rest)
		if (both != null) {
			min = number(both.groupValues[1])
			max = number(both.groupValues[2])
			rest = rest.removeRange(both.range)
		} else {
			RANGE_MAX.find(rest)?.let { max = number(it.groupValues[1]); rest = rest.removeRange(it.range) }
			RANGE_MIN.find(rest)?.let { min = number(it.groupValues[1]); rest = rest.removeRange(it.range) }
		}
		if (min != null && max != null && min!! > max!!) return null
		val tokens = rest.split(Regex("\\s+")).filter { it.isNotBlank() && it !in setOf("-", "–", "—", ":") }
		val known = tokens.firstNotNullOfOrNull { LabUnits.find(it) }?.symbol
		val unit = known ?: tokens.firstOrNull()?.takeIf { UNIT_TOKEN.matches(it) }.orEmpty()
		if (strict) {
			// Без ячеек всё, кроме единицы, должно уйти в норму: лишний текст — не та строка
			val leftover = tokens.filterNot { it == unit || LabUnits.find(it) != null }
			if (leftover.isNotEmpty()) return null
		}
		return Rest(unit, min, max)
	}

	/** Название без нумерации, точек-заполнителей и двоеточия; `null` — это не название параметра. */
	private fun cleanName(raw: String): String? {
		val name = NUMBERING.replace(raw, "").replace(Regex("\\.{2,}"), " ").trim().trimEnd(':', '-', '–', ' ').replace(Regex("\\s+"), " ")
		if (name.count { it.isLetter() } < 2 || name.length > 80) return null
		val lower = name.lowercase()
		if (STOP_MARKS.any { lower.contains(it) } || STOP_WORDS.containsMatchIn(name)) return null
		if (DATE.containsMatchIn(name)) return null
		return name
	}

	/** Параметр справочника по названию, по сокращению в скобках («Гемоглобин (HGB)») или по названию без скобок. */
	private fun findInCatalog(name: String, catalog: ReferenceCatalog): CatalogLab? {
		catalog.find(name)?.let { return it }
		val bare = name.replace(Regex("\\(.*?\\)|\\[.*?]"), " ").trim().replace(Regex("\\s+"), " ")
		if (bare.isNotEmpty()) catalog.find(bare)?.let { return it }
		Regex("\\((.*?)\\)").findAll(name).forEach { m -> catalog.find(m.groupValues[1])?.let { return it } }
		return null
	}

	/** Дата взятия биоматериала (или регистрации заказа); дату рождения и прочие даты не берёт. */
	fun findDate(lines: List<String>): LocalDate? {
		val preferred = listOf("взят", "забор", "сбор", "биоматериал")
		val fallback = listOf("регистрац", "поступ", "выполн", "заказ")
		fun search(keys: List<String>): LocalDate? = lines.firstNotNullOfOrNull { line ->
			val lower = line.lowercase()
			if (keys.none { lower.contains(it) } || lower.contains("рожд")) return@firstNotNullOfOrNull null
			DATE.find(line)?.let { m ->
				runCatching { LocalDate.of(m.groupValues[3].toInt(), m.groupValues[2].toInt(), m.groupValues[1].toInt()) }.getOrNull()
			}
		}
		return search(preferred) ?: search(fallback)
	}

	fun findLaboratory(lines: List<String>): String? {
		val text = lines.joinToString(" ").lowercase()
		return LABORATORIES.firstOrNull { (_, keys) -> keys.any { key -> Regex("(?<![\\p{L}\\d])${Regex.escape(key)}(?![\\p{L}\\d])").containsMatchIn(text) } }?.first
	}

	private fun number(text: String): BigDecimal? = text.replace(',', '.').toBigDecimalOrNull()
}
