package com.example.openhealth.domain

import java.math.BigDecimal
import java.time.LocalDate

/** Набор анализов: один визит/сдача. [laboratory] — свободный текст. */
data class LabPanel(
	val id: String,
	val date: LocalDate,
	val name: String,
	val laboratory: String = "",
	val note: String = "",
	val createdAt: Long = 0,
	val updatedAt: Long = 0,
	val deleted: Boolean = false,
)

/**
 * Значение параметра в наборе. [value] и границы — [BigDecimal]. [refMin]/[refMax] — `null`, если граница не задана.
 */
data class LabValue(
	val id: String,
	val panelId: String,
	val parameterName: String,
	val value: BigDecimal,
	val unit: String = "",
	val refMin: BigDecimal? = null,
	val refMax: BigDecimal? = null,
	val createdAt: Long = 0,
	val updatedAt: Long = 0,
	val deleted: Boolean = false,
) {
	init {
		require(refMin == null || refMax == null || refMin <= refMax) { "Нижняя граница референса больше верхней" }
	}
}

/** Положение значения относительно референса. */
enum class LabFlag { BELOW, NORMAL, ABOVE, NO_REFERENCE }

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
) {
	/** Зона значения; `null` — нормы нет. */
	val zone: Zone? get() = zones?.zone(value)
}

object LabZones {
	/**
	 * Зоны значения [value]. Норма из бланка (`refMin`/`refMax`) главнее: она — зелёная зона, а жёлтая и оранжевая берутся из
	 * референса профиля [reference], если они охватывают эту норму. Без нормы из бланка — зоны референса профиля.
	 * Референс в другой единице переводится в единицу значения ([LabUnits], с параметром справочника [lab] — и через
	 * молярную массу); если перевода нет — не используется. Пустая единица подходит к любой.
	 */
	fun of(value: LabValue, reference: LabReference?, lab: CatalogLab? = null): ReferenceZones? {
		val profile = reference?.zones?.takeUnless { it.isEmpty }?.let { zones ->
			if (sameUnit(reference.unit, value.unit)) zones else LabUnits.convert(zones, reference.unit, value.unit, lab)
		}
		if (value.refMin == null && value.refMax == null) return profile
		val own = ReferenceZones(ReferenceRange(value.refMin, value.refMax))
		val combined = profile?.let { own.copy(yellow = it.yellow, orange = it.orange) }
		return combined?.takeIf { it.isValid } ?: own
	}

	fun sameUnit(a: String, b: String): Boolean = a.isBlank() || b.isBlank() || LabUnits.same(a, b)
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

	/**
	 * Серия значений параметра [parameterName] по датам наборов. Значения удалённых наборов и записей пропускаются;
	 * сравнение названий без учёта регистра и пробелов по краям. Сортировка: по дате, затем по набору.
	 */
	fun series(panels: List<LabPanel>, values: List<LabValue>, parameterName: String, reference: LabReference? = null, lab: CatalogLab? = null): List<LabPoint> {
		val wanted = parameterName.trim()
		val byId = panels.filter { !it.deleted }.associateBy { it.id }
		return values
			.filter { !it.deleted && it.parameterName.trim().equals(wanted, ignoreCase = true) && byId.containsKey(it.panelId) }
			.map { v ->
				val zones = LabZones.of(v, reference, lab)
				LabPoint(
					date = byId.getValue(v.panelId).date, panelId = v.panelId, value = v.value, unit = v.unit,
					refMin = zones?.green?.min, refMax = zones?.green?.max, flag = flag(v.value, zones?.green?.min, zones?.green?.max), zones = zones,
				)
			}
			.sortedWith(compareBy({ it.date }, { it.panelId }))
	}
}
