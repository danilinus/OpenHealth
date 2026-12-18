package com.example.openhealth.domain

/**
 * Параметр анализов за всё время: значения под разными написаниями одного параметра справочника («HGB», «Гемоглобин») —
 * вместе. [unit] — единица последнего значения, к ней приведены [points]; значения в единицах без перевода в неё не
 * входят — их число в [skipped].
 */
data class LabParameter(
	/** Код справочника или название в нижнем регистре. */
	val key: String,
	/** Название последнего значения. */
	val name: String,
	val lab: CatalogLab?,
	val unit: String,
	/** По дате набора, от старых к новым; не пусто. */
	val points: List<LabPoint>,
	val skipped: Int = 0,
	/** Материал: у последнего значения, иначе из справочника; [LabSpecimen.UNKNOWN] — не известен. */
	val specimen: LabSpecimen = LabSpecimen.UNKNOWN,
) {
	val latest: LabPoint get() = points.last()
	val previous: LabPoint? get() = points.getOrNull(points.size - 2)

	/** Зона последнего значения; `null` — нормы нет. */
	val zone: Zone? get() = latest.zone
}

/** Статистика анализов: параметры с рядами значений и что сейчас вне нормы. */
object LabStats {
	/** Ключ параметра: код справочника, иначе название без регистра и пробелов по краям. */
	fun key(name: String, catalog: ReferenceCatalog?): String = catalog?.find(name)?.code ?: name.trim().lowercase()

	/**
	 * Параметры профиля по значениям [values] наборов [panels]. Нормы — из бланка и референса профиля ([reference] по
	 * названию), как в [LabZones.of]. Порядок — по названию.
	 */
	fun parameters(
		panels: List<LabPanel>,
		values: List<LabValue>,
		catalog: ReferenceCatalog?,
		reference: (String) -> LabReference?,
	): List<LabParameter> {
		val byId = panels.filter { !it.deleted }.associateBy { it.id }
		return values
			.filter { !it.deleted && it.parameterName.isNotBlank() && byId.containsKey(it.panelId) }
			.groupBy { key(it.parameterName, catalog) }
			.mapNotNull { (key, group) ->
				val sorted = group.sortedWith(compareBy({ byId.getValue(it.panelId).date }, { it.panelId }, { it.updatedAt }))
				val last = sorted.lastOrNull { it.value != null } ?: sorted.last()
				val name = last.parameterName.trim()
				val lab = catalog?.lab(key) ?: reference(name)?.code?.let { catalog?.lab(it) }
				val ref = reference(name)
				// В тренд идут числа; результат текстом («отрицательно») — только в списке значений набора
				val numeric = sorted.filter { it.value != null }
				val points = numeric.mapNotNull { v ->
					val converted = inUnit(v, last.unit, lab) ?: return@mapNotNull null
					val number = converted.value ?: return@mapNotNull null
					val zones = LabZones.of(converted, ref, lab)
					LabPoint(
						date = byId.getValue(v.panelId).date, panelId = v.panelId, value = number, unit = converted.unit,
						refMin = zones?.green?.min, refMax = zones?.green?.max,
						flag = LabTrends.flag(number, zones?.green?.min, zones?.green?.max), zones = zones,
						comparator = v.comparator,
					)
				}
				// Единица тренда — у последнего числового значения
				if (points.isEmpty()) return@mapNotNull null
				val specimen = LabSpecimen.of(last.specimen).takeIf { it != LabSpecimen.UNKNOWN } ?: lab?.specimen ?: LabSpecimen.UNKNOWN
				LabParameter(key, name, lab, numeric.last().unit, points, skipped = numeric.size - points.size, specimen = specimen)
			}
			.sortedBy { it.name.lowercase() }
	}

	/**
	 * Какой материал подписать у показателя, чтобы «Эритроциты» крови не путались с мочой: материал не из крови — если
	 * его нет в названии; кровь — только если рядом есть показатель с тем же первым словом из другого материала.
	 * Параметр справочника без материала считается кровью. Ключ — [LabParameter.key].
	 */
	fun specimenLabels(parameters: List<LabParameter>): Map<String, LabSpecimen> {
		fun specimenOf(p: LabParameter) = p.specimen.takeIf { it != LabSpecimen.UNKNOWN } ?: if (p.lab != null) LabSpecimen.BLOOD else LabSpecimen.UNKNOWN
		fun firstWord(p: LabParameter) = p.name.lowercase().split(Regex("[^\\p{L}\\d]+")).firstOrNull { it.isNotEmpty() }.orEmpty()
		val otherWords = parameters.filter { specimenOf(it).let { s -> s != LabSpecimen.UNKNOWN && !s.isBlood } }.map(::firstWord).toSet()
		return parameters.mapNotNull { p ->
			val specimen = specimenOf(p)
			val show = when {
				specimen == LabSpecimen.UNKNOWN -> false
				LabSpecimen.detect(p.name).let { it == specimen || (it.isBlood && specimen.isBlood) } -> false
				specimen.isBlood -> firstWord(p) in otherWords
				else -> true
			}
			if (show) p.key to (if (specimen.isBlood && p.specimen == LabSpecimen.UNKNOWN) LabSpecimen.BLOOD else specimen) else null
		}.toMap()
	}

	/** Срок «устаревших» показателей по умолчанию, месяцев. */
	const val DEFAULT_STALE_MONTHS = 6

	/** Варианты срока в настройках профиля; 0 — не отделять устаревшие. */
	val STALE_MONTHS_CHOICES = listOf(3, 6, 12, 24, 0)

	/**
	 * Показатели, подходящие под поиск [query]: часть названия, названия справочника на любом языке или сокращения
	 * (регистр, «ё» и лишние пробелы не важны). Пустой запрос — все. Порядок сохраняется.
	 */
	fun search(parameters: List<LabParameter>, query: String): List<LabParameter> {
		val q = ReferenceCatalog.normalize(query)
		if (q.isEmpty()) return parameters
		return parameters.filter { p ->
			(listOf(p.name) + p.lab?.terms.orEmpty() + listOfNotNull(p.lab?.code)).any { q in ReferenceCatalog.normalize(it) }
		}
	}

	/**
	 * Делит параметры на актуальные и устаревшие: последнее значение сдано [months] месяцев назад или раньше (на
	 * [today]). При [months] ≤ 0 устаревших нет. Порядок внутри частей сохраняется.
	 */
	fun splitStale(parameters: List<LabParameter>, today: java.time.LocalDate, months: Int): Pair<List<LabParameter>, List<LabParameter>> {
		if (months <= 0) return parameters to emptyList()
		val border = today.minusMonths(months.toLong())
		return parameters.partition { it.latest.date.isAfter(border) }
	}

	/** Параметры, у которых последнее значение вне нормы: сначала красная зона, затем оранжевая и жёлтая. */
	fun outside(parameters: List<LabParameter>): List<LabParameter> =
		parameters.filter { it.zone != null && !it.zone!!.isGreen }.sortedWith(compareByDescending<LabParameter> { it.zone }.thenBy { it.name.lowercase() })

	/** Значение [v] в единице [unit] (вместе с нормой из бланка); `null` — перевода нет. */
	private fun inUnit(v: LabValue, unit: String, lab: CatalogLab?): LabValue? {
		if (LabZones.sameUnit(v.unit, unit)) return v
		val value = LabUnits.convert(v.value ?: return null, v.unit, unit, lab) ?: return null
		return v.copy(
			value = value,
			unit = unit,
			refMin = v.refMin?.let { LabUnits.convert(it, v.unit, unit, lab) },
			refMax = v.refMax?.let { LabUnits.convert(it, v.unit, unit, lab) },
		)
	}
}
