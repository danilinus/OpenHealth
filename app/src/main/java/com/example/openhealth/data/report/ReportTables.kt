package com.example.openhealth.data.report

import com.example.openhealth.domain.UnitText
import com.example.openhealth.domain.BuiltinRecordType
import com.example.openhealth.domain.CatalogRules
import com.example.openhealth.domain.DoseUnit
import com.example.openhealth.domain.FieldKind
import com.example.openhealth.domain.LabFlag
import com.example.openhealth.domain.LabPanel
import com.example.openhealth.domain.LabSpecimen
import com.example.openhealth.domain.LabStats
import com.example.openhealth.domain.LabValue
import com.example.openhealth.domain.LabZones
import com.example.openhealth.domain.Medication
import com.example.openhealth.domain.RecordEntry
import com.example.openhealth.domain.RecordField
import com.example.openhealth.domain.RecordType
import com.example.openhealth.domain.ReferenceBook
import com.example.openhealth.domain.ReferenceCatalog
import com.example.openhealth.domain.SymptomEntry
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Что стоит в строке приёма: принято, пропущено, не отмечено или разовый приём вне графика. */
enum class DoseOutcome { TAKEN, SKIPPED, UNMARKED, MANUAL }

/** Приём для таблицы отчёта. [time] — фактическое время принятого и плановое у остальных. */
data class ReportDose(val day: LocalDate, val time: LocalTime, val dosage: BigDecimal?, val unit: DoseUnit, val outcome: DoseOutcome, val note: String = "")

/** Препарат в отчёте: строки приёмов по времени и итог за период. */
data class ReportMedication(val medication: Medication, val doses: List<ReportDose>, val line: MedicationLine)

/** Всё, что есть за период: из этого выбирают содержимое отчёта. */
data class ReportSource(
	val from: LocalDate,
	val to: LocalDate,
	val medications: List<ReportMedication>,
	val records: List<Pair<RecordType, List<RecordEntry>>>,
	val panels: List<LabPanel>,
	val labValues: List<LabValue>,
	val symptoms: List<SymptomEntry>,
	val references: ReferenceBook,
	val catalog: ReferenceCatalog?,
) {
	val isEmpty: Boolean get() = medications.isEmpty() && records.isEmpty() && panels.isEmpty() && symptoms.isEmpty()
}

/** Настройки отчёта: что включить (id препаратов, видов записей и наборов анализов) и в каком виде. */
data class ReportOptions(
	val medications: Set<String>,
	val types: Set<String>,
	val panels: Set<String>,
	val symptoms: Boolean = false,
	val tables: Boolean = true,
	val totals: Boolean = false,
	val charts: Boolean = false,
	val time: Boolean = true,
	val notes: Boolean = false,
	/** Одна строка на день: среднее за день (у шагов и сна — сумма). */
	val daily: Boolean = false,
	val newestFirst: Boolean = false,
	/** Имя профиля в шапке. */
	val name: Boolean = true,
	val large: Boolean = false,
	/** Заголовок «Отчёт о здоровье» и колонтитул с номером страницы. */
	val title: Boolean = true,
	val footer: Boolean = true,
)

/** Ячейка таблицы; [strong] — выделить (результат вне нормы). */
data class ReportCell(val text: String, val strong: Boolean = false)

/** Строка таблицы; [group] — подзаголовок на всю ширину (группа анализов). */
data class ReportRow(val cells: List<ReportCell>, val group: Boolean = false)

data class ReportTable(val title: String, val columns: List<String>, val rows: List<ReportRow>)

/** Слова и форматы таблиц: приходят снаружи (строки приложения), сборка таблиц от Android не зависит. */
class ReportLabels(
	val date: String,
	val time: String,
	val dose: String,
	val mark: String,
	val note: String,
	val pressure: String,
	val parameter: String,
	val norm: String,
	val symptoms: String,
	val otherGroup: String,
	val yes: String,
	val no: String,
	val language: String,
	/** Дата в строке: «3 апреля», а если период захватывает разные годы — «3 апреля 2026». */
	val day: (LocalDate, withYear: Boolean) -> String,
	/** Дата в шапке столбца анализов: «03.04.2026». */
	val shortDay: (LocalDate) -> String,
	val outcome: (DoseOutcome) -> String,
	val doseUnit: (DoseUnit) -> String,
	val symptom: (String) -> String,
	val specimen: (LabSpecimen) -> String?,
	/** Норма: границы или слова; `null` — нормы нет. */
	val range: (BigDecimal?, BigDecimal?, List<String>) -> String?,
	/** Особая запись значения поля («7 ч. 40 м.» у сна); `null` — обычное число, единица — в шапке. */
	val special: (RecordField, BigDecimal) -> String?,
	/** Значения поля за день складываются (шаги, сон), а не усредняются. */
	val isTotal: (RecordField) -> Boolean,
)

/** Сборка таблиц отчёта из данных периода: чистые функции, покрыты юнит-тестами. */
class ReportTables(private val labels: ReportLabels, private val zone: ZoneId = ZoneId.systemDefault()) {
	fun build(source: ReportSource, options: ReportOptions): List<ReportTable> {
		if (!options.tables) return emptyList()
		val years = source.from.year != source.to.year
		return buildList {
			source.records.filter { it.first.id in options.types }.forEach { (type, entries) -> records(type, entries, options, years)?.let(::add) }
			source.medications.filter { it.medication.id in options.medications }.forEach { doses(it, options, years)?.let(::add) }
			addAll(labs(source, source.panels.filter { it.id in options.panels }))
			if (options.symptoms) symptoms(source.symptoms, options, years)?.let(::add)
		}
	}

	private fun plain(value: BigDecimal) = value.stripTrailingZeros().toPlainString()

	private fun dayOf(millis: Long) = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

	/** Столбец значений: одно поле или «верхнее/нижнее» давление. */
	private class ValueColumn(val title: String, val fields: List<RecordField>)

	fun records(type: RecordType, entries: List<RecordEntry>, options: ReportOptions, years: Boolean): ReportTable? {
		val own = entries.filter { !it.deleted }.sortedBy { it.recordedAt }
		val numeric = type.fields.filter { it.kind == FieldKind.NUMBER || it.kind == FieldKind.SCALE }
		// Сводить по дням нечего, если чисел нет: тогда — все записи
		val daily = options.daily && numeric.isNotEmpty()
		val used = (if (daily) numeric else type.fields).filter { f -> own.any { !it.values[f.key].isNullOrBlank() } }
		if (own.isEmpty() || used.isEmpty()) return null
		val pressure = used.filter { type.builtinKey == BuiltinRecordType.BLOOD_PRESSURE && (it.key == "systolic" || it.key == "diastolic") }
		val columns = buildList {
			if (pressure.size == 2) add(ValueColumn(listOfNotNull(labels.pressure, pressure[0].unit).joinToString(", "), pressure))
			used.filter { pressure.size != 2 || it !in pressure }.forEach { f ->
				val unit = f.unit.takeIf { labels.special(f, BigDecimal.ONE) == null }
				add(ValueColumn(listOfNotNull(f.label, unit).joinToString(", "), listOf(f)))
			}
		}
		val time = options.time && !daily
		val notes = options.notes && !daily && own.any { it.userNote.isNotBlank() }
		fun cell(column: ValueColumn, values: Map<String, String>): ReportCell {
			val parts = column.fields.map { f -> values[f.key]?.takeIf { it.isNotBlank() }?.let { text(f, it) } }
			return ReportCell(if (parts.all { it == null }) "" else parts.joinToString("/") { it ?: "–" })
		}
		val rows = if (daily) {
			own.groupBy { dayOf(it.recordedAt) }.map { (day, list) ->
				val values = used.mapNotNull { f -> dayValue(f, list.mapNotNull { it.values[f.key]?.toBigDecimalOrNull() })?.let { f.key to it.toPlainString() } }.toMap()
				ReportRow(listOf(ReportCell(labels.day(day, years))) + columns.map { cell(it, values) })
			}
		} else {
			own.map { entry ->
				val at = Instant.ofEpochMilli(entry.recordedAt).atZone(zone)
				ReportRow(
					buildList {
						add(ReportCell(labels.day(at.toLocalDate(), years)))
						if (time) add(ReportCell(clock(at.toLocalTime())))
						columns.forEach { add(cell(it, entry.values)) }
						if (notes) add(ReportCell(entry.userNote))
					},
				)
			}
		}
		val titles = buildList {
			add(labels.date)
			if (time) add(labels.time)
			columns.forEach { add(it.title) }
			if (notes) add(labels.note)
		}
		return ReportTable(type.name, titles, ordered(rows, options))
	}

	/** Значение поля за день: сумма у шагов и сна, иначе среднее с точностью записей. */
	private fun dayValue(field: RecordField, values: List<BigDecimal>): BigDecimal? {
		if (values.isEmpty()) return null
		val sum = values.fold(BigDecimal.ZERO, BigDecimal::add)
		return if (labels.isTotal(field)) sum else sum.divide(BigDecimal(values.size), values.maxOf { it.scale().coerceAtLeast(0) }, RoundingMode.HALF_UP)
	}

	private fun text(field: RecordField, raw: String): String = when (field.kind) {
		FieldKind.BOOLEAN -> if (raw == "true") labels.yes else labels.no
		FieldKind.TEXT -> raw
		else -> raw.toBigDecimalOrNull()?.let { labels.special(field, it) ?: plain(it) } ?: raw
	}

	private fun clock(time: LocalTime) = "%02d:%02d".format(time.hour, time.minute)

	private fun ordered(rows: List<ReportRow>, options: ReportOptions) = if (options.newestFirst) rows.asReversed().toList() else rows

	fun doses(item: ReportMedication, options: ReportOptions, years: Boolean): ReportTable? {
		if (item.doses.isEmpty()) return null
		val notes = options.notes && item.doses.any { it.note.isNotBlank() }
		val rows = item.doses.sortedWith(compareBy({ it.day }, { it.time })).map { d ->
			ReportRow(
				buildList {
					add(ReportCell(labels.day(d.day, years)))
					if (options.time) add(ReportCell(clock(d.time)))
					// Пропущенный приём дозы не имеет
					val taken = d.outcome == DoseOutcome.TAKEN || d.outcome == DoseOutcome.MANUAL
					add(ReportCell(d.dosage?.takeIf { taken }?.let { plain(it) + " " + labels.doseUnit(d.unit) } ?: "–"))
					add(ReportCell(labels.outcome(d.outcome), strong = d.outcome == DoseOutcome.SKIPPED))
					if (notes) add(ReportCell(d.note))
				},
			)
		}
		val titles = listOfNotNull(labels.date, labels.time.takeIf { options.time }, labels.dose, labels.mark, labels.note.takeIf { notes })
		val title = listOf(item.medication.name, item.medication.strength).filter { it.isNotBlank() }.joinToString(", ")
		return ReportTable(title, titles, ordered(rows, options))
	}

	fun symptoms(entries: List<SymptomEntry>, options: ReportOptions, years: Boolean): ReportTable? {
		if (entries.isEmpty()) return null
		val rows = entries.groupBy { it.day }.toSortedMap().map { (day, list) ->
			ReportRow(listOf(ReportCell(labels.day(day, years)), ReportCell(list.joinToString(", ") { labels.symptom(it.key) + if (it.count > 1) " ×${it.count}" else "" })))
		}
		return ReportTable(labels.symptoms, listOf(labels.date, labels.symptoms), ordered(rows, options))
	}

	/**
	 * Анализы: показатели строками (по группам справочника), наборы — столбцами от старых к новым, не больше
	 * [PANELS_PER_TABLE] в таблице. Норма — у последнего значения строки; результат вне нормы выделен и помечен стрелкой.
	 */
	fun labs(source: ReportSource, panels: List<LabPanel>): List<ReportTable> =
		panels.sortedWith(compareBy({ it.date }, { it.name })).chunked(PANELS_PER_TABLE).mapNotNull { labTable(source, it) }

	private fun labTable(source: ReportSource, panels: List<LabPanel>): ReportTable? {
		val order = panels.withIndex().associate { it.value.id to it.index }
		val values = source.labValues.filter { !it.deleted && it.panelId in order }
		if (values.isEmpty()) return null
		val catalog = source.catalog
		// Один показатель в крови и в моче — разные строки
		val lines = values.groupBy { LabStats.key(it.parameterName, catalog) to it.specimen }.values.toList()
		val groupOrder = catalog?.groups?.keys?.toList().orEmpty()
		fun groupOf(line: List<LabValue>) = catalog?.find(line.first().parameterName)?.group?.takeIf { it in groupOrder }
		val groups = lines.groupBy(::groupOf).toList().sortedBy { (g, _) -> g?.let(groupOrder::indexOf) ?: Int.MAX_VALUE }
		val rows = groups.flatMap { (group, items) ->
			val head = ReportRow(listOf(ReportCell(catalog?.groupName(group, labels.language) ?: labels.otherGroup)), group = true)
			(if (groups.size > 1) listOf(head) else emptyList()) + items.map { labRow(source, it, order, panels.size) }
		}
		val dates = panels.map { p -> listOf(labels.shortDay(p.date), p.laboratory).filter { it.isNotBlank() }.joinToString("\n") }
		val title = panels.map { it.name.trim() }.filter { it.isNotEmpty() }.distinct().singleOrNull() ?: ""
		return ReportTable(title, listOf(labels.parameter, labels.norm) + dates, rows)
	}

	private fun labRow(source: ReportSource, line: List<LabValue>, order: Map<String, Int>, columns: Int): ReportRow {
		val sorted = line.sortedBy { order.getValue(it.panelId) }
		val last = sorted.last()
		val lab = source.catalog?.find(last.parameterName) ?: CatalogRules.findLab(source.references, last.parameterName, source.catalog)?.code?.let { source.catalog?.lab(it) }
		fun zones(v: LabValue) = LabZones.of(v, CatalogRules.findLab(source.references, v.parameterName, source.catalog), lab)
		fun words(v: LabValue) = LabZones.words(v, lab)
		val unit = last.unit
		val specimen = labels.specimen(LabSpecimen.of(last.specimen))
		val name = listOfNotNull(last.parameterName.trim(), unit.takeIf { it.isNotBlank() }?.let { UnitText.display(it) }, specimen).joinToString(", ")
		val norm = zones(last)?.green.let { labels.range(it?.min, it?.max, if (last.value == null) words(last) else emptyList()) }
		val cells = MutableList(columns) { ReportCell("") }
		sorted.groupBy { order.getValue(it.panelId) }.forEach { (column, list) ->
			val parts = list.map { v ->
				val verdict = LabZones.verdict(v.value, v.text, zones(v), words(v))
				val outside = verdict.zone.let { it != null && !it.isGreen }
				val number = v.value?.let { listOf(v.comparator.symbol, plain(it)).filter(String::isNotEmpty).joinToString(" ") } ?: v.text
				val arrow = when { !outside -> ""; verdict.flag == LabFlag.ABOVE -> " ↑"; verdict.flag == LabFlag.BELOW -> " ↓"; else -> " !" }
				// Единица — в названии строки; в ячейке — только если у этого набора она другая
				val own = if (v.value != null && v.unit.isNotBlank() && !v.unit.equals(unit, ignoreCase = true)) " " + UnitText.display(v.unit) else ""
				ReportCell(number + own + arrow, outside)
			}
			cells[column] = ReportCell(parts.joinToString("; ") { it.text }, parts.any { it.strong })
		}
		return ReportRow(listOf(ReportCell(name), ReportCell(norm.orEmpty())) + cells)
	}

	companion object {
		const val PANELS_PER_TABLE = 4
	}
}
