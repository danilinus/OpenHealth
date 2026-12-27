package com.example.openhealth.domain

import java.math.BigDecimal

/**
 * Результат или норма словами: «не обнаружено», «отрицательно» — то же, что ноль; «следы», «±» — чуть выше нуля;
 * «обнаружено», «положительно», «+», «2+» — выше нуля. По этому определяется зона результата текстом, а норма
 * «не обнаружено» — это «до 0 включительно».
 */
object LabQualitative {
	enum class Kind { NEGATIVE, TRACE, POSITIVE }

	private val NEGATIVE = Regex(
		"""(?iu)^(не\s*(?:обнаруж|выявл|найд)\p{L}*|отрицательн\p{L}*|отсутству\p{L}*|отсутств\p{L}*|нет|abs\p{L}*|aus[êe]nte|n[eé]gati[vf]\p{L}*|neg|not\s+detected|none|no\s+detectad\p{L}*|nicht\s+nachgewiesen|nicht\s+nachweisbar|non\s+d[eé]tect[eé]\p{L}*|n[aã]o\s+detect\p{L}*|n[aã]o\s+reagente|-|—|–)$""",
	)
	private val TRACE = Regex("""(?iu)^(следы|следов\p{L}*|±|\+\s*/?\s*-|сомнительн\p{L}*|слабо\s*положительн\p{L}*|слабоположительн\p{L}*|traces?|spuren?|trazas|tra[cç]os|equivocal|indeterminad\p{L}*|grenzwertig|douteux)$""")
	private val POSITIVE = Regex(
		"""(?iu)^(обнаруж\p{L}*|выявл\p{L}*|положительн\p{L}*|присутству\p{L}*|есть|positi[vf]\p{L}*|pos|detected|detectad\p{L}*|nachgewiesen|d[eé]tect[eé]\p{L}*|reagente|\+{1,4}|[1-4]\s*\+)$""",
	)

	/** Число со знаком «±», записанное текстом: «0,03/+-», «10 ±» (так вводили до появления знака «±»). */
	private val TRACE_NUMBER = Regex("""^\s*(\d+(?:[.,]\d+)?)\s*/?\s*\(?\s*(?:\+\s*/?\s*-|±)\s*\)?\s*$""")

	/** Число из текста вида «0,03/+-»; `null` — текст не такой. */
	fun traceNumber(text: String): BigDecimal? = TRACE_NUMBER.matchEntire(text)?.groupValues?.get(1)?.replace(',', '.')?.toBigDecimalOrNull()

	/** Вид результата словами; `null` — слово не про наличие («соломенный», «прозрачная»). */
	fun of(text: String): Kind? {
		val t = text.trim().trimEnd('.', '!').replace(Regex("\\s+"), " ")
		if (t.isEmpty()) return null
		return when {
			NEGATIVE.matches(t) -> Kind.NEGATIVE
			TRACE.matches(t) -> Kind.TRACE
			POSITIVE.matches(t) -> Kind.POSITIVE
			else -> null
		}
	}

	/**
	 * Результат [text] есть среди допустимых [words]: без учёта регистра, «ё», дефисов и окончаний — «Соломенно-жёлтая»
	 * совпадает с «соломенно-желтый». «Не обнаружено» совпадает с «отрицательно» и другими словами того же вида.
	 */
	fun matches(text: String, words: List<String>): Boolean {
		val kind = of(text)
		val own = stems(text)
		if (own.isEmpty()) return false
		return words.any { w -> (kind != null && of(w) == kind) || stems(w).let { it.size == own.size && it.zip(own).all { (a, b) -> sameStem(a, b) } } }
	}

	/**
	 * Норма словами из бланка: перечень через запятую, «;», «/», «|» или «или» («соломенно-жёлтый, жёлтый»); прочерк
 * среди слов («прозрачная/-») — пустое место бланка, не вариант. `null` — это не
	 * перечень слов (есть числа) или норма «не обнаружено», которая записывается как «до 0».
	 */
	fun words(text: String): List<String>? {
		val t = text.trim().trimEnd('.')
		if (t.isEmpty() || t.any { it.isDigit() } || negativeNorm(t)) return null
		val items = t.split(Regex("""(?iu)\s*(?:[,;/|\n]|\sили\s)\s*""")).map { it.trim().trimEnd('.') }
			.filter { item -> item.isNotEmpty() && !item.all { it == '-' || it == '–' || it == '—' } }
		if (items.isEmpty() || items.any { item -> item.none { it.isLetter() } || item.length > 40 }) return null
		return items
	}

	private fun stems(text: String): List<String> =
		text.lowercase().replace('ё', 'е').split(Regex("""[^\p{L}\p{N}+]+""")).filter { it.isNotEmpty() }

	/** Одно слово с разными окончаниями: «желтый» и «желтая», «прозрачная» и «прозрачный». */
	private fun sameStem(a: String, b: String): Boolean {
		if (a == b) return true
		val common = a.commonPrefixWith(b).length
		return common >= 3 && common >= maxOf(a.length, b.length) - 3
	}

	/** Норма словами «не обнаружено» / «отрицательно»: до нуля включительно. */
	fun negativeNorm(text: String): Boolean = of(text) == Kind.NEGATIVE

	/**
	 * Число для зоны значения: у числа — само число; у «не обнаружено» — ноль; у «следов» и «обнаружено» — только против
	 * нормы «до 0» (тогда это выше нормы), иначе зоны нет: сколько это в числах, неизвестно.
	 */
	fun zoneValue(value: BigDecimal?, text: String, normMax: BigDecimal?): BigDecimal? {
		if (value != null) return value
		traceNumber(text)?.let { return it }
		return when (of(text)) {
			Kind.NEGATIVE -> BigDecimal.ZERO
			Kind.TRACE, Kind.POSITIVE -> BigDecimal.ONE.takeIf { normMax != null && normMax.signum() <= 0 }
			null -> null
		}
	}
}
