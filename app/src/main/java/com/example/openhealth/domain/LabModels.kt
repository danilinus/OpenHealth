package com.example.openhealth.domain

import java.math.BigDecimal
import java.time.LocalDate

/** Набор анализов: один визит/сдача. [laboratory] — свободный текст. [imagePath] — картинка набора, `null` — значок по умолчанию. */
data class LabPanel(
	val id: String,
	val date: LocalDate,
	val name: String,
	val laboratory: String = "",
	val note: String = "",
	val createdAt: Long = 0,
	val updatedAt: Long = 0,
	val deleted: Boolean = false,
	val imagePath: String? = null,
)

/**
 * Знак результата: «< 0,5» — значение меньше границы 0,5 (так пишут, когда результат ниже предела измерения), «> 90» —
 * больше. [TRACE] — «±»: число со знаком сомнительного, слабоположительного результата («0,03/+-», «10 ±»).
 * [EXACT] — точное число.
 */
enum class LabComparator(val symbol: String) {
	EXACT(""),
	LESS("<"),
	LESS_OR_EQUAL("≤"),
	GREATER(">"),
	GREATER_OR_EQUAL("≥"),
	TRACE("±"),
	;

	companion object {
		/** Знак по написанию: «<», «<=», «≤», «>», «>=», «≥», «±» / «+-» / «+/-»; всё прочее — точное число. */
		fun of(text: String): LabComparator = when (text.trim().replace(" ", "")) {
			"<" -> LESS
			"<=", "≤" -> LESS_OR_EQUAL
			">" -> GREATER
			">=", "≥" -> GREATER_OR_EQUAL
			"±", "+-", "+/-", "/+-", "/±" -> TRACE
			else -> EXACT
		}
	}
}

/**
 * Значение параметра в наборе. [value] и границы — [BigDecimal]. [refMin]/[refMax] — `null`, если граница не задана.
 * [comparator] — знак при числе («< 0,5»: [value] — граница). [text] — результат не числом («отрицательно», «1+»,
 * «не обнаружено»): тогда [value] — `null`. [specimen] — материал (код `LabSpecimen`, «» — не указан): нормы одного
 * анализа в сыворотке и в моче разные.
 */
data class LabValue(
	val id: String,
	val panelId: String,
	val parameterName: String,
	val value: BigDecimal?,
	val unit: String = "",
	val refMin: BigDecimal? = null,
	val refMax: BigDecimal? = null,
	val createdAt: Long = 0,
	val updatedAt: Long = 0,
	val deleted: Boolean = false,
	val comparator: LabComparator = LabComparator.EXACT,
	val text: String = "",
	val specimen: String = "",
	/** Норма словами — допустимые результаты («соломенно-жёлтый», «жёлтый»); у результата текстом вместо границ. */
	val refWords: List<String> = emptyList(),
	/** У показателя нет нормы (цвет, группа крови): не оценивается, нормы профиля и справочника не берутся. */
	val noNorm: Boolean = false,
) {
	init {
		require(refMin == null || refMax == null || refMin <= refMax) { "Нижняя граница референса больше верхней" }
		require(value != null || text.isNotBlank()) { "Нет ни числа, ни текста результата" }
	}
}

/** Положение значения относительно референса. */
enum class LabFlag { BELOW, NORMAL, ABOVE, NO_REFERENCE, OUTSIDE }

/** Оценка результата: зона (`null` — оценить нельзя) и положение относительно нормы. */
data class LabVerdict(val zone: Zone?, val flag: LabFlag)

/** Точка тренда: значение параметра на дату набора. */
data class LabPoint(
	val date: LocalDate,
	val panelId: String,
	val value: BigDecimal,
	val unit: String,
	val refMin: BigDecimal?,
	val refMax: BigDecimal?,
	val flag: LabFlag,
	/** Зоны референса значения ([LabZones.of]); `null` — нормы нет. */
	val zones: ReferenceZones? = null,
	/** Знак результата: у «< 0,5» [value] — граница. */
	val comparator: LabComparator = LabComparator.EXACT,
) {
	/** Зона значения; `null` — нормы нет. */
	val zone: Zone? get() = zones?.zone(value)
}

object LabZones {
	/**
	 * Зоны значения [value]. Норма из бланка (`refMin`/`refMax`) главнее: она — зелёная зона, а настораживающие берутся из
	 * референса профиля [reference], если они охватывают эту норму. Без нормы из бланка — зоны референса профиля.
	 * Референс в другой единице переводится в единицу значения ([LabUnits], с параметром справочника [lab] — и через
	 * молярную массу); если перевода нет — не используется. Пустая единица подходит к любой. [LabValue.noNorm] — зон нет.
	 */
	fun of(value: LabValue, reference: LabReference?, lab: CatalogLab? = null): ReferenceZones? {
		if (value.noNorm) return null
		val profile = reference?.zones?.takeUnless { it.isEmpty }?.let { zones ->
			if (sameUnit(reference.unit, value.unit)) zones else LabUnits.convert(zones, reference.unit, value.unit, lab)
		}
		if (value.refMin == null && value.refMax == null) return profile
		val own = ReferenceZones(ReferenceRange(value.refMin, value.refMax))
		val combined = profile?.let { own.copy(outer = it.outer) }
		return combined?.takeIf { it.isValid } ?: own
	}

	/** Норма словами значения [value]: своя, иначе из справочника; [LabValue.noNorm] — нет. */
	fun words(value: LabValue, lab: CatalogLab?): List<String> =
		if (value.noNorm) emptyList() else value.refWords.ifEmpty { lab?.wordsFor(value.text).orEmpty() }

	fun sameUnit(a: String, b: String): Boolean = a.isBlank() || b.isBlank() || LabUnits.same(a, b)

	/**
	 * Оценка результата: число — по зонам [zones]; слово — по норме словами [words] (есть в списке — норма, нет — вне
	 * нормы, [LabFlag.OUTSIDE]); «не обнаружено» и «следы» — как числа ([LabQualitative.zoneValue]). Оценить нельзя —
	 * зона `null` и [LabFlag.NO_REFERENCE].
	 */
	fun verdict(value: BigDecimal?, text: String, zones: ReferenceZones?, words: List<String>): LabVerdict {
		if (value == null && text.isNotBlank() && words.isNotEmpty()) {
			return if (LabQualitative.matches(text, words)) LabVerdict(Zone.GREEN, LabFlag.NORMAL) else LabVerdict(Zone.RED, LabFlag.OUTSIDE)
		}
		val number = LabQualitative.zoneValue(value, text, zones?.green?.max) ?: return LabVerdict(null, LabFlag.NO_REFERENCE)
		val zone = zones?.zone(number)
		return LabVerdict(zone, if (zone == null) LabFlag.NO_REFERENCE else LabTrends.flag(number, zones.green.min, zones.green.max))
	}
}

object LabTrends {
	/** Положение значения: ниже нижней или выше верхней границы референса; без границ — NO_REFERENCE. */
	fun flag(value: BigDecimal, refMin: BigDecimal?, refMax: BigDecimal?): LabFlag = when {
		refMin == null && refMax == null -> LabFlag.NO_REFERENCE
		refMin != null && value < refMin -> LabFlag.BELOW
		refMax != null && value > refMax -> LabFlag.ABOVE
		else -> LabFlag.NORMAL
	}

	/** Названия параметров, встречающиеся в значениях, без повторов по регистру и пробелам, по алфавиту. */
	fun parameterNames(values: List<LabValue>): List<String> =
		values.filter { !it.deleted }
			.map { it.parameterName.trim() }
			.filter { it.isNotEmpty() }
			.distinctBy { it.lowercase() }
			.sortedBy { it.lowercase() }
}

/**
 * Файл, прикреплённый к набору анализов: фото бланка или PDF из лаборатории. Хранится копия во внутренней памяти
 * приложения ([path]); [name] — имя, под которым файл показывается, [mime] — тип для открытия, [size] — байты.
 */
data class LabFile(
	val id: String,
	val panelId: String,
	val name: String,
	val mime: String,
	val path: String?,
	val size: Long = 0,
	val createdAt: Long = 0,
	val updatedAt: Long = 0,
	val deleted: Boolean = false,
)
