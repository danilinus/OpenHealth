package com.example.openhealth.domain

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/** Что измеряет единица: между единицами одного рода перевод — множитель, между массовой и молярной — через молярную массу. */
enum class UnitKind { MASS, MOLAR, COUNT, ACTIVITY, PRESSURE }

/**
 * Единица анализа: [symbol] — как показывается, [kind] и [scale] — множитель к основной единице рода (г/л, моль/л, штук
 * на литр, Ед/л, мм рт. ст.); [aliases] — другие написания (латиницей, с «^», «x»). Без рода единица только для списка: перевода нет.
 */
data class LabUnit(val symbol: String, val kind: UnitKind? = null, val scale: BigDecimal = BigDecimal.ONE, val aliases: List<String> = emptyList())

/**
 * Единицы анализов и перевод значений между ними. Свою единицу можно ввести вручную — тогда перевод не работает: правил
 * для неё нет. Перевод массовых единиц в молярные знает только справочник: нужна молярная масса параметра.
 */
object LabUnits {
	private fun unit(symbol: String, kind: UnitKind?, scale: String, vararg aliases: String) = LabUnit(symbol, kind, BigDecimal(scale), aliases.toList())

	val all: List<LabUnit> = listOf(
		unit("г/л", UnitKind.MASS, "1", "g/l"),
		unit("г/дл", UnitKind.MASS, "10", "g/dl", "г/100мл"),
		unit("мг/дл", UnitKind.MASS, "0.01", "mg/dl", "мг%", "мг/100мл"),
		unit("мг/л", UnitKind.MASS, "0.001", "mg/l", "мкг/мл", "ug/ml", "mcg/ml"),
		unit("мкг/дл", UnitKind.MASS, "0.00001", "ug/dl", "mcg/dl"),
		unit("мкг/л", UnitKind.MASS, "0.000001", "ug/l", "mcg/l"),
		unit("нг/мл", UnitKind.MASS, "0.000001", "ng/ml"),
		unit("нг/дл", UnitKind.MASS, "0.00000001", "ng/dl"),
		unit("нг/л", UnitKind.MASS, "0.000000001", "ng/l"),
		unit("пг/мл", UnitKind.MASS, "0.000000001", "pg/ml"),
		unit("ммоль/л", UnitKind.MOLAR, "0.001", "mmol/l"),
		unit("мкмоль/л", UnitKind.MOLAR, "0.000001", "umol/l", "mcmol/l"),
		unit("нмоль/л", UnitKind.MOLAR, "0.000000001", "nmol/l"),
		unit("пмоль/л", UnitKind.MOLAR, "0.000000000001", "pmol/l"),
		unit("×10¹²/л", UnitKind.COUNT, "1000000000000", "10^12/l", "10^12 клеток/л", "10^12 кл/л", "10^12 л", "t/l", "млн/мкл", "10^6/ul", "m/ul"),
		unit("×10⁹/л", UnitKind.COUNT, "1000000000", "10^9/l", "10^9 клеток/л", "10^9 кл/л", "10^9 л", "тыс/мкл", "10^3/ul", "k/ul"),
		unit("/мкл", UnitKind.COUNT, "1000000", "/ul", "кл/мкл", "cells/ul"),
		// Сперматозоиды и лейкоциты в эякуляте
		unit("млн/мл", UnitKind.COUNT, "1000000000", "10^6/ml", "mln/ml", "m/ml"),
		// Анализ мочи по Нечипоренко: клеток в 1 мл
		unit("/мл", UnitKind.COUNT, "1000", "/ml", "кл/мл", "в1мл"),
		// Так пишут счёт клеток в моче на анализаторах («эритроциты 24 Ед/мкл»): то же, что штук в микролитре
		unit("Ед/мкл", UnitKind.COUNT, "1000000", "u/ul", "ед/мкл"),
		unit("Ед/л", UnitKind.ACTIVITY, "1", "u/l", "е/л", "ме/л", "iu/l", "мЕд/мл", "мме/мл", "miu/ml", "mu/ml"),
		unit("Ед/мл", UnitKind.ACTIVITY, "1000", "u/ml", "ме/мл", "iu/ml", "кЕд/л", "кме/л", "ku/l", "kua/l"),
		unit("мЕд/л", UnitKind.ACTIVITY, "0.001", "mu/l", "мме/л", "miu/l", "мкЕд/мл", "мкме/мл", "uiu/ml", "uu/ml"),
		// Газы крови
		unit("мм рт. ст.", UnitKind.PRESSURE, "1", "mmhg", "мм рт.ст.", "мм.рт.ст.", "ммртст"),
		unit("кПа", UnitKind.PRESSURE, "7.50062", "kpa"),
		unit("%", null, "1"),
		unit("фл", null, "1", "fl", "мкм³"),
		unit("пг", null, "1", "pg"),
		unit("мм/ч", null, "1", "mm/h", "мм/час"),
		unit("с", null, "1", "сек", "s", "sec"),
		unit("ммоль/моль", null, "1", "mmol/mol"),
		unit("мл/мин/1,73м²", null, "1", "ml/min/1.73m2"),
		unit("мл/мин", null, "1", "ml/min"),
		// Суточная моча: за сутки, в другие единицы не переводится
		unit("ммоль/сут", null, "1", "mmol/24h", "mmol/d", "ммоль/24ч"),
		unit("мг/сут", null, "1", "mg/24h", "mg/d", "мг/24ч"),
		unit("г/сут", null, "1", "g/24h", "g/d", "г/24ч"),
		unit("нмоль/сут", null, "1", "nmol/24h", "nmol/d"),
		unit("мОсм/кг", null, "1", "mosm/kg"),
	)

	private val superscripts = mapOf('⁰' to '0', '¹' to '1', '²' to '2', '³' to '3', '⁴' to '4', '⁵' to '5', '⁶' to '6', '⁷' to '7', '⁸' to '8', '⁹' to '9')

	/** Написание без регистра, пробелов, знаков степени и умножения; «µ»/«μ»/«mc» — «u». */
	fun normalize(text: String): String = buildString {
		text.trim().lowercase().replace("µ", "u").replace("μ", "u").forEach { c ->
			when {
				c in superscripts -> append(superscripts.getValue(c))
				c.isWhitespace() || c in "×xх*^" -> Unit
				else -> append(c)
			}
		}
	}

	private val byName: Map<String, LabUnit> by lazy {
		buildMap { all.forEach { u -> (listOf(u.symbol) + u.aliases).forEach { putIfAbsent(normalize(it), u) } } }
	}

	/** Известная единица по любому написанию; `null` — своя единица. */
	fun find(text: String): LabUnit? = text.takeIf { it.isNotBlank() }?.let { byName[normalize(it)] }

	/** Одна и та же единица (в том числе в разных написаниях). */
	fun same(a: String, b: String): Boolean = normalize(a) == normalize(b) || find(a)?.let { it == find(b) } == true

	/**
	 * Значение [value] из единицы [from] в [to]; `null` — перевод невозможен. С параметром справочника [lab] работают и
	 * его особые единицы, и перевод массовых единиц в молярные по молярной массе. Результат — 4 значащие цифры.
	 */
	fun convert(value: BigDecimal, from: String, to: String, lab: CatalogLab? = null): BigDecimal? {
		if (same(from, to)) return value
		val factor = lab?.let { l -> toBase(from, l)?.let { f -> toBase(to, l)?.let { t -> f.divide(t, MATH) } } } ?: generic(from, to) ?: return null
		return round(value.multiply(factor, MATH))
	}

	/** Зоны [zones] из единицы [from] в [to]; `null` — перевод невозможен. */
	fun convert(zones: ReferenceZones, from: String, to: String, lab: CatalogLab? = null): ReferenceZones? {
		if (same(from, to)) return zones
		fun range(r: ReferenceRange): ReferenceRange? = ReferenceRange(
			r.min?.let { convert(it, from, to, lab) ?: return null },
			r.max?.let { convert(it, from, to, lab) ?: return null },
		)
		return ReferenceZones(range(zones.green) ?: return null, zones.outer.map { range(it) ?: return null })
	}

	/** Можно ли перевести из [from] в [to]. */
	fun convertible(from: String, to: String, lab: CatalogLab? = null): Boolean = convert(BigDecimal.ONE, from, to, lab) != null

	/**
	 * Единицы для списка выбора: у параметра справочника — сначала его основная единица и те, в которые она переводится,
	 * затем остальные.
	 */
	fun choices(lab: CatalogLab?): List<String> {
		val all = all.map { it.symbol }
		if (lab == null) return all
		val own = (listOf(lab.unit) + lab.units.keys).filter { it.isNotBlank() }
		val related = all.filter { candidate -> own.none { same(it, candidate) } && convertible(lab.unit, candidate, lab) }
		return (own + related + all).distinctBy { find(it) ?: normalize(it) }
	}

	private val MATH = MathContext.DECIMAL64

	private fun round(value: BigDecimal): BigDecimal = value.round(MathContext(4, RoundingMode.HALF_UP)).stripTrailingZeros().let {
		// без экспоненты в целых числах: 2.5E+5 → 250000
		if (it.scale() < 0) it.setScale(0) else it
	}

	/** Множитель из [unit] в основную единицу параметра [lab]; `null` — перевода нет. */
	private fun toBase(unit: String, lab: CatalogLab): BigDecimal? {
		if (same(unit, lab.unit)) return BigDecimal.ONE
		lab.units.entries.firstOrNull { same(it.key, unit) }?.let { return it.value }
		val u = find(unit) ?: return null
		val base = find(lab.unit) ?: return null
		val mass = lab.molarMass
		return when {
			u.kind == null || base.kind == null -> null
			u.kind == base.kind -> u.scale.divide(base.scale, MATH)
			u.kind == UnitKind.MASS && base.kind == UnitKind.MOLAR && mass != null -> u.scale.divide(mass.multiply(base.scale), MATH)
			u.kind == UnitKind.MOLAR && base.kind == UnitKind.MASS && mass != null -> u.scale.multiply(mass).divide(base.scale, MATH)
			else -> null
		}
	}

	private fun generic(from: String, to: String): BigDecimal? {
		val a = find(from) ?: return null
		val b = find(to) ?: return null
		return if (a.kind != null && a.kind == b.kind) a.scale.divide(b.scale, MATH) else null
	}
}
