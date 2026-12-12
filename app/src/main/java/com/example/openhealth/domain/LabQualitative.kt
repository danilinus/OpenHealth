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
		"""(?iu)^(не\s*(?:обнаружен|выявлен|найден)\p{L}*|отрицательн\p{L}*|отсутству\p{L}*|отсутств\p{L}*|нет|abs\p{L}*|negative|neg|not\s+detected|none|-|—|–)$""",
	)
	private val TRACE = Regex("""(?iu)^(следы|следов\p{L}*|±|\+\s*/?\s*-|сомнительн\p{L}*|слабо\s*положительн\p{L}*|слабоположительн\p{L}*|trace|equivocal)$""")
	private val POSITIVE = Regex(
		"""(?iu)^(обнаружен\p{L}*|выявлен\p{L}*|положительн\p{L}*|присутству\p{L}*|есть|positive|pos|detected|\+{1,4}|[1-4]\s*\+)$""",
	)

	/** Число со знаком «±», записанное текстом: «0,03/+-», «10 ±» (так вводили до появления знака «±»). */
	private val TRACE_NUMBER = Regex("""^\s*(\d+(?:[.,]\d+)?)\s*/?\s*(?:\+\s*/?\s*-|±)\s*$""")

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
