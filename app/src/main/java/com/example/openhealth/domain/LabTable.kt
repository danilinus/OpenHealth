package com.example.openhealth.domain

/**
 * Кусок текста страницы PDF: ячейка строки без больших промежутков. [x]…[right] — по горизонтали, [y] — базовая линия
 * сверху вниз, [size] — кегль, [bold] — жирный шрифт (так обычно набраны заголовки разделов).
 */
data class PdfFragment(
	val page: Int,
	val x: Float,
	val right: Float,
	val y: Float,
	val size: Float,
	val text: String,
	val bold: Boolean = false,
)

/** Строка таблицы бланка: ячейки могут быть в несколько строк текста. [section] — заголовок раздела над строкой. */
data class LabTableRow(
	val name: String,
	val result: String,
	val unit: String,
	val reference: List<String>,
	val section: String,
	/** Материал всего бланка («Анализ мочи общий» — моча): действует, если его нет в названии и разделе. */
	val material: LabSpecimen = LabSpecimen.UNKNOWN,
)

/**
 * Таблица бланка по положению текста на странице. Шапка — строка со словом «Результат» и ещё одним из «Ед.», «Норма»,
 * «Референтный интервал»; по ней видно, где колонки. Каждая ячейка колонки результата — строка таблицы; название,
 * единица и норма — куски своих колонок от этой строки до следующей: так собираются ячейки в несколько строк текста
 * («Среднее содержание гемоглобина в / эритроците (МСН)», нормы для разных возрастов). Текст в колонке названия без
 * результата рядом — заголовок раздела («Общий анализ мочи»): по нему понятно, из какого материала анализ.
 */
object LabTableReader {
	private enum class Column { NAME, RESULT, UNIT, REFERENCE, OTHER }

	private val RESULT = Regex("(?iu)^(результат|значение|result|value)")
	private val UNIT = Regex("(?iu)^(ед\\.?|единиц|unit)")
	private val REFERENCE = Regex("(?iu)(референ|норм|интервал|reference|range|границ)")
	private val NAME = Regex("(?iu)(назван|показател|наименован|исследован|тест|анализ|parameter|test|analyte)")

	private class Layout(val bounds: List<Float>, val columns: List<Column>, val headerY: Float) {
		fun column(f: PdfFragment): Column {
			val i = bounds.indexOfFirst { f.x < it }.let { if (it < 0) bounds.size else it }
			return columns[i]
		}
	}

	/** Строки таблицы или `null`, если шапки таблицы в тексте нет. */
	fun read(fragments: List<PdfFragment>): List<LabTableRow>? {
		val rows = ArrayList<LabTableRow>()
		var layout: Layout? = null
		var section = ""
		var found = false
		for ((page, onPage) in fragments.groupBy { it.page }.toSortedMap()) {
			val header = header(onPage)
			val pageLayout = header?.let { layout(it, onPage) } ?: layout?.let { Layout(it.bounds, it.columns, Float.NEGATIVE_INFINITY) }
			if (pageLayout == null) continue
			if (header != null) found = true
			layout = pageLayout
			section = readPage(onPage.filter { it.y > pageLayout.headerY + 1f && it !in header.orEmpty() }, pageLayout, section, rows)
		}
		return rows.takeIf { found }
	}

	/** Куски шапки таблицы: на одной высоте, есть «Результат» и колонка единиц или нормы. */
	private fun header(page: List<PdfFragment>): List<PdfFragment>? {
		for (result in page.filter { RESULT.containsMatchIn(it.text.trim()) }.sortedBy { it.y }) {
			val line = page.filter { kotlin.math.abs(it.y - result.y) <= result.size * 0.5f }.sortedBy { it.x }
			if (line.any { it !== result && (UNIT.containsMatchIn(it.text.trim()) || REFERENCE.containsMatchIn(it.text)) }) return line
		}
		return null
	}

	/**
	 * Колонки по шапке. Подписи в шапке бывают по центру, а значения — по левому краю, поэтому граница между соседними
	 * колонками — самый широкий просвет между ними, где текст строк таблицы почти не встречается.
	 */
	private fun layout(header: List<PdfFragment>, page: List<PdfFragment>): Layout? {
		val columns = header.map {
			val t = it.text.trim()
			when {
				RESULT.containsMatchIn(t) -> Column.RESULT
				UNIT.containsMatchIn(t) -> Column.UNIT
				REFERENCE.containsMatchIn(t) -> Column.REFERENCE
				NAME.containsMatchIn(t) -> Column.NAME
				else -> Column.OTHER
			}
		}.toMutableList()
		val cols = header.toMutableList()
		// Название — слева от результата, даже если в шапке у него нет подписи
		if (columns.first() != Column.NAME) {
			if (columns.first() == Column.RESULT) {
				cols.add(0, header.first().copy(x = 0f, right = 0f, text = ""))
				columns.add(0, Column.NAME)
			} else {
				columns[0] = Column.NAME
			}
		}
		val headerY = header.maxOf { it.y }
		// Для границ — только тело таблицы: до последнего результата (подвал ниже), без строк поперёк колонок
		val result = cols[columns.indexOf(Column.RESULT)]
		val width = result.right - result.x
		val results = page.filter { it.y > headerY + 1f && it.right > result.x - width && it.x < result.right + width && it.right - it.x < width * 3f }
		val bottom = (results.maxOfOrNull { it.y + it.size * 2f }) ?: return null
		val centers = cols.map { (it.x + it.right) / 2f }
		val body = page.filter { f -> f.y > headerY + 1f && f.y <= bottom && centers.count { it > f.x && it < f.right } < 2 }
		val bounds = (0 until cols.size - 1).map { i -> gap(cols[i], cols[i + 1], body) }
		if (bounds.zipWithNext().any { (a, b) -> a >= b }) return null
		return Layout(bounds, columns, headerY)
	}

	/** Граница между колонками [a] и [b]: середина самого длинного участка, реже всего покрытого текстом таблицы. */
	private fun gap(a: PdfFragment, b: PdfFragment, body: List<PdfFragment>): Float {
		val from = (a.x + a.right) / 2f
		val to = maxOf(from + 1f, (b.x + b.right) / 2f)
		val steps = ((to - from) / 0.5f).toInt().coerceAtLeast(1)
		val cover = IntArray(steps) { i ->
			val x = from + i * 0.5f
			body.count { x >= it.x && x <= it.right }
		}
		val least = cover.min()
		val runs = ArrayList<Pair<Int, Int>>()
		var start = -1
		for (i in 0..steps) {
			if (i < steps && cover[i] == least) {
				if (start < 0) start = i
			} else if (start >= 0) {
				runs += start to i
				start = -1
			}
		}
		// Просвет между текстом двух колонок, а не пустота у подписи колонки (короткие нормы под длинной подписью)
		val inner = runs.filter { (a, b) -> a > 0 && b < steps }
		val best = (inner.ifEmpty { runs }).maxBy { (a, b) -> b - a }
		return from + (best.first + best.second) / 2f * 0.5f
	}

	private class Cell(val lines: MutableList<PdfFragment> = ArrayList())

	private class Draft(val anchor: PdfFragment, var section: String) {
		val name = Cell()
		val unit = Cell()
		val reference = Cell()
	}

	/** Строки одной страницы в [rows]; возвращает заголовок раздела на конец страницы. */
	private fun readPage(body: List<PdfFragment>, layout: Layout, startSection: String, rows: MutableList<LabTableRow>): String {
		val sorted = body.sortedWith(compareBy({ it.y }, { it.x }))
		val anchors = sorted.filter { layout.column(it) == Column.RESULT }
		// Подвал набран мельче строк таблицы: он не заголовок раздела
		val rowSize = anchors.map { it.size }.sorted().let { if (it.isEmpty()) 0f else it[it.size / 2] }
		var section = startSection
		var current: Draft? = null
		val drafts = ArrayList<Draft>()
		var next = 0
		// Куски без строки таблицы: может быть, это верх ячейки, выровненной по центру строки (см. [adopt])
		val orphans = ArrayList<Orphan>()
		for (f in sorted) {
			// Строка таблицы начинается чуть выше базовой линии результата: единица и норма бывают набраны мельче и выше
			while (next < anchors.size && anchors[next].y - anchors[next].size * 0.6f <= f.y) {
				current = Draft(anchors[next], section).also { drafts += it }
				next++
			}
			val column = layout.column(f)
			if (column == Column.RESULT || column == Column.OTHER) continue
			val draft = current
			val cell = when (column) {
				Column.NAME -> draft?.name
				Column.UNIT -> draft?.unit
				else -> draft?.reference
			}
			if (draft != null && cell != null && belongs(f, draft, cell)) {
				cell.lines += f
			} else if (column == Column.NAME && f.size >= rowSize * 0.85f && f.text.length <= 90) {
				// Название без результата рядом — заголовок раздела; следующие строки уже не продолжают прежнюю
				orphans += Orphan(f, column, section)
				section = f.text.trim()
				current = null
			} else {
				orphans += Orphan(f, column, section)
			}
		}
		adopt(orphans, drafts)
		regroup(drafts)
		drafts.forEach { d ->
			val name = joinLines(d.name.lines)
			if (name.isNotBlank()) {
				rows += LabTableRow(name, d.anchor.text.trim(), d.unit.lines.joinToString(" ") { it.text.trim() }, d.reference.lines.map { it.text.trim() }, d.section)
			}
		}
		return section
	}

	private class Orphan(val f: PdfFragment, val column: Column, val sectionBefore: String)

	/**
	 * Ячейки по центру строки: в длинной норме или названии первая строка набрана выше результата и не попадает в строку
	 * таблицы. Такой кусок — начало ячейки следующей строки, если он вплотную над её первой строкой и тем же кеглем.
	 * Название так приклеивается, только если ячейка названия и правда сдвинута вниз от результата (иначе это заголовок
	 * раздела над строкой).
	 */
	private fun adopt(orphans: List<Orphan>, drafts: List<Draft>) {
		for (o in orphans.sortedByDescending { it.f.y }) {
			val f = o.f
			val draft = drafts.firstOrNull { it.anchor.y > f.y } ?: continue
			val cell = when (o.column) {
				Column.NAME -> draft.name
				Column.UNIT -> draft.unit
				else -> draft.reference
			}
			val first = cell.lines.firstOrNull() ?: continue
			val gap = first.y - f.y
			if (gap <= 0f || gap > maxOf(f.size, first.size) * 2.0f) continue
			if (kotlin.math.abs(f.size - first.size) > first.size * 0.1f || f.bold != first.bold) continue
			if (o.column == Column.NAME) {
				// Две строки по центру: верхняя выше результата, нижняя — ниже
				if (first.y - draft.anchor.y < first.size * 0.25f || draft.anchor.y - f.y < f.size * 0.25f) continue
				val text = f.text.trim()
				drafts.forEach { if (it.section == text) it.section = o.sectionBefore }
			}
			cell.lines.add(0, f)
		}
	}

	/**
	 * Верх ячейки по центру строки, ушедший к строке выше: последняя строка ячейки предыдущей строки таблицы на самом деле
	 * начало ячейки следующей, если та сдвинута вниз от своего результата (её первая строка ниже результата), а кусок —
	 * выше результата и вплотную над ней. Переносится столько строк, сколько у ячейки не хватает сверху до симметрии.
	 */
	private fun regroup(drafts: List<Draft>) {
		for ((upper, lower) in drafts.zipWithNext()) {
			for (pick in listOf<(Draft) -> Cell>({ it.name }, { it.unit }, { it.reference })) {
				val from = pick(upper)
				val to = pick(lower)
				while (from.lines.size > 1) {
					val first = to.lines.firstOrNull() ?: break
					val tail = from.lines.last()
					val anchor = lower.anchor
					val below = to.lines.count { it.y > anchor.y + it.size * 0.25f }
					val above = to.lines.count { it.y < anchor.y - it.size * 0.25f }
					if (below <= above) break
					if (tail.y >= anchor.y - tail.size * 0.25f || tail.y <= upper.anchor.y + tail.size * 0.25f) break
					val gap = first.y - tail.y
					if (gap <= 0f || gap > maxOf(tail.size, first.size) * 2.0f) break
					if (kotlin.math.abs(tail.size - first.size) > first.size * 0.1f) break
					from.lines.removeAt(from.lines.lastIndex)
					to.lines.add(0, tail)
				}
			}
		}
	}

	/**
	 * Кусок [f] — продолжение ячейки [cell] строки [draft]: первая строка ячейки — на высоте результата, следующие —
	 * не дальше полутора-двух строк от предыдущей и тем же кеглем (подвал «Стр. 1 из 1» сразу под таблицей набран мельче
	 * и к названию последней строки не приклеивается). Жирный текст под обычным названием — заголовок, а не продолжение.
	 */
	private fun belongs(f: PdfFragment, draft: Draft, cell: Cell): Boolean {
		val last = cell.lines.lastOrNull()
		if (last == null) return f.y - draft.anchor.y <= f.size * 1.2f
		if (f.y - last.y > maxOf(f.size, last.size) * 2.0f) return false
		if (kotlin.math.abs(f.size - last.size) > last.size * 0.1f) return false
		return !(f.bold && !last.bold)
	}

	/** Строки ячейки в одну: перенос по дефису склеивается без пробела (кроме дефиса после аббревиатуры). */
	private fun joinLines(lines: List<PdfFragment>): String = lines.fold("") { acc, f ->
		val t = f.text.trim()
		when {
			acc.isEmpty() -> t
			// Перенос слова по дефису; после аббревиатуры («ЛПНП-холестерин») дефис — часть названия
			acc.endsWith("-") && t.firstOrNull()?.isLowerCase() == true &&
				acc.dropLast(1).takeLastWhile { it.isLetter() }.any { it.isLowerCase() } -> acc.dropLast(1) + t
			acc.endsWith("-") && t.firstOrNull()?.isLowerCase() == true -> acc + t
			else -> "$acc $t"
		}
	}.replace(Regex("\\s+"), " ").trim()
}
