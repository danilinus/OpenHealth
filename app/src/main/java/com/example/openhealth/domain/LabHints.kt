package com.example.openhealth.domain

import java.time.LocalDate

/** Подсказка нормы для пустых полей: границы или слова и откуда они — [date] прошлого анализа, `null` — нормы профиля и справочник. */
data class LabNormHint(val range: ReferenceRange, val words: List<String>, val date: LocalDate?)

/** Подсказки форм анализов по уже введённому. */
object LabHints {
	/**
	 * Норма, которую показать в пустых полях показателя [name] в единице [unit]: из последнего раньше [date] анализа с
	 * нормой (по [dates] — даты наборов), а без него — из норм профиля [reference], затем справочника [lab] для [context].
	 * Анализ другого материала ([specimen]) не подходит. `null` — подсказать нечего.
	 */
	fun norm(
		name: String,
		unit: String,
		specimen: LabSpecimen,
		panelId: String,
		values: List<LabValue>,
		dates: Map<String, LocalDate>,
		catalog: ReferenceCatalog?,
		reference: LabReference?,
		lab: CatalogLab?,
		context: NormContext?,
	): LabNormHint? {
		if (name.isBlank()) return null
		val key = LabStats.key(name, catalog)
		val date = dates[panelId]
		fun sameSpecimen(v: LabValue): Boolean {
			val other = LabSpecimen.of(v.specimen)
			return other == LabSpecimen.UNKNOWN || specimen == LabSpecimen.UNKNOWN || other == specimen || (other.isBlood && specimen.isBlood)
		}
		fun inUnit(range: ReferenceRange, from: String): ReferenceRange? =
			if (LabZones.sameUnit(from, unit)) range else LabUnits.convert(ReferenceZones(range), from, unit, lab)?.green
		values.asSequence()
			.filter { v -> !v.deleted && !v.noNorm && v.panelId != panelId && sameSpecimen(v) && dates[v.panelId]?.let { date == null || it <= date } == true }
			.filter { LabStats.key(it.parameterName, catalog) == key }
			.sortedWith(compareByDescending<LabValue> { dates.getValue(it.panelId) }.thenByDescending { it.updatedAt })
			.forEach { v ->
				val range = inUnit(ReferenceRange(v.refMin, v.refMax), v.unit)?.takeUnless { it.isEmpty }
				if (range != null || v.refWords.isNotEmpty()) return LabNormHint(range ?: ReferenceRange(), v.refWords, dates.getValue(v.panelId))
			}
		val profile = reference?.zones?.green?.let { inUnit(it, reference.unit) }?.takeUnless { it.isEmpty }
		val common = profile ?: lab?.let { l -> context?.let { l.zonesFor(it) }?.green?.let { inUnit(it, l.unit) } }?.takeUnless { it.isEmpty }
		val words = lab?.words().orEmpty()
		return if (common == null && words.isEmpty()) null else LabNormHint(common ?: ReferenceRange(), words, null)
	}

	/**
	 * Лаборатории из наборов [panels], подходящие под введённое [query]: сначала те, что с него начинаются, затем
	 * содержащие; среди равных — последние по дате. Уже введённая целиком не предлагается.
	 */
	fun laboratories(query: String, panels: List<LabPanel>, limit: Int = 4): List<String> {
		val q = ReferenceCatalog.normalize(query)
		if (q.isEmpty()) return emptyList()
		return panels.filter { !it.deleted && it.laboratory.isNotBlank() }
			.sortedByDescending { it.date }
			.map { it.laboratory.trim() }
			.distinctBy(ReferenceCatalog::normalize)
			.filter { q in ReferenceCatalog.normalize(it) && it != query.trim() }
			.sortedBy { if (ReferenceCatalog.normalize(it).startsWith(q)) 0 else 1 }
			.take(limit)
	}
}
