package com.example.openhealth.domain

import java.math.BigDecimal
import java.time.LocalDate

/**
 * Строка бланка, распознанная как значение анализа. [name] — как в справочнике, если параметр найден ([catalogCode]),
 * иначе как в бланке; [source] — исходная строка бланка для проверки. [comparator] — в бланке «< 0,5» или «> 90»:
 * число — граница, а не точный результат. [text] — результат не числом («отрицательно»), тогда [value] — `null`.
 * [specimen] — материал (моча, сыворотка) по разделу бланка или названию.
 */
data class RecognizedValue(
	val name: String,
	val value: BigDecimal?,
	val unit: String,
	val refMin: BigDecimal?,
	val refMax: BigDecimal?,
	val source: String,
	val catalogCode: String? = null,
	val comparator: LabComparator = LabComparator.EXACT,
	val text: String = "",
	val specimen: LabSpecimen = LabSpecimen.UNKNOWN,
	/** Норма как в бланке, если она не одна или словами («не обнаружено»): показывается при проверке. */
	val refText: String = "",
	/** Норма словами — допустимые результаты («соломенно-жёлтый», «жёлтый»). */
	val refWords: List<String> = emptyList(),
	/** Настораживающие зоны из шкалы уровней бланка ([LabReferenceText.levels]), изнутри наружу; норма — [refMin]…[refMax]. */
	val refOuter: List<ReferenceRange> = emptyList(),
	/** У показателя нет нормы ([LabValue.noNorm]): отмечает человек при правке. */
	val noNorm: Boolean = false,
) {
	/** В бланке граница («< 0,5»), а не точное число. */
	val approximate: Boolean get() = comparator != LabComparator.EXACT
}

/** Бланк целиком: дата взятия биоматериала и лаборатория, если нашлись, значения по порядку бланка. */
data class LabReport(
	val date: LocalDate?,
	val laboratory: String?,
	val values: List<RecognizedValue>,
	/** Строки, похожие на значения, которые разобрать не удалось: показываются без галочки, человек решит сам. */
	val skipped: List<SkippedLine> = emptyList(),
)

/** Нераспознанная строка бланка: [text] — как в бланке, [name] — догадка о названии параметра (может быть пустой). */
data class SkippedLine(val text: String, val name: String)

/**
 * Сборка значений бланка: параметр в одном материале — один раз. Такой же результат ещё раз (повтор на второй странице)
 * отбрасывается, другой — уходит в [repeated]: его видно среди нераспознанных строк, решает человек.
 */
internal class LabValueMerge {
	private val byKey = LinkedHashMap<String, RecognizedValue>()
	val repeated = ArrayList<SkippedLine>()
	val values: List<RecognizedValue> get() = byKey.values.toList()

	fun add(value: RecognizedValue) {
		val first = byKey.putIfAbsent((value.catalogCode ?: ReferenceCatalog.normalize(value.name)) + "|" + value.specimen.code, value) ?: return
		val same = first.text.equals(value.text, ignoreCase = true) && (first.value == value.value ||
			(first.value != null && value.value != null && first.value.compareTo(value.value) == 0))
		if (!same) repeated += SkippedLine(value.source, value.name)
	}
}

/**
 * Разбор текста бланка анализов (PDF с текстовым слоем) в значения набора. Строка — ячейки таблицы слева направо
 * (их разделяют широкие пробелы в PDF); если ячейка одна, строка разбирается по словам. Значение — первая ячейка
 * с числом после названия; дальше единица и норма в любом порядке: «130 - 160», «3,9–6,1», «< 5,2», «до 15», «> 90».
 * Строки без числового результата («отрицательно»), шапки, подвалы, даты и нормы для групп («Женщины: 120 - 150»)
 * пропускаются. Результат всегда проверяет человек: разбор не угадывает, а отбрасывает сомнительное.
 */
object LabReportParser {
	private const val NUM = """\d+(?:[.,]\d+)?"""
	/** Ячейка результата: «128», «< 0,5», «18 ↑ H», «0,03/+-», «10 ±» и «20(+-)» (число со знаком «±» — сомнительный результат). */
	private val VALUE_CELL = Regex("""^([<>≤≥±]?)\s*($NUM)\s*(/?\s*\(?\s*(?:\+\s*/?\s*-|±)\s*\)?)?\s*[↑↓*!]{0,2}\s*(?:[HLhl]|[НВнв])?$""")
	/** Норма, записанная в ячейке единицы: «Ед/мкл <500», «мг/л 0 - 5». */
	private val UNIT_WITH_RANGE = Regex("""^(.*?\p{L}.*?)\s+((?:<=|>=|[<>≤≥]|до\s|от\s)\s*$NUM.*|$NUM\s*(?:-|–|—)\s*$NUM.*)$""", RegexOption.IGNORE_CASE)
	private val VALUE_TOKEN = Regex("""^([<>≤≥]?)($NUM)[↑↓*!]{0,2}$""")
	private val RANGE_BOTH = Regex("""(?<![\d.,^*])($NUM)\s*(?:-|–|—|\.\.\.?|…)\s*($NUM)(?![\d^*])""")
	private val RANGE_MAX = Regex("""(?:<=|<|≤|до|менее|ниже)\s*($NUM)""", RegexOption.IGNORE_CASE)
	private val RANGE_MIN = Regex("""(?:>=|>|≥|от|более|выше)\s*($NUM)""", RegexOption.IGNORE_CASE)
	private val FLAGS = Regex("""(?iu)(выше нормы|ниже нормы|в норме|повышен[оа]?|понижен[оа]?|[↑↓!])""")
	private val UNIT_TOKEN = Regex("""^[%‰]$|^(?=.*[\p{L}/%])[\p{L}µμ×*^/%‰\d⁰-⁹¹²³.,]{1,16}$""")
	private val DATE = Regex("""(\d{2})[./](\d{2})[./](\d{4})""")
	private val NUMBERING = Regex("""^\s*\d{1,3}[.)]\s+""")
	/** Результаты словом: отрицательно / положительно / (не) обнаружено / следы / 1+…4+ / норма? нет — норма не результат. */
	private val QUALITATIVE = Regex(
		"""(?iu)(отрицательн(?:о|ый|ая)|положительн(?:о|ый|ая)|не\s+обнаружен[оыа]?|обнаружен[оыа]?|следы|сомнительн(?:о|ый)|[1-4]\s?\+{1,4}|\+{1,4}|negative|positive|not\s+detected|detected)""",
	)

	/**
	 * Слова шапки, подвала и пояснений: строка с ними не значение анализа. Слово сравнивается с началом слова строки
	 * («пол» — только отдельным словом, чтобы не отбросить «Аполипопротеин»).
	 */
	private val STOP_WORDS = Regex(
		"(?<![\\p{L}])(дата|пол|фио|тел|врач|время|номер|адрес|заказ|инн|огрн|норма|нормы)(?![\\p{L}])|" +
			"(?<![\\p{L}])(пациент|рожд|возраст|страниц|лиценз|мужчин|женщин|дет[иея]|беремен|референс|интервал|" +
			"исследовани|результат|единиц|комментар|подпис|лаборант|бланк|выдан)",
		RegexOption.IGNORE_CASE,
	)
	private val STOP_MARKS = listOf("http", "www", "@", "№", "стр.", "ф.и.о")

	/** Известные сети лабораторий (публичные названия): подставляются в поле «Лаборатория». */
	private val LABORATORIES = listOf(
		"Инвитро" to listOf("инвитро", "invitro"),
		"Гемотест" to listOf("гемотест", "gemotest"),
		"KDL" to listOf("kdl", "кдл"),
		"Хеликс" to listOf("хеликс", "helix"),
		"CMD" to listOf("cmd", "цмд"),
		"Ситилаб" to listOf("ситилаб", "citilab"),
		"Синэво" to listOf("синэво", "synevo"),
		"Lab4U" to listOf("lab4u"),
		"ДНКОМ" to listOf("днком", "dnkom"),
		"ЛабКвест" to listOf("лабквест", "labquest"),
	)

	/**
	 * Бланк по строкам [lines]; если есть положение текста [fragments] и в нём нашлась таблица с шапкой, значения
	 * берутся из таблицы (ячейки в несколько строк, разделы, нормы по возрасту). [sex] — пол из профиля, если в
	 * бланке не указан.
	 */
	fun parse(
		lines: List<List<String>>,
		catalog: ReferenceCatalog? = null,
		fragments: List<PdfFragment> = emptyList(),
		sex: Sex = Sex.UNSPECIFIED,
	): LabReport {
		val texts = lines.map { it.joinToString(" ") }
		val date = findDate(texts)
		val patient = findPatient(lines, date).let { if (it.sex == Sex.UNSPECIFIED) it.copy(sex = sex) else it }
		val values = LabValueMerge()
		val material = LabSpecimen.ofDocument(texts)
		val table = fragments.takeIf { it.isNotEmpty() }?.let { LabTableReader.read(it) }?.map { it.copy(material = material) }
		val tableSkipped = ArrayList<SkippedLine>()
		table?.let(::withPairUnits)?.forEach { (row, hint) ->
			val value = fromRow(row, catalog, patient, hint)
			if (value != null) values.add(value) else skippedRow(row)?.let(tableSkipped::add)
		}
		val skipped = if (values.values.isEmpty()) {
			val lineSkipped = ArrayList<SkippedLine>()
			for (cells in lines) {
				val value = parseLine(cells, catalog, material)
				if (value != null) values.add(value) else skippedLine(cells)?.let(lineSkipped::add)
			}
			lineSkipped
		} else {
			tableSkipped
		}
		return LabReport(date, findLaboratory(texts), values.values, (skipped + values.repeated).distinctBy { it.text }.take(MAX_SKIPPED))
	}

	private const val MAX_SKIPPED = 40

	/** Строка таблицы с названием и результатом, которая не разобралась: её стоит показать человеку. */
	internal fun skippedRow(row: LabTableRow): SkippedLine? {
		val name = cleanName(row.name, maxLength = 120) ?: return null
		if (row.result.isBlank()) return null
		val text = listOf(row.name, row.result, row.unit, row.reference.joinToString(" ")).filter { it.isNotBlank() }.joinToString(" ")
		return SkippedLine(text.replace(Regex("\\s+"), " ").trim(), name)
	}

	/**
	 * Строка без таблицы: похожа на значение, если в ней есть слово и число и нет слов шапки и подвала (даты, ФИО,
	 * адреса). Название — текст до первого числа.
	 */
	private fun skippedLine(cells: List<String>): SkippedLine? {
		val text = cells.joinToString(" ").replace(Regex("\\s+"), " ").trim()
		if (text.length !in 4..160 || text.none { it.isDigit() } || text.count { it.isLetter() } < 2) return null
		val lower = text.lowercase()
		if (STOP_MARKS.any { lower.contains(it) } || STOP_WORDS.containsMatchIn(text) || DATE.containsMatchIn(text)) return null
		val head = text.takeWhile { !it.isDigit() }
		return SkippedLine(text, cleanName(head).orEmpty())
	}

	/**
	 * Строки с подсказкой единицы для пар «Лимфоциты%» и «Лимфоциты» в бланке без единиц: строка со знаком «%» — доля,
	 * строка с тем же названием без знака — абсолютное число. Подсказка нужна только для выбора параметра справочника.
	 */
	internal fun withPairUnits(rows: List<LabTableRow>): List<Pair<LabTableRow, String>> {
		fun norm(row: LabTableRow) = ReferenceCatalog.normalize(row.name).replace(",", "")
		val percents = rows.map(::norm).filter { it.endsWith("%") }.map { it.removeSuffix("%").trim() }.toSet()
		return rows.map { row ->
			val name = norm(row)
			row to when {
				name.endsWith("%") -> "%"
				name in percents -> "×10⁹/л"
				else -> ""
			}
		}
	}

	/** Норма и единица, если единица записана после нормы: «1,5-4 10^9 л» → «1,5-4» и «×10⁹/л». */
	private fun splitReferenceUnit(text: String): Pair<String, String>? {
		val range = RANGE_BOTH.find(text) ?: RANGE_MAX.find(text) ?: RANGE_MIN.find(text) ?: return null
		val unit = LabUnits.find(text.substring(range.range.last + 1).trim(' ', '(', ')', ',', ';', '\n')) ?: return null
		return text.substring(0, range.range.last + 1).trim() to unit.symbol
	}

	/**
	 * Значение из строки таблицы бланка или `null`, если это не значение анализа. [unitHint] — предполагаемая единица для
	 * выбора параметра, если в бланке её нет ни в своей колонке, ни рядом с нормой.
	 */
	fun fromRow(row: LabTableRow, catalog: ReferenceCatalog?, patient: LabPatient = LabPatient(), unitHint: String = ""): RecognizedValue? {
		val name = cleanName(row.name, maxLength = 120) ?: return null
		val result = row.result.trim()
		if (result.isEmpty()) return null
		val specimen = LabSpecimen.ofRow(name, row.section, row.material)
		// Норма бывает дописана к единице («Ед/мкл <500»): единица — отдельно, норма — к нормам
		val unitSplit = UNIT_WITH_RANGE.matchEntire(row.unit.trim())
		// …или единица — к норме, а своей колонки у неё нет («1,5-4 10^9 л»)
		val refUnits = row.reference.map(::splitReferenceUnit)
		// или в названии («Альбумин, г/л»); незнакомая единица («моль/л» с опечаткой) уступает единице нормы
		val columnUnit = unitOf(unitSplit?.groupValues?.get(1) ?: row.unit)
		val unit = columnUnit.takeIf { LabUnits.find(it) != null }
			?: refUnits.firstNotNullOfOrNull { it?.second }
			?: columnUnit.ifEmpty { LabUnits.find(name.substringAfterLast(',', ""))?.symbol.orEmpty() }
		// Раздел «физико-химические свойства» мочи — тест-полоска: у эритроцитов и лейкоцитов там свои параметры и нормы
		val strip = specimen == LabSpecimen.URINE && URINE_STRIP.containsMatchIn(row.section) && !URINE_SEDIMENT.containsMatchIn(row.section)
		val isText = VALUE_CELL.matchEntire(result) == null
		val lab = catalog?.let { c -> (if (strip) findStrip(name, c) else null) ?: findInCatalog(name, c, specimen, unit.ifEmpty { unitHint }, isText) }
		val shownName = lab?.name("ru") ?: withSpecimen(name, specimen)
		val reference = row.reference.mapIndexed { i, ref -> refUnits[i]?.first ?: ref }.filter { it.isNotBlank() }.ifEmpty { listOfNotNull(unitSplit?.groupValues?.get(2)) }
		// Шкала уровней («оптимальный / выше оптимального / … / очень высокий»): первый уровень — норма, остальные — зоны
		val levels = LabReferenceText.levels(reference)
		val range = levels?.green?.let { LabRange(it.min, it.max) } ?: LabReferenceText.choose(reference, patient)
		val refText = reference.joinToString("\n").takeIf { range == null || reference.size > 1 }.orEmpty()
		val source = listOf(row.name, row.result, row.unit, reference.joinToString(" ")).filter { it.isNotBlank() }.joinToString(" ")
		val number = VALUE_CELL.matchEntire(result)
		if (number != null) {
			return RecognizedValue(
				name = shownName,
				value = number(number.groupValues[2]) ?: return null,
				unit = unit,
				refMin = range?.min,
				refMax = range?.max,
				source = source,
				catalogCode = lab?.code,
				comparator = if (number.groupValues[3].isNotBlank()) LabComparator.TRACE else LabComparator.of(number.groupValues[1]),
				specimen = specimen,
				refText = refText,
				refOuter = levels?.outer.orEmpty(),
			)
		}
		// Результат не числом: «соломенный», «не обнаружены», «+-»; норма словами «не обнаружено» — до 0
		if (result.length > 40 || result.none { it.isLetterOrDigit() || it == '+' || it == '±' || it == '-' }) return null
		// Норма перечнем слов («соломенно-жёлтый, жёлтый») — допустимые результаты
		val words = if (range == null) LabQualitative.words(reference.joinToString(", ")).orEmpty() else emptyList()
		return RecognizedValue(
			shownName, null, unit.takeIf { LabQualitative.of(result) != null }.orEmpty(), range?.min, range?.max, source, lab?.code,
			text = result, specimen = specimen, refText = refText.takeIf { words.isEmpty() }.orEmpty(), refWords = words,
		)
	}

	/** Единица бланка: известная — в принятом написании, иначе как есть (если похожа на единицу). */
	private fun unitOf(text: String): String {
		val t = text.trim().replace(Regex("\\s+"), " ")
		if (t.isEmpty()) return ""
		LabUnits.find(t)?.let { return it.symbol }
		OcrLayout.cyrillicUnit(t)?.let { fixed -> LabUnits.find(fixed)?.let { return it.symbol } }
		return t.takeIf { it.length <= 20 && it.any { c -> c.isLetter() || c == '%' } }.orEmpty()
	}

	/** Материал в названии, если его там нет и это не кровь: «Эритроциты» из анализа мочи — «Эритроциты (моча)». */
	private fun withSpecimen(name: String, specimen: LabSpecimen): String =
		if (specimen == LabSpecimen.UNKNOWN || specimen.isBlood || LabSpecimen.detect(name) == specimen) name else "$name (${if (UiLanguage.isRussian) specimen.ru else specimen.code})"

	private val SEX_AFTER_LABEL = Regex("(?iu)(?<!\\p{L})пол(?!\\p{L})\\s*:?\\s*(муж[а-яё]*|жен[а-яё]*|male|female|m|f|м|ж)(?!\\p{L})")
	private val SEX_CELL = Regex("(?iu)^(мужской|женский|male|female)$")
	private val AGE_LABEL = Regex("(?iu)возраст\\S*\\s*:?\\s*(\\d{1,3})\\s*(?:лет|года?|г\\.)(?:\\s*(\\d{1,2})\\s*мес)?")
	private val AGE_CELL = Regex("(?iu)^(\\d{1,3})\\s*(?:лет|года?)(?:\\s+(\\d{1,2})\\s*мес[а-яё]*\\.?)?$")

	/**
	 * Пол и возраст пациента из шапки: «Пол: Муж», ячейка «Мужской», «Возраст: 23 года», ячейка «19 лет 8 месяцев»;
	 * если возраста нет — по дате рождения (строка с «рожд» или дата рядом с полом) на дату [date].
	 */
	fun findPatient(lines: List<List<String>>, date: LocalDate?): LabPatient {
		var sex = Sex.UNSPECIFIED
		var age: BigDecimal? = null
		var birth: LocalDate? = null
		for (cells in lines) {
			val line = cells.joinToString(" ")
			var sexHere = false
			if (sex == Sex.UNSPECIFIED) {
				val word = SEX_AFTER_LABEL.find(line)?.groupValues?.get(1) ?: cells.firstOrNull { SEX_CELL.matches(it.trim()) }?.trim()
				if (word != null) {
					sex = if (word.lowercase().let { it.startsWith("м") || it == "male" || it == "m" }) Sex.MALE else Sex.FEMALE
					sexHere = true
				}
			}
			if (age == null) {
				val m = AGE_LABEL.find(line) ?: cells.firstNotNullOfOrNull { AGE_CELL.matchEntire(it.trim()) }
				if (m != null) {
					val months = m.groupValues[2].toIntOrNull() ?: 0
					age = BigDecimal(m.groupValues[1]).add(BigDecimal(months).divide(BigDecimal(12), 2, java.math.RoundingMode.DOWN))
				}
			}
			if (birth == null && (line.contains("рожд", ignoreCase = true) || sexHere)) {
				birth = DATE.find(line)?.let { m ->
					runCatching { LocalDate.of(m.groupValues[3].toInt(), m.groupValues[2].toInt(), m.groupValues[1].toInt()) }.getOrNull()
				}
			}
		}
		if (age == null && birth != null && date != null && birth!! < date) {
			age = BigDecimal(java.time.Period.between(birth, date).years)
		}
		return LabPatient(sex, age)
	}

	/** Значение из одной строки бланка или `null`, если это не значение анализа. */
	fun parseLine(cells: List<String>, catalog: ReferenceCatalog? = null, material: LabSpecimen = LabSpecimen.UNKNOWN): RecognizedValue? {
		val parts = cells.map { it.trim() }.filter { it.isNotEmpty() }
		if (parts.isEmpty()) return null
		val source = parts.joinToString(" ")
		qualitative(parts, catalog, material)?.let { return it }
		growth(source, catalog)?.let { return it }
		if (!source.any { it.isDigit() }) return null
		val split = byCells(parts) ?: byWords(source) ?: return null
		val name = cleanName(split.name) ?: return null
		val rest = parseRest(split.rest, strict = split.strict) ?: return null
		val value = number(split.number) ?: return null
		val specimen = LabSpecimen.ofRow(name, "", material)
		val lab = catalog?.let { findInCatalog(name, it, specimen, rest.unit) }
		return RecognizedValue(
			name = lab?.name("ru") ?: withSpecimen(name, specimen),
			value = value,
			unit = rest.unit,
			refMin = rest.min,
			refMax = rest.max,
			source = source,
			catalogCode = lab?.code,
			comparator = LabComparator.of(split.sign),
			specimen = specimen,
		)
	}

	/**
	 * Результат словом: «HBsAg — отрицательно», «Белок в моче — не обнаружено», «Кетоны — 1+». Берётся, только если
	 * слово из известного списка и название похоже на параметр: случайный текст бланка так не попадёт.
	 */
	private fun qualitative(parts: List<String>, catalog: ReferenceCatalog?, material: LabSpecimen): RecognizedValue? {
		// Только ячейка сразу за названием: слово дальше — это норма («Глюкоза | 5,4 | ммоль/л | отрицательно»)
		if (parts.size < 2) return null
		val word = QUALITATIVE.matchEntire(parts[1].trim()) ?: return null
		val name = cleanName(parts[0]) ?: return null
		val specimen = LabSpecimen.ofRow(name, "", material)
		val lab = catalog?.let { findInCatalog(name, it, specimen) }
		return RecognizedValue(lab?.name("ru") ?: withSpecimen(name, specimen), null, "", null, null, parts.joinToString(" "), lab?.code, text = word.value.lowercase(), specimen = specimen)
	}

	private val GROWTH = Regex("(?iu)^(.{3,60}?)\\s+(роста не дал[оаи]?|рост[а]? не (?:обнаружен[оа]?|выявлен[оа]?)|роста нет)\\.?$")

	/** Посев без роста: «Посев мочи роста не дал» — результат словами в одной строке. */
	private fun growth(line: String, catalog: ReferenceCatalog?): RecognizedValue? {
		val m = GROWTH.matchEntire(line.trim()) ?: return null
		val name = cleanName(m.groupValues[1].replace(Regex("^\\d{1,3}\\s+"), "")) ?: return null
		val specimen = LabSpecimen.detect(name)
		val lab = catalog?.let { findInCatalog(name, it, specimen) }
		return RecognizedValue(lab?.name("ru") ?: name, null, "", null, null, line, lab?.code, text = m.groupValues[2].lowercase(), specimen = specimen)
	}

	private class Split(val name: String, val sign: String, val number: String, val rest: String, val strict: Boolean)

	/** По ячейкам таблицы: значение — первая ячейка (после названия), которая целиком число. */
	private fun byCells(parts: List<String>): Split? {
		if (parts.size < 2) return null
		for (i in 1 until parts.size) {
			val m = VALUE_CELL.matchEntire(parts[i]) ?: continue
			val sign = if (m.groupValues[3].isNotBlank()) "±" else m.groupValues[1]
			return Split(parts.subList(0, i).joinToString(" "), sign, m.groupValues[2], parts.drop(i + 1).joinToString(" "), strict = false)
		}
		return null
	}

	/** По словам: первое число, после которого остаток — единица и (или) норма; так «CA 19-9 12,5 Ед/мл» даёт 12,5. */
	private fun byWords(line: String): Split? {
		val tokens = line.split(Regex("\\s+"))
		for (i in 1 until tokens.size) {
			val m = VALUE_TOKEN.matchEntire(tokens[i]) ?: continue
			val name = tokens.subList(0, i).joinToString(" ")
			val rest = tokens.drop(i + 1).joinToString(" ")
			if (parseRest(rest, strict = true) == null) continue
			return Split(name, m.groupValues[1], m.groupValues[2], rest, strict = true)
		}
		return null
	}

	private class Rest(val unit: String, val min: BigDecimal?, val max: BigDecimal?)

	/**
	 * Единица и норма после значения. [strict] — строка без ячеек: остаток должен целиком состоять из единицы и нормы,
	 * иначе число было частью названия.
	 */
	private fun parseRest(text: String, strict: Boolean): Rest? {
		var rest = FLAGS.replace(text, " ")
		var min: BigDecimal? = null
		var max: BigDecimal? = null
		val both = RANGE_BOTH.find(rest)
		if (both != null) {
			min = number(both.groupValues[1])
			max = number(both.groupValues[2])
			rest = rest.removeRange(both.range)
		} else {
			RANGE_MAX.find(rest)?.let { max = number(it.groupValues[1]); rest = rest.removeRange(it.range) }
			RANGE_MIN.find(rest)?.let { min = number(it.groupValues[1]); rest = rest.removeRange(it.range) }
		}
		if (min != null && max != null && min!! > max!!) return null
		val tokens = rest.split(Regex("\\s+")).filter { it.isNotBlank() && it !in setOf("-", "–", "—", ":") }
		val known = (LabUnits.find(tokens.joinToString(" ")) ?: tokens.firstNotNullOfOrNull { LabUnits.find(it) })?.symbol
		val unit = known ?: tokens.firstOrNull()?.takeIf { UNIT_TOKEN.matches(it) }.orEmpty()
		if (strict) {
			// Без ячеек всё, кроме единицы, должно уйти в норму: лишний текст — не та строка
			val leftover = if (LabUnits.find(tokens.joinToString(" ")) != null) emptyList() else tokens.filterNot { it == unit || LabUnits.find(it) != null }
			if (leftover.isNotEmpty()) return null
		}
		return Rest(unit, min, max)
	}

	/** Название без нумерации, точек-заполнителей и двоеточия; `null` — это не название параметра. */
	private fun cleanName(raw: String, maxLength: Int = 80): String? {
		val name = NUMBERING.replace(raw, "").replace(Regex("\\.{2,}"), " ").trim().trimEnd(':', '-', '–', ' ').replace(Regex("\\s+"), " ")
		if (name.count { it.isLetter() } < 2 || name.length > maxLength) return null
		val lower = name.lowercase()
		if (STOP_MARKS.any { lower.contains(it) } || STOP_WORDS.containsMatchIn(name)) return null
		if (DATE.containsMatchIn(name)) return null
		return name
	}

	/**
	 * Параметр справочника по названию, по сокращению в скобках («Гемоглобин (HGB)»), по названию без скобок или до
	 * запятой («СОЭ (метод …), венозная кровь»). Значение из мочи (кала…) связывается только с параметром того же
	 * материала: сначала ищется «Эритроциты (моча)», и «Эритроциты» крови ему не подходят. Единица [unit] бланка, которая
	 * не переводится в единицу справочника, — другой параметр: «Лимфоциты (LYMPH)» в ×10⁹/л — не «Лимфоциты, %».
	 */
	private fun findInCatalog(
		name: String,
		catalog: ReferenceCatalog,
		specimen: LabSpecimen = LabSpecimen.UNKNOWN,
		unit: String = "",
		text: Boolean = false,
	): CatalogLab? {
		val other = specimen != LabSpecimen.UNKNOWN && !specimen.isBlood
		val names = if (other) listOf(withSpecimen(name, specimen), name).distinct() else listOf(name)
		return LabNameMatch.pick(names, catalog, specimen, unit, text)
	}

	private val URINE_STRIP = Regex("(?iu)физико|химич|тест-?полоск|полоск|dipstick")
	private val URINE_SEDIMENT = Regex("(?iu)микроскоп|осад|sediment")

	/** Вариант «(тест-полоска)» параметра мочи: «Эритроциты в моче» → «Эритроциты в моче (тест-полоска)». */
	private fun findStrip(name: String, catalog: ReferenceCatalog): CatalogLab? {
		val bare = name.replace(Regex("\\(.*?\\)"), " ").trim().replace(Regex("\\s+"), " ")
		return listOf(name, bare, withSpecimen(bare, LabSpecimen.URINE)).distinct()
			.firstNotNullOfOrNull { catalog.find("$it (тест-полоска)") }
	}

	/** Дата взятия биоматериала (или регистрации заказа); дату рождения и прочие даты не берёт. */
	fun findDate(lines: List<String>): LocalDate? {
		val preferred = listOf("взят", "забор", "сбор", "биоматериал")
		val fallback = listOf("регистрац", "поступ", "выполн", "заказ")
		fun search(keys: List<String>): LocalDate? = lines.firstNotNullOfOrNull { line ->
			val lower = line.lowercase()
			if (keys.none { lower.contains(it) } || lower.contains("рожд")) return@firstNotNullOfOrNull null
			DATE.find(line)?.let { m ->
				runCatching { LocalDate.of(m.groupValues[3].toInt(), m.groupValues[2].toInt(), m.groupValues[1].toInt()) }.getOrNull()
			}
		}
		return search(preferred) ?: search(fallback)
	}

	/** Лаборатория: известная сеть по названию, иначе название в кавычках из строки со словом «лаборатория». */
	fun findLaboratory(lines: List<String>): String? {
		val text = lines.joinToString(" ").lowercase()
		LABORATORIES.firstOrNull { (_, keys) -> keys.any { key -> Regex("(?<![\\p{L}\\d])${Regex.escape(key)}(?![\\p{L}\\d])").containsMatchIn(text) } }
			?.let { return it.first }
		return lines.firstNotNullOfOrNull { line ->
			if (!line.contains("лаборатор", ignoreCase = true)) return@firstNotNullOfOrNull null
			QUOTED.find(line)?.groupValues?.get(1)?.trim()?.takeIf { it.length in 3..60 }
		}
	}

	private val QUOTED = Regex("[«\"„]([^«»\"“”]+)[»\"“]")

	private fun number(text: String): BigDecimal? = text.replace(',', '.').toBigDecimalOrNull()
}
