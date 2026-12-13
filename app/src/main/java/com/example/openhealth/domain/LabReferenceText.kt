package com.example.openhealth.domain

import java.math.BigDecimal
import java.math.MathContext

/** Пациент из шапки бланка (или профиля): по полу и возрасту выбирается норма. [ageYears] — `null`, если неизвестен. */
data class LabPatient(val sex: Sex = Sex.UNSPECIFIED, val ageYears: BigDecimal? = null)

/** Норма бланка: границы ([min]/[max] — `null`, если с этой стороны нет). */
data class LabRange(val min: BigDecimal?, val max: BigDecimal?)

/**
 * Норма из текста бланка, где их может быть несколько: «Сыворотка: взрослые / < 60 лет 4.11-5.89; / 60-90 лет …;
 * / Дети: 3.33-5.55», «Мужчины: 62 - 106; Женщины: 44 - 80», «<5,17 желательный уровень / 5,17-6,18 пограничный».
 * Каждое утверждение (строка или часть через «;») — возможная норма с условиями: возраст («< 60 лет», «с 12 месяцев
 * до 6 лет», «(> 1 дня)»), группа («взрослые», «дети», «новорожденные», «беременные»), пол. Подходят те, чьи условия
 * совпали с пациентом; при неизвестном возрасте — взрослый. Из «желательного» и «пограничного» берётся желательный.
 * Если подходящих норм несколько и они разные — нормы нет: лучше пусто, чем чужая граница.
 */
object LabReferenceText {
	/**
	 * Норма бланка по вариантам — для показа по строке на вариант: делится по переводам строк и «;», перед подписями
	 * вида «Дети:» и после числа перед словами («<5,17 желательный уровень 5,17-6,18» — два варианта). Возраст
	 * («60-90 лет») не отрывается от числа.
	 */
	fun variants(text: String): List<String> {
		// Если бланк делит варианты «;», переводы строк — просто перенос текста в ячейке («2,59-3,34 / выше оптимального»)
		val parts = (if (';' in text) text.replace(Regex("""\s*\n\s*"""), " ").split(Regex("""\s*;\s*"""))
			else text.split(Regex("""\s*\n\s*"""))).filter { it.isNotBlank() }
		// Слова после числа («<5,17 желательный уровень 5,17-6,18») делят варианты, только когда бланк не разделил их
		// сам («;», строки): иначе подпись после числа («<2,59 оптимальный; 2,59-3,34 …») уехала бы к соседнему числу
		val split = if (parts.size > 1) GROUP_LABEL else GROUP_OR_WORDS
		return parts
			.flatMap { it.split(split) }
			.map { it.trim().trimEnd('.', ',') }
			.filter { it.isNotEmpty() }
			// Подпись без чисел («желательный уровень» строкой выше) — заголовок следующего варианта, не отдельная норма
			.fold(mutableListOf<String>()) { out, part ->
				val last = out.lastOrNull()
				if (last != null && last.none { it.isDigit() }) out[out.lastIndex] = "$last $part" else out += part
				out
			}
	}

	private val GROUP_LABEL = Regex("""(?u)\s+(?=\p{Lu}[\p{L}\s]{1,20}:)""")
	private val GROUP_OR_WORDS = Regex("""(?u)\s+(?=\p{Lu}[\p{L}\s]{1,20}:)|(?<=\d)\s+(?=(?!(?:лет|года?|г\.|мес|нед|дн|сут|день|[мнмк]?моль|[мнмк]?г/|ед|%|×|x10|10\^))\p{Ll}{3,})""")

	private const val NUM = """\d+(?:[.,]\d+)?"""
	private const val UNIT = """(лет|года?|г\.|мес[а-яё]*\.?|нед[а-яё]*\.?|дн[а-яё]*|день|сут[а-яё]*)"""
	private val AGE_BOTH = Regex("""(?iu)(?:(?<!\p{L})(?:с|от)\s*)?($NUM)\s*$UNIT?\s*(?:-|–|—|до|по)\s*($NUM)\s*$UNIT""")
	private val AGE_TO = Regex("""(?iu)(?:<|≤|(?<!\p{L})до|(?<!\p{L})младше|(?<!\p{L})моложе|(?<!\p{L})менее)\s*($NUM)\s*$UNIT""")
	private val AGE_FROM = Regex("""(?iu)(?:>|≥|(?<!\p{L})с|(?<!\p{L})от|(?<!\p{L})старше|(?<!\p{L})после|(?<!\p{L})более)\s*($NUM)\s*$UNIT""")
	private val AGE_ONE = Regex("""(?iu)($NUM)\s*$UNIT""")

	private val RANGE_BOTH = Regex("""(?<![\d.,^*])($NUM)\s*(?:-|–|—|\.\.\.?|…)\s*($NUM)(?![\d^*])""")
	private val RANGE_MAX = Regex("""(?iu)(?:<=|<|≤|(?<!\p{L})до|(?<!\p{L})менее|(?<!\p{L})ниже)\s*($NUM)""")
	private val RANGE_MIN = Regex("""(?iu)(?:>=|>|≥|(?<!\p{L})от|(?<!\p{L})более|(?<!\p{L})выше)\s*($NUM)""")
	private val LIST = Regex("""^\s*$NUM(?:\s*\|\s*$NUM)+\s*$""")

	private val ADULT = Regex("(?iu)взросл|adult")
	private val CHILD = Regex("(?iu)(?<!\\p{L})дет[иея]|подрост|child")
	private val NEWBORN = Regex("(?iu)новорожд|младен|newborn|neonat")
	private val PREGNANT = Regex("(?iu)беремен|триместр|pregnan")
	private val MALE = Regex("(?iu)мужч|(?<!\\p{L})муж(?!\\p{L})|(?<!\\p{L})male")
	private val FEMALE = Regex("(?iu)женщ|(?<!\\p{L})жен(?!\\p{L})|female")
	private val GOOD = Regex("(?iu)желательн|оптимальн|норм|desirable|optimal")
	private val BAD = Regex("(?iu)погранич|высок|низк|повышен|понижен|риск|дефицит|недостат|избыт|токсич|borderline|high|low|risk")

	/** Взрослый неизвестного возраста — для условий вида «< 60 лет». */
	private val ASSUMED_AGE = BigDecimal(35)
	private val ADULT_FROM = BigDecimal(18)
	private val NEWBORN_TO = BigDecimal("0.08")

	private enum class Group { ANY, ADULT, CHILD, NEWBORN, PREGNANT }

	private class Candidate(val range: LabRange, val group: Group, val sex: Sex, val ageFrom: BigDecimal?, val ageTo: BigDecimal?, val good: Boolean, val bad: Boolean)

	fun choose(lines: List<String>, patient: LabPatient = LabPatient()): LabRange? {
		val candidates = ArrayList<Candidate>()
		var group = Group.ANY
		var sex = Sex.UNSPECIFIED
		for (statement in lines.flatMap { it.split(';') }.map { it.trim() }.filter { it.isNotEmpty() }) {
			// Группа и пол действуют и на следующие строки: «Дети:» над строками с возрастами
			when {
				PREGNANT.containsMatchIn(statement) -> group = Group.PREGNANT
				NEWBORN.containsMatchIn(statement) -> group = Group.NEWBORN
				CHILD.containsMatchIn(statement) -> group = Group.CHILD
				ADULT.containsMatchIn(statement) -> group = Group.ADULT
			}
			when {
				FEMALE.containsMatchIn(statement) -> sex = Sex.FEMALE
				MALE.containsMatchIn(statement) -> sex = Sex.MALE
			}
			var rest = statement
			var from: BigDecimal? = null
			var to: BigDecimal? = null
			AGE_BOTH.find(rest)?.let { m ->
				val unit = m.groupValues[4]
				from = years(m.groupValues[1], m.groupValues[2].ifEmpty { unit })
				to = years(m.groupValues[3], unit)
				rest = rest.removeRange(m.range)
			}
			AGE_TO.find(rest)?.let { m ->
				to = years(m.groupValues[1], m.groupValues[2])
				rest = rest.removeRange(m.range)
			}
			AGE_FROM.find(rest)?.let { m ->
				from = years(m.groupValues[1], m.groupValues[2])
				rest = rest.removeRange(m.range)
			}
			if (from == null && to == null) {
				AGE_ONE.find(rest)?.let { m ->
					// «(1 день)» — именно этот возраст
					from = years(m.groupValues[1], m.groupValues[2])
					to = from?.add(years("1", m.groupValues[2]))
					rest = rest.removeRange(m.range)
				}
			}
			val range = range(rest) ?: continue
			candidates += Candidate(range, group, sex, from, to, GOOD.containsMatchIn(statement), BAD.containsMatchIn(statement))
		}
		if (candidates.isEmpty()) return null
		val age = patient.ageYears ?: ASSUMED_AGE
		var fit = candidates.filter { c ->
			val inAge = (c.ageFrom == null || age >= c.ageFrom) && (c.ageTo == null || age < c.ageTo)
			val inGroup = when (c.group) {
				Group.ANY -> true
				// Группа и возраст в строке вместе: «Взрослые с 17 лет», «Дети: >1 месяца», «Новорожденные (> 1 дня)»
				Group.ADULT -> age >= ADULT_FROM || (c.ageFrom != null && age >= c.ageFrom)
				Group.CHILD -> age < ADULT_FROM || (c.ageTo != null && age < c.ageTo)
				Group.NEWBORN -> age < NEWBORN_TO || (c.ageTo != null && age < c.ageTo)
				Group.PREGNANT -> false
			}
			val inSex = c.sex == Sex.UNSPECIFIED || patient.sex == Sex.UNSPECIFIED || c.sex == patient.sex
			inAge && inGroup && inSex
		}
		if (fit.any { !it.bad }) fit = fit.filter { !it.bad }
		if (fit.any { it.good }) fit = fit.filter { it.good }
		val ranges = fit.map { it.range }.distinct()
		return ranges.singleOrNull()
	}

	private val LEVEL = Regex("""(?iu)($NUM)\s*(?:-|–|—)\s*($NUM)|(?:<=|<|≤|(?<!\p{L})до|(?<!\p{L})менее|(?<!\p{L})ниже)\s*($NUM)|(?:>=|>|≥|(?<!\p{L})от|(?<!\p{L})более|(?<!\p{L})выше)\s*($NUM)""")
	private val AGE_WORD = Regex("""(?iu)$NUM\s*$UNIT(?!\p{L})""")

	/**
	 * Шкала уровней вместо одной нормы: «<2.59 оптимальный; 2.59-3.34 выше оптимального; …; ≥4.92 очень высокий».
	 * Границы идут по порядку, каждая следующая начинается там, где кончилась предыдущая (с точностью до округления
	 * бланка): первая — норма, следующие — настораживающие зоны изнутри наружу, за последней — красная. Шкала бывает и
	 * вниз («>1.55; 1.0-1.55; <1.0»). Нормы для групп, пола или возраста — не шкала: `null`, как и меньше трёх уровней.
	 */
	fun levels(lines: List<String>): ReferenceZones? {
		val text = lines.joinToString(" ")
		if (listOf(ADULT, CHILD, NEWBORN, PREGNANT, MALE, FEMALE, AGE_WORD).any { it.containsMatchIn(text) }) return null
		val ranges = LEVEL.findAll(text).map { m ->
			val g = m.groupValues
			when {
				g[1].isNotEmpty() -> ReferenceRange(number(g[1]), number(g[2]))
				g[3].isNotEmpty() -> ReferenceRange(null, number(g[3]))
				else -> ReferenceRange(number(g[4]), null)
			}
		}.toList()
		if (ranges.size < 3 || ranges.any { !it.isValid || it.isEmpty }) return null
		fun near(a: BigDecimal?, b: BigDecimal?): Boolean =
			a != null && b != null && (a - b).abs() <= b.abs().multiply(BigDecimal("0.03")).max(BigDecimal("0.011"))
		val middle = ranges.subList(1, ranges.size - 1)
		// Вверх: норма «до …», дальше каждая зона от конца предыдущей, последняя — «от …» или ещё одна зона
		val up = ranges.first().max != null && middle.all { it.min != null && it.max != null } &&
			ranges.zipWithNext().all { (inner, next) -> near(next.min, inner.max) && (next.max == null || next.max > inner.max) }
		if (up) {
			return ReferenceZones(ranges.first(), ranges.drop(1).mapNotNull { r -> r.max?.let { ReferenceRange(null, it) } }).takeIf { it.isValid }
		}
		val down = ranges.first().min != null && middle.all { it.min != null && it.max != null } &&
			ranges.zipWithNext().all { (inner, next) -> near(next.max, inner.min) && (next.min == null || next.min < inner.min) }
		if (down) {
			return ReferenceZones(ranges.first(), ranges.drop(1).mapNotNull { r -> r.min?.let { ReferenceRange(it, null) } }).takeIf { it.isValid }
		}
		return null
	}

	/**
	 * Одна норма из текста: «130 - 160», «< 5,2», «до 15», «> 90», «5.0|5.5|6.0» (от первого до последнего),
	 * «не обнаружено» / «отрицательно» — до 0 включительно, «не обнаруж.|0.1» — до 0.1.
	 */
	fun range(text: String): LabRange? {
		if (LabQualitative.negativeNorm(text)) return LabRange(null, BigDecimal.ZERO)
		// «не обнаруж.|0.1»: норма — «не обнаружено» или до 0.1, то есть от нуля до последнего числа
		val parts = text.split('|').map { it.trim() }.filter { it.isNotEmpty() }
		if (parts.size > 1 && parts.any { LabQualitative.negativeNorm(it) }) {
			val numbers = parts.filterNot { LabQualitative.negativeNorm(it) }.map { number(it) ?: return null }
			return LabRange(null, numbers.maxOrNull() ?: BigDecimal.ZERO)
		}
		if (LIST.matches(text)) {
			val numbers = text.split('|').mapNotNull { number(it.trim()) }
			return LabRange(numbers.min(), numbers.max())
		}
		RANGE_BOTH.find(text)?.let { m ->
			val min = number(m.groupValues[1]) ?: return null
			val max = number(m.groupValues[2]) ?: return null
			return if (min <= max) LabRange(min, max) else null
		}
		val max = RANGE_MAX.find(text)?.let { number(it.groupValues[1]) }
		val min = RANGE_MIN.find(text)?.let { number(it.groupValues[1]) }
		if (min == null && max == null) return null
		if (min != null && max != null && min > max) return null
		return LabRange(min, max)
	}

	private fun years(n: String, unit: String): BigDecimal? {
		val value = number(n) ?: return null
		val u = unit.lowercase()
		val per = when {
			u.startsWith("мес") -> BigDecimal(12)
			u.startsWith("нед") -> BigDecimal(52)
			u.startsWith("дн") || u.startsWith("день") || u.startsWith("сут") -> BigDecimal(365)
			else -> BigDecimal.ONE
		}
		return value.divide(per, MathContext.DECIMAL64)
	}

	private fun number(text: String): BigDecimal? = text.replace(',', '.').toBigDecimalOrNull()
}
