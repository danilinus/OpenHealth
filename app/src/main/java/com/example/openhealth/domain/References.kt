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

/**
 * Зона значения: [level] 0 — норма, 1…[outer] — настораживающие зоны вокруг нормы изнутри наружу, [outer] + 1 — красная,
 * всё за ними. [outer] — сколько настораживающих зон у референса: по нему цвет зоны идёт от жёлтого к красному ([heat]).
 */
data class Zone(val level: Int, val outer: Int = 0) : Comparable<Zone> {
	val isGreen: Boolean get() = level == 0
	val isRed: Boolean get() = level > outer

	/** Насколько зона тревожная: 0 — жёлтая (первая за нормой), 1 — красная; у нормы — 0. */
	val heat: Float get() = when {
		level == 0 -> 0f
		outer == 0 -> 1f
		else -> ((level - 1).toFloat() / outer).coerceIn(0f, 1f)
	}

	/** Норма раньше всех, дальше — по тревожности. */
	override fun compareTo(other: Zone): Int = compareValuesBy(this, other, { if (it.isGreen) -1f else it.heat }, { it.level })

	companion object {
		val GREEN = Zone(0)

		/** Красная зона без настораживающих: «вне нормы» у нормы словами. */
		val RED = Zone(1)
	}
}

/** Полоса зоны на оси значений: от [from] до [to] (`null` — до бесконечности). Полосы [ReferenceZones.bands] не пересекаются. */
data class ZoneBand(val from: BigDecimal?, val to: BigDecimal?, val zone: Zone)

/**
 * Зоны референса: [green] — норма (цель), [outer] — необязательные настораживающие зоны изнутри наружу, каждая шире
 * предыдущей. Незаданная граница зоны совпадает с границей зоны внутри неё: «до 129» при норме 90–119 — это 90–129.
 * Всё, что не попало ни в одну зону, — красная зона. Без нормы зон нет вовсе. Сколько зон — не ограничено: цвет каждой
 * идёт от жёлтого к красному по её номеру ([Zone.heat]).
 */
data class ReferenceZones(
	val green: ReferenceRange = ReferenceRange(),
	val outer: List<ReferenceRange> = emptyList(),
) {
	/** Прежний вид: жёлтая и оранжевая зоны — две первые настораживающие (так они хранились раньше). */
	constructor(green: ReferenceRange, yellow: ReferenceRange, orange: ReferenceRange = ReferenceRange()) :
		this(green, listOf(yellow, orange).dropLastWhile { it.isEmpty })

	val isEmpty: Boolean get() = green.isEmpty

	/** Задана ли хотя бы одна граница настораживающих зон. */
	val hasOuterZones: Boolean get() = outer.any { !it.isEmpty }

	/** Первая и вторая настораживающие зоны — для прежних полей хранения. */
	val yellow: ReferenceRange get() = outer.getOrElse(0) { ReferenceRange() }
	val orange: ReferenceRange get() = outer.getOrElse(1) { ReferenceRange() }

	/** Настораживающие зоны с подставленными границами зон внутри них. */
	val effective: List<ReferenceRange>
		get() = outer.runningFold(green) { inner, r -> ReferenceRange(r.min ?: inner.min, r.max ?: inner.max) }.drop(1)

	/** Без пустых настораживающих зон (они совпадают с зоной внутри). */
	fun compact(): ReferenceZones = copy(outer = outer.filterNot { it.isEmpty })

	/**
	 * Зоны вложены: норма внутри первой зоны, каждая — внутри следующей. Внешняя граница не может появиться там, где
	 * внутренняя не задана (норма «от 8000» без верхней границы не имеет зоны сверху). Без нормы не бывает и внешних зон.
	 */
	val isValid: Boolean
		get() = green.isValid && outer.all { it.isValid } &&
			(!isEmpty || !hasOuterZones) &&
			(listOf(green) + effective).zipWithNext().all { (inner, outerRange) -> wraps(outerRange, inner) }

	/** Зона значения; `null` — норма не задана. */
	fun zone(value: BigDecimal): Zone? {
		if (isEmpty) return null
		if (value in green) return Zone.GREEN
		val n = outer.size
		val i = effective.indexOfFirst { value in it }
		return Zone(if (i < 0) n + 1 else i + 1, n)
	}

	/** Полосы зон снизу вверх для графиков; без нормы — пусто. Полосы нулевой ширины пропускаются. */
	fun bands(): List<ZoneBand> {
		if (isEmpty) return emptyList()
		val n = outer.size
		val ranges = listOf(green) + effective
		val below = buildList {
			ranges[n].min?.let { add(ZoneBand(null, it, Zone(n + 1, n))) }
			for (i in n downTo 1) {
				val inner = ranges[i - 1].min
				if (inner != null && ranges[i].min != inner) add(ZoneBand(ranges[i].min, inner, Zone(i, n)))
			}
		}
		val above = buildList {
			for (i in 1..n) {
				val inner = ranges[i - 1].max
				if (inner != null && ranges[i].max != inner) add(ZoneBand(inner, ranges[i].max, Zone(i, n)))
			}
			ranges[n].max?.let { add(ZoneBand(it, null, Zone(n + 1, n))) }
		}
		return below + ZoneBand(green.min, green.max, Zone.GREEN) + above
	}

	/** Все заданные границы: для масштаба графика. */
	val bounds: List<BigDecimal> get() = (listOf(green) + outer).flatMap { listOfNotNull(it.min, it.max) }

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
