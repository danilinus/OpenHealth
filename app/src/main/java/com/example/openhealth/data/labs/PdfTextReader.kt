package com.example.openhealth.data.labs

import android.content.Context
import com.example.openhealth.domain.PdfFragment
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Текстовый слой PDF на устройстве (без распознавания картинок): строки страницы сверху вниз, каждая — ячейки слева
 * направо. Ячейки разделяет широкий промежуток между символами (колонки таблицы бланка), обычный пробел — внутри ячейки.
 * Файл никуда не отправляется.
 */
object PdfTextReader {
	sealed interface Result {
		/** Текст есть: строки с ячейками и те же ячейки с положением на странице (для таблиц). */
		data class Text(val lines: List<List<String>>, val fragments: List<PdfFragment> = emptyList()) : Result

		/** Текста нет — скан или фото, сохранённые в PDF. */
		data object NoText : Result

		/** Текст есть, но без таблицы символов (шрифты без Unicode): читается мусором. */
		data object Unreadable : Result

		/** Файл под паролем. */
		data object Protected : Result

		/** Не PDF или файл повреждён. */
		data object Failed : Result
	}

	/** Больше страниц у бланка не бывает; длинный документ — не бланк, читается только начало. */
	private const val MAX_PAGES = 30

	suspend fun read(context: Context, file: File): Result = withContext(Dispatchers.IO) {
		PDFBoxResourceLoader.init(context.applicationContext)
		try {
			PDDocument.load(file).use { document ->
				val stripper = CellStripper().apply {
					sortByPosition = true
					endPage = MAX_PAGES
				}
				stripper.getText(document)
				stripper.flush()
				classify(stripper.lines, stripper.fragments)
			}
		} catch (e: InvalidPasswordException) {
			Result.Protected
		} catch (e: Exception) {
			Result.Failed
		}
	}

	private fun classify(lines: List<List<String>>, fragments: List<PdfFragment>): Result {
		val text = lines.joinToString("") { it.joinToString("") }.filterNot { it.isWhitespace() }
		if (text.length < 10) return Result.NoText
		// Символы без Unicode (U+FFFD, частная область, управляющие) или почти нет букв — шрифт без таблицы символов
		val broken = text.count { it == '\uFFFD' || it in '\uE000'..'\uF8FF' || it.isISOControl() }
		val letters = text.count { it.isLetter() }
		if (broken * 10 > text.length || letters * 5 < text.length) return Result.Unreadable
		return Result.Text(lines, fragments)
	}

	/** Собирает символы строки и режет их на ячейки по ширине промежутков. */
	private class CellStripper : PDFTextStripper() {
		val lines = ArrayList<List<String>>()
		val fragments = ArrayList<PdfFragment>()
		private val glyphs = ArrayList<TextPosition>()

		override fun writeString(text: String, textPositions: List<TextPosition>) {
			glyphs += textPositions
		}

		override fun writeLineSeparator() = flush()

		override fun writePageEnd() {
			flush()
			super.writePageEnd()
		}

		private fun isBold(g: TextPosition): Boolean {
			val font = g.font ?: return false
			if (font.name?.contains("bold", ignoreCase = true) == true) return true
			val descriptor = font.fontDescriptor ?: return false
			return descriptor.isForceBold || descriptor.fontWeight >= 600f
		}

		fun flush() {
			if (glyphs.isEmpty()) return
			val sorted = glyphs.sortedBy { it.xDirAdj }
			glyphs.clear()
			val cells = ArrayList<String>()
			val cell = StringBuilder()
			var prev: TextPosition? = null
			var first: TextPosition? = null
			fun endCell(last: TextPosition) {
				val text = cell.toString().trim()
				cells += text
				val start = first ?: last
				if (text.isNotEmpty()) {
					fragments += PdfFragment(currentPageNo, start.xDirAdj, last.xDirAdj + last.widthDirAdj, start.yDirAdj, start.fontSizeInPt, text, isBold(start))
				}
				cell.clear()
				first = null
			}
			for (g in sorted) {
				val p = prev
				if (p != null) {
					val gap = g.xDirAdj - (p.xDirAdj + p.widthDirAdj)
					val space = p.widthOfSpace.takeIf { it > 0f && !it.isNaN() } ?: (p.widthDirAdj * 0.6f).coerceAtLeast(1f)
					when {
						// Колонка таблицы: промежуток в три пробела и больше; другая высота — другая ячейка
						gap > space * 3f || kotlin.math.abs(g.yDirAdj - p.yDirAdj) > p.fontSizeInPt * 0.5f -> endCell(p)
						gap > space * 0.3f && !cell.endsWith(' ') -> cell.append(' ')
					}
				}
				if (first == null) first = g
				cell.append(g.unicode.orEmpty())
				prev = g
			}
			prev?.let { endCell(it) }
			cells.removeAll { it.isEmpty() }
			if (cells.isNotEmpty()) lines += cells
		}
	}
}
