package com.example.openhealth.data.labs

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import com.example.openhealth.domain.OcrLayout
import com.example.openhealth.domain.OcrWord
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Распознавание текста на картинке бланка на устройстве (Tesseract). Слова с их положением собираются в те же фрагменты,
 * что даёт PDF с текстом ([PdfFragment]), и дальше бланк разбирается так же: таблица, разделы, нормы.
 *
 * Языковые модели (русский и английский) в приложение не встроены: их скачивает пользователь по кнопке, один раз,
 * из открытого репозитория Tesseract ([MODELS_URL]). Картинка никуда не отправляется.
 */
object OcrReader {
	/** Языки моделей: русский для названий, английский для сокращений (HGB, RBC). */
	val LANGUAGES = listOf("rus", "eng")

	/** Быстрые модели Tesseract (Apache-2.0): несколько мегабайт на язык. */
	const val MODELS_URL = "https://github.com/tesseract-ocr/tessdata_fast/raw/main/"

	/** Примерный размер моделей для подписи в запросе на скачивание, МБ. */
	const val MODELS_SIZE_MB = 6

	private fun dir(context: Context) = File(context.filesDir, "ocr")

	private fun tessdata(context: Context) = File(dir(context), "tessdata")

	/** Модели уже скачаны. */
	fun ready(context: Context): Boolean = LANGUAGES.all { File(tessdata(context), "$it.traineddata").let { f -> f.isFile && f.length() > 0 } }

	/** Скачивает модели; `false` — не получилось (нет сети, сервер не ответил). */
	suspend fun download(context: Context): Boolean = withContext(Dispatchers.IO) {
		val target = tessdata(context).apply { mkdirs() }
		LANGUAGES.all { lang ->
			val file = File(target, "$lang.traineddata")
			if (file.isFile && file.length() > 0) return@all true
			val part = File(target, "$lang.traineddata.part")
			runCatching {
				val connection = URL("$MODELS_URL$lang.traineddata").openConnection() as HttpURLConnection
				connection.connectTimeout = 15_000
				connection.readTimeout = 30_000
				connection.instanceFollowRedirects = true
				try {
					if (connection.responseCode !in 200..299) error("HTTP ${connection.responseCode}")
					connection.inputStream.use { input -> part.outputStream().use { input.copyTo(it) } }
				} finally {
					connection.disconnect()
				}
				// Модель — двоичный файл в мегабайты: короткий ответ — страница ошибки, а не модель
				if (part.length() < 100_000) error("short")
				part.renameTo(file)
			}.onFailure { part.delete() }.isSuccess && file.isFile
		}
	}

	/** Текст картинки: строки по ячейкам и фрагменты с положением. */
	suspend fun read(context: Context, file: File): PdfTextReader.Result = withContext(Dispatchers.Default) {
		val bitmap = load(file) ?: return@withContext PdfTextReader.Result.Failed
		val api = TessBaseAPI()
		try {
			if (!api.init(dir(context).absolutePath, LANGUAGES.joinToString("+"), TessBaseAPI.OEM_LSTM_ONLY)) {
				return@withContext PdfTextReader.Result.Failed
			}
			// Автоматическая раскладка: строки читаются целиком (точнее, чем по кусочкам); ячейки и порядок собираем сами по координатам
			api.pageSegMode = TessBaseAPI.PageSegMode.PSM_AUTO
			// Первый проход меряет высоту букв; Tesseract точнее всего при рамке слова около 32 точек — и мелкий
			// скриншот, и крупное фото приводятся к ней, затем читаются ещё раз
			var words = words(api, bitmap)
			val height = words.map { it.height }.sorted().getOrNull(words.size / 2)
			if (height != null && height > 0f) {
				val scale = (TARGET_HEIGHT / height).coerceIn(0.4f, 4f)
				if (scale !in 0.85f..1.2f) {
					val scaled = Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt(), (bitmap.height * scale).toInt(), true)
					words = try { words(api, scaled) } finally { if (scaled !== bitmap) scaled.recycle() }
				}
			}
			if (words.size < 3) return@withContext PdfTextReader.Result.NoText
			val (lines, fragments) = OcrLayout.cells(words)
			PdfTextReader.Result.Text(lines, fragments)
		} catch (e: Exception) {
			PdfTextReader.Result.Failed
		} finally {
			api.recycle()
			bitmap.recycle()
		}
	}

	private const val TARGET_HEIGHT = 32f

	/** Слова картинки с рамками; слова с низкой уверенностью отбрасываются. */
	private fun words(api: TessBaseAPI, bitmap: Bitmap): List<OcrWord> {
		api.setImage(bitmap)
		api.getUTF8Text()
		val words = ArrayList<OcrWord>()
		val iterator = api.resultIterator ?: return words
		try {
			iterator.begin()
			do {
				val text = iterator.getUTF8Text(TessBaseAPI.PageIteratorLevel.RIL_WORD)?.trim().orEmpty()
				val box = iterator.getBoundingRect(TessBaseAPI.PageIteratorLevel.RIL_WORD)
				val confidence = iterator.confidence(TessBaseAPI.PageIteratorLevel.RIL_WORD)
				if (text.isNotEmpty() && confidence > 20f && box.height() > 0) {
					words += OcrWord(text, box.left.toFloat(), box.right.toFloat(), box.top.toFloat(), box.bottom.toFloat())
				}
			} while (iterator.next(TessBaseAPI.PageIteratorLevel.RIL_WORD))
		} finally {
			iterator.delete()
		}
		return words
	}

	/**
	 * Картинка с учётом поворота из EXIF; размер подбирается потом, по высоте букв.
	 */
	private fun load(file: File): Bitmap? {
		val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
		BitmapFactory.decodeFile(file.absolutePath, bounds)
		if (bounds.outWidth <= 0) return null
		// Очень большие фото уменьшаем при чтении — экономия памяти
		var sample = 1
		while (bounds.outWidth / (sample * 2) >= 3000) sample *= 2
		val raw = BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
		val rotation = runCatching {
			when (ExifInterface(file.absolutePath).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
				ExifInterface.ORIENTATION_ROTATE_90 -> 90f
				ExifInterface.ORIENTATION_ROTATE_180 -> 180f
				ExifInterface.ORIENTATION_ROTATE_270 -> 270f
				else -> 0f
			}
		}.getOrDefault(0f)
		if (rotation == 0f) return raw
		val matrix = Matrix().apply { postRotate(rotation) }
		return Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true).also { if (it !== raw) raw.recycle() }
	}
}
