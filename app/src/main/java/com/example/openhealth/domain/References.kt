package com.example.openhealth.domain

import java.math.BigDecimal

/**
 * Референсный (целевой) диапазон значения: норма давления, целевой вес, норма анализа. Любая граница может быть не задана
 * (`null`): «не больше 5,2», «не меньше 8000 шагов».
 */
data class ReferenceRange(val min: BigDecimal? = null, val max: BigDecimal? = null) {
	val isEmpty: Boolean get() = min == null && max == null

	/** Границы в правильном порядке (нижняя не больше верхней) или одна из них не задана. */
	val isValid: Boolean get() = min == null || max == null || min <= max

	/**
	 * Незаданные границы берутся из [fallback]. Если подставленная граница противоречит своей (нижняя выше верхней),
	 * она не берётся: своё значение главнее.
	 */
	fun orElse(fallback: ReferenceRange?): ReferenceRange {
		if (fallback == null) return this
		val merged = ReferenceRange(min ?: fallback.min, max ?: fallback.max)
		return when {
			merged.isValid -> merged
			min == null -> copy(min = null)
			else -> copy(max = null)
		}
	}

	/** Положение значения: ниже, в норме, выше; без границ — [LabFlag.NO_REFERENCE]. */
	fun flag(value: BigDecimal): LabFlag = LabTrends.flag(value, min, max)
}

/** Референс параметра анализа: название (как в бланке), единица и диапазон. */
data class LabReference(val name: String, val unit: String = "", val range: ReferenceRange = ReferenceRange())

/**
 * Набор референсов одного уровня: встроенные данные, настройки приложения или профиль.
 * [measurements] — ключ поля измерения ([ReferenceKeys.measurement]) → диапазон; [labs] — параметры анализов.
 */
data class ReferenceBook(
	val measurements: Map<String, ReferenceRange> = emptyMap(),
	val labs: List<LabReference> = emptyList(),
) {
	/** Диапазон поля измерения; `null` или пустой — не задан. */
	fun measurement(key: String): ReferenceRange? = measurements[key]?.takeUnless { it.isEmpty }

	/** Референс параметра анализа по названию (без учёта регистра и пробелов по краям). */
	fun lab(name: String): LabReference? = labs.firstOrNull { ReferenceKeys.sameLab(it.name, name) }
}

object ReferenceKeys {
	/**
	 * Ключ поля измерения: у встроенного вида — его ключ и поле («WEIGHT/weight»), одинаковый во всех профилях; у своего
	 * вида — id вида и поле: такой вид есть только в одном профиле.
	 */
	fun measurement(type: RecordType, fieldKey: String): String =
		type.builtinKey?.let { builtin(it, fieldKey) } ?: "type:${type.id}/$fieldKey"

	fun builtin(kind: BuiltinRecordType, fieldKey: String): String = "${kind.name}/$fieldKey"

	fun sameLab(a: String, b: String): Boolean = a.trim().equals(b.trim(), ignoreCase = true)
}

/**
 * Как складываются уровни референсов. Встроенные данные → настройки приложения → профиль:
 * - в настройках приложения правится запись целиком (можно и стереть встроенную норму);
 * - в профиле — по границам: незаданная граница профиля берётся из настроек приложения.
 */
object ReferenceRules {
	/** Референсы приложения: встроенные, поверх — правки из настроек ([overrides]); записи правок заменяют встроенные целиком. */
	fun app(builtin: ReferenceBook, overrides: ReferenceBook): ReferenceBook = ReferenceBook(
		measurements = builtin.measurements + overrides.measurements,
		// Название остаётся встроенным: правка не должна менять, как параметр записан в списке
		labs = replaceLabs(builtin.labs, overrides.labs) { base, own -> own.copy(name = base.name) },
	)

	/** Референсы профиля: свои ([own]) поверх приложения ([app]) — по границам; единица своя, если задана. */
	fun profile(app: ReferenceBook, own: ReferenceBook): ReferenceBook = ReferenceBook(
		measurements = (app.measurements.keys + own.measurements.keys).associateWith { key ->
			own.measurements[key]?.orElse(app.measurements[key]) ?: app.measurements.getValue(key)
		},
		labs = replaceLabs(app.labs, own.labs) { base, own ->
			LabReference(base.name, own.unit.ifBlank { base.unit }, own.range.orElse(base.range))
		},
	)

	/** Список параметров [base], где совпавшие по названию заменены через [merge], а новые из [own] добавлены в конец. */
	private fun replaceLabs(base: List<LabReference>, own: List<LabReference>, merge: (LabReference, LabReference) -> LabReference): List<LabReference> {
		val replaced = base.map { item -> own.firstOrNull { ReferenceKeys.sameLab(it.name, item.name) }?.let { merge(item, it) } ?: item }
		val added = own.filter { item -> base.none { ReferenceKeys.sameLab(it.name, item.name) } }
		return replaced + added
	}

	/** Запись [book] с заменённым диапазоном поля [key]; пустой диапазон убирает запись (уровень ниже снова виден). */
	fun withMeasurement(book: ReferenceBook, key: String, range: ReferenceRange?): ReferenceBook =
		book.copy(measurements = if (range == null) book.measurements - key else book.measurements + (key to range))

	/** Запись [book] с заменённым параметром анализа [name] ([item] = `null` — убрать). */
	fun withLab(book: ReferenceBook, name: String, item: LabReference?): ReferenceBook {
		val rest = book.labs.filterNot { ReferenceKeys.sameLab(it.name, name) }
		return book.copy(labs = if (item == null) rest else rest + item)
	}
}
