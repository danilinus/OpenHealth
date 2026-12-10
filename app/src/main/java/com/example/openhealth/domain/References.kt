package com.example.openhealth.domain

import java.math.BigDecimal

/**
 * Диапазон значений: граница может быть не задана (`null`) — «не больше 5,2», «не меньше 8000 шагов».
 * Границы входят в диапазон.
 */
data class ReferenceRange(val min: BigDecimal? = null, val max: BigDecimal? = null) {
	val isEmpty: Boolean get() = min == null && max == null

	/** Границы в правильном порядке (нижняя не больше верхней) или одна из них не задана. */
	val isValid: Boolean get() = min == null || max == null || min <= max

	operator fun contains(value: BigDecimal): Boolean = (min == null || value >= min) && (max == null || value <= max)
}

/** Зона значения: норма, жёлтая и оранжевая (настораживающие) и красная — всё, что за ними. */
enum class Zone { GREEN, YELLOW, ORANGE, RED }

/** Полоса зоны на оси значений: от [from] до [to] (`null` — до бесконечности). Полосы [ReferenceZones.bands] не пересекаются. */
data class ZoneBand(val from: BigDecimal?, val to: BigDecimal?, val zone: Zone)

/**
 * Зоны референса: [green] — норма (цель), [yellow] и [orange] — необязательные внешние зоны, шире нормы. Незаданная граница
 * жёлтой или оранжевой зоны совпадает с границей зоны внутри неё: «жёлтая до 129» при норме 90–119 — это 90–129.
 * Всё, что не попало ни в одну зону, — красная зона. Без нормы зон нет вовсе.
 */
data class ReferenceZones(
	val green: ReferenceRange = ReferenceRange(),
	val yellow: ReferenceRange = ReferenceRange(),
	val orange: ReferenceRange = ReferenceRange(),
) {
	val isEmpty: Boolean get() = green.isEmpty

	/** Задана ли хотя бы одна граница жёлтой или оранжевой зоны. */
	val hasOuterZones: Boolean get() = !yellow.isEmpty || !orange.isEmpty

	/** Жёлтая зона с подставленными границами нормы. */
	val outerYellow: ReferenceRange get() = ReferenceRange(yellow.min ?: green.min, yellow.max ?: green.max)

	/** Оранжевая зона с подставленными границами жёлтой. */
	val outerOrange: ReferenceRange get() = outerYellow.let { ReferenceRange(orange.min ?: it.min, orange.max ?: it.max) }

	/**
	 * Зоны вложены: норма внутри жёлтой, жёлтая внутри оранжевой. Внешняя граница не может появиться там, где внутренняя
	 * не задана (норма «от 8000» без верхней границы не имеет жёлтой зоны сверху). Без нормы не бывает и внешних зон.
	 */
	val isValid: Boolean
		get() = green.isValid && yellow.isValid && orange.isValid &&
			(!isEmpty || !hasOuterZones) &&
			wraps(outerYellow, green) && wraps(outerOrange, outerYellow)

	/** Зона значения; `null` — норма не задана. */
	fun zone(value: BigDecimal): Zone? = when {
		isEmpty -> null
		value in green -> Zone.GREEN
		value in outerYellow -> Zone.YELLOW
		value in outerOrange -> Zone.ORANGE
		else -> Zone.RED
	}

	/** Полосы зон снизу вверх для графиков; без нормы — пусто. Полосы нулевой ширины пропускаются. */
	fun bands(): List<ZoneBand> {
		if (isEmpty) return emptyList()
		val y = outerYellow
		val o = outerOrange
		val below = listOfNotNull(
			o.min?.let { ZoneBand(null, it, Zone.RED) },
			ZoneBand(o.min, y.min, Zone.ORANGE).takeIf { y.min != null && o.min != y.min },
			ZoneBand(y.min, green.min, Zone.YELLOW).takeIf { green.min != null && y.min != green.min },
		)
		val above = listOfNotNull(
			ZoneBand(green.max, y.max, Zone.YELLOW).takeIf { green.max != null && y.max != green.max },
			ZoneBand(y.max, o.max, Zone.ORANGE).takeIf { y.max != null && o.max != y.max },
			o.max?.let { ZoneBand(it, null, Zone.RED) },
		)
		return below + ZoneBand(green.min, green.max, Zone.GREEN) + above
	}

	/** Все заданные границы: для масштаба графика. */
	val bounds: List<BigDecimal> get() = listOfNotNull(green.min, green.max, yellow.min, yellow.max, orange.min, orange.max)

	private fun wraps(outer: ReferenceRange, inner: ReferenceRange): Boolean =
		bound(outer.min, inner.min) { o, i -> o <= i } && bound(outer.max, inner.max) { o, i -> o >= i }

	private fun bound(outer: BigDecimal?, inner: BigDecimal?, ok: (BigDecimal, BigDecimal) -> Boolean): Boolean = when {
		outer == null -> true
		inner == null -> false
		else -> ok(outer, inner)
	}
}

/**
 * Референс поля измерения. [custom] — правка пользователя: загрузка из справочника её не трогает; без отметки значение
 * пришло из справочника и обновляется при следующей загрузке.
 */
data class MeasurementReference(val zones: ReferenceZones, val custom: Boolean = true)

/**
 * Референс параметра анализа: название (как в бланке), единица и зоны. [code] — id параметра справочника ([LabCatalog]),
 * если он оттуда; [custom] — как у [MeasurementReference].
 */
data class LabReference(
	val name: String,
	val unit: String = "",
	val zones: ReferenceZones = ReferenceZones(),
	val code: String? = null,
	val custom: Boolean = true,
)

/**
 * Референсы профиля: [measurements] — ключ поля измерения ([ReferenceKeys.measurement]) → зоны; [labs] — параметры
 * анализов. По умолчанию пусто: нормы задаёт пользователь или загружает из справочника.
 */
data class ReferenceBook(
	val measurements: Map<String, MeasurementReference> = emptyMap(),
	val labs: List<LabReference> = emptyList(),
) {
	/** Зоны поля измерения; `null` — норма не задана. */
	fun measurement(key: String): ReferenceZones? = measurements[key]?.zones?.takeUnless { it.isEmpty }

	/** Референс параметра анализа по названию (без учёта регистра и пробелов по краям). */
	fun lab(name: String): LabReference? = labs.firstOrNull { ReferenceKeys.sameLab(it.name, name) }
}

object ReferenceKeys {
	/**
	 * Ключ поля измерения: у встроенного вида — его ключ и поле («WEIGHT/weight»), одинаковый во всех профилях и в
	 * справочнике; у своего вида — id вида и поле.
	 */
	fun measurement(type: RecordType, fieldKey: String): String =
		type.builtinKey?.let { builtin(it, fieldKey) } ?: "type:${type.id}/$fieldKey"

	fun builtin(kind: BuiltinRecordType, fieldKey: String): String = "${kind.name}/$fieldKey"

	fun sameLab(a: String, b: String): Boolean = a.trim().equals(b.trim(), ignoreCase = true)
}

object ReferenceRules {
	/** [book] с заменённым референсом поля [key]; `null` — убрать. */
	fun withMeasurement(book: ReferenceBook, key: String, item: MeasurementReference?): ReferenceBook =
		book.copy(measurements = if (item == null) book.measurements - key else book.measurements + (key to item))

	/** [book] с заменённым параметром анализа [name] ([item] = `null` — убрать); новый параметр — в конец. */
	fun withLab(book: ReferenceBook, name: String, item: LabReference?): ReferenceBook {
		val index = book.labs.indexOfFirst { ReferenceKeys.sameLab(it.name, name) }
		val labs = when {
			item == null -> book.labs.filterIndexed { i, _ -> i != index }
			index < 0 -> book.labs + item
			else -> book.labs.toMutableList().also { it[index] = item }
		}
		return book.copy(labs = labs)
	}
}
