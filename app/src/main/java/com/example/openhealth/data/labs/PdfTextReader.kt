package com.example.openhealth.data.labs

import android.content.Context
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
		/** Текст есть: строки с ячейками. */
		data class Text(val lines: List<List<String>>) : Result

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
				classify(stripper.lines)
			}
		} catch (e: InvalidPasswordException) {
			Result.Protected
		} catch (e: Exception) {
			Result.Failed
		}
	}

	private fun classify(lines: List<List<String>>): Result {
		val text = lines.joinToString("") { it.joinToString("") }.filterNot { it.isWhitespace() }
		if (text.length < 10) return Result.NoText
		// Символы без Unicode (U+FFFD, частная область, управляющие) или почти нет букв — шрифт без таблицы символов
		val broken = text.count { it == '\uFFFD' || it in '\uE000'..'\uF8FF' || it.isISOControl() }
		val letters = text.count { it.isLetter() }
		if (broken * 10 > text.length || letters * 5 < text.length) return Result.Unreadable
		return Result.Text(lines)
	}

	/** Собирает символы строки и режет их на ячейки по ширине промежутков. */
	private class CellStripper : PDFTextStripper() {
		val lines = ArrayList<List<String>>()
		private val glyphs = ArrayList<TextPosition>()

		override fun writeString(text: String, textPositions: List<TextPosition>) {
			glyphs += textPositions
		}

		override fun writeLineSeparator() = flush()

		override fun writePageEnd() {
			flush()
			super.writePageEnd()
		}

		fun flush() {
			if (glyphs.isEmpty()) return
			val sorted = glyphs.sortedBy { it.xDirAdj }
			glyphs.clear()
			val cells = ArrayList<String>()
			val cell = StringBuilder()
			var prev: TextPosition? = null
			for (g in sorted) {
				val p = prev
				if (p != null) {
					val gap = g.xDirAdj - (p.xDirAdj + p.widthDirAdj)
					val space = p.widthOfSpace.takeIf { it > 0f && !it.isNaN() } ?: (p.widthDirAdj * 0.6f).coerceAtLeast(1f)
					when {
						// Колонка таблицы: промежуток в три пробела и больше
						gap > space * 3f -> {
							cells += cell.toString().trim()
							cell.clear()
						}
						gap > space * 0.3f && !cell.endsWith(' ') -> cell.append(' ')
					}
				}
				cell.append(g.unicode.orEmpty())
				prev = g
			}
			cells += cell.toString().trim()
			cells.removeAll { it.isEmpty() }
			if (cells.isNotEmpty()) lines += cells
		}
	}
}
