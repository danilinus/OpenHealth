package com.example.openhealth.domain

/** Слово, найденное на картинке: текст и рамка в точках картинки (y растёт вниз). */
data class OcrWord(val text: String, val left: Float, val right: Float, val top: Float, val bottom: Float) {
	val height: Float get() = bottom - top
	val middle: Float get() = (top + bottom) / 2f
}

/**
 * Раскладка слов картинки бланка в строки и ячейки — как у PDF с текстом: слова на одной высоте — строка, широкий
 * промежуток между словами — граница ячейки (колонки таблицы). Фрагменты ([PdfFragment]) идут в тот же разбор таблицы.
 */
object OcrLayout {
	/** Промежуток шире стольких высот строки — другая ячейка (между словами одной ячейки — около трети высоты). */
	private const val CELL_GAP = 1.0f

	private val ARROWS = setOf("1", "|", "t", "T", "l", "I", "J", "↑", "↓", "!")
	private val NUMBER = Regex("""^[<>≤≥]?\d+[.,]\d+$""")

	/**
	 * Единица, прочитанная латинскими буквами-двойниками («r/n», «MMonb/n»): OCR путает «г» и «r», «л» и «n». Если так
	 * написанная единица неизвестна, а кириллицей — известна, берётся кириллица.
	 */
	fun cyrillicUnit(text: String): String? {
		if (text.none { it in LOOKALIKE }) return null
		val fixed = text.map { LOOKALIKE[it] ?: it }.joinToString("")
		return fixed.takeIf { LabUnits.find(text) == null && LabUnits.find(fixed) != null }
	}

	private val LOOKALIKE = mapOf(
		'a' to 'а', 'b' to 'ь', 'c' to 'с', 'e' to 'е', 'k' to 'к', 'm' to 'м', 'n' to 'л', 'o' to 'о', 'p' to 'р',
		'r' to 'г', 'u' to 'и', 'x' to 'х', 'y' to 'у', 'A' to 'А', 'B' to 'В', 'C' to 'С', 'E' to 'Е', 'H' to 'Н',
		'K' to 'К', 'M' to 'М', 'O' to 'О', 'P' to 'Р', 'T' to 'Т', 'X' to 'Х',
	)

	fun cells(words: List<OcrWord>, page: Int = 1): Pair<List<List<String>>, List<PdfFragment>> {
		if (words.isEmpty()) return emptyList<List<String>>() to emptyList()
		// Строка — слова, которые перекрываются по высоте больше чем на 60% меньшей рамки. Слабее нельзя: норма в две
		// строки, выровненная по центру ячейки, сидит между строками таблицы и прилипла бы к соседней
		val lines = ArrayList<MutableList<OcrWord>>()
		fun overlap(line: List<OcrWord>, w: OcrWord): Float {
			val top = line.map { it.top }.sorted()[line.size / 2]
			val bottom = line.map { it.bottom }.sorted()[line.size / 2]
			val common = minOf(bottom, w.bottom) - maxOf(top, w.top)
			return common / minOf(bottom - top, w.height).coerceAtLeast(1f)
		}
		for (w in words.sortedBy { it.middle }) {
			val line = lines.takeLast(3).filter { overlap(it, w) >= 0.6f }.maxByOrNull { overlap(it, w) }
			if (line != null) line += w else lines += mutableListOf(w)
		}
		lines.sortBy { l -> l.map { it.middle }.average() }
		val texts = ArrayList<List<String>>()
		val fragments = ArrayList<PdfFragment>()
		for (line in lines) {
			val sorted = line.sortedBy { it.left }
			val height = sorted.map { it.height }.sorted()[sorted.size / 2]
			val base = sorted.map { it.bottom }.sorted()[sorted.size / 2]
			val cells = ArrayList<MutableList<OcrWord>>()
			for (w in sorted) {
				val cell = cells.lastOrNull()?.takeIf { w.left - it.last().right <= height * CELL_GAP }
				if (cell != null) cell += w else cells += mutableListOf(w)
			}
			// Стрелка «↑» / «↓» после результата читается как «1», «|», «t»: отдельный такой знак после числа — не цифра
			cells.forEach { c ->
				if (c.size >= 2 && c.last().text in ARROWS && NUMBER.matches(c[c.size - 2].text)) c.removeAt(c.lastIndex)
			}
			texts += cells.map { c -> c.joinToString(" ") { it.text } }
			cells.forEach { c ->
				// Рамка слова — от верха заглавных до низа строчных, это около трёх четвертей кегля: размер для разбора
				// таблицы (допуски строк и ячеек) считаем как у PDF, по кеглю
				fragments += PdfFragment(page, c.first().left, c.last().right, base, height / 0.75f, c.joinToString(" ") { it.text })
			}
		}
		return texts to fragments
	}
}
