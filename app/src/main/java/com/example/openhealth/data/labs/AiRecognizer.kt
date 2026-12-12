package com.example.openhealth.data.labs

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.Base64
import androidx.annotation.StringRes
import com.example.openhealth.R
import com.example.openhealth.domain.LabAiReports
import com.example.openhealth.domain.LabFile
import com.example.openhealth.domain.LabReport
import com.example.openhealth.domain.ReferenceCatalog
import com.example.openhealth.domain.Sex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

/**
 * Внешний распознаватель бланков, который подключил пользователь: вид сервиса, адрес, ключ и модель. По умолчанию
 * не задан — ничего никуда не отправляется. [key] может быть пустым (свой сервер без ключа).
 */
@Serializable
data class AiConfig(val provider: String, val url: String, val key: String, val model: String) {
	val kind: AiProvider? get() = AiProvider.of(provider)

	/** Хост, куда уйдут файлы: показывается в подтверждении перед отправкой. */
	val host: String get() = runCatching { URI(AiProtocol.normalizeUrl(url)).host }.getOrNull() ?: url
}

/** Ошибка распознавания: [messageRes] — строка интерфейса, [detail] — подробность от сервиса (как есть). */
class AiException(@StringRes val messageRes: Int, val detail: String? = null, cause: Throwable? = null) : Exception(detail, cause)

/**
 * Хранение настройки распознавателя: файл `ai/config.json` в памяти приложения. Каталог `ai/` исключён из облачной копии
 * Android и переноса на другое устройство (как токен сервера синхронизации): ключ не уходит из телефона.
 */
class AiSettingsStore(context: Context) {
	private val file = File(File(context.filesDir, "ai").apply { mkdirs() }, "config.json")
	private val json = Json { ignoreUnknownKeys = true }
	private val _config = MutableStateFlow(read())
	val config: StateFlow<AiConfig?> = _config.asStateFlow()

	private fun read(): AiConfig? = runCatching { json.decodeFromString(AiConfig.serializer(), file.readText()) }.getOrNull()
		?.takeIf { it.kind != null && it.url.isNotBlank() && it.model.isNotBlank() }

	@Synchronized
	fun save(config: AiConfig?) {
		if (config == null) file.delete() else file.writeText(json.encodeToString(AiConfig.serializer(), config))
		_config.value = config
	}
}

/**
 * Распознавание файлов набора внешним сервисом. PDF к Anthropic уходит целиком, к OpenAI-совместимому серверу — страницами
 * (картинки); фото уменьшаются до 2000 точек по длинной стороне. Ответ — JSON по схеме [AiProtocol.SCHEMA], дальше —
 * те же правила разбора, что у PDF на устройстве ([LabAiReports]). Результат всегда проверяет человек.
 */
object AiRecognizer {
	private const val MAX_SIDE = 2000
	private const val MAX_PDF_PAGES = 10
	private const val MAX_PDF_BYTES = 24L * 1024 * 1024

	suspend fun recognize(context: Context, config: AiConfig, files: List<LabFile>, catalog: ReferenceCatalog?, sex: Sex): LabReport {
		val provider = config.kind ?: throw AiException(R.string.ai_error_not_configured)
		val parts = withContext(Dispatchers.IO) { prepare(files, provider) }
		if (parts.isEmpty()) throw AiException(R.string.ai_error_no_files)
		val url = AiProtocol.endpoint(provider, config.url)
		val response = when (provider) {
			AiProvider.ANTHROPIC -> send(config, provider, url, AiProtocol.anthropicRequest(config.model, parts).toString()).successOrThrow()
			AiProvider.GEMINI, AiProvider.OPENAI -> {
				val images = parts.filterIsInstance<AiPart.Image>()
				val first = send(config, provider, url, AiProtocol.openAiRequest(config.model, images).toString())
				// Часть серверов (LM Studio, старые llama.cpp) не знает режима JSON-объекта — повтор без него, JSON просит инструкция
				if (first.code == 400 || first.code == 422) {
					send(config, provider, url, AiProtocol.openAiRequest(config.model, images, jsonMode = false).toString()).successOrThrow()
				} else first.successOrThrow()
			}
		}
		val reply = when (provider) {
			AiProvider.ANTHROPIC -> AiProtocol.anthropicReply(response)
			AiProvider.GEMINI, AiProvider.OPENAI -> AiProtocol.openAiReply(response)
		}
		val text = when (reply) {
			is AiProtocol.Reply.Text -> reply.text
			AiProtocol.Reply.Refused -> throw AiException(R.string.ai_error_refused)
			AiProtocol.Reply.Truncated -> throw AiException(R.string.ai_error_truncated)
			AiProtocol.Reply.Empty -> throw AiException(R.string.ai_error_bad_answer)
		}
		val report = AiProtocol.parseReport(text) ?: throw AiException(R.string.ai_error_bad_answer)
		return LabAiReports.toReport(report, catalog, sex)
	}

	/** Файлы — в части запроса: PDF (или его страницы), картинки — JPEG не больше [MAX_SIDE]. */
	private fun prepare(files: List<LabFile>, provider: AiProvider): List<AiPart> = files.flatMap { file ->
		val f = file.path?.let(::File)?.takeIf { it.isFile } ?: return@flatMap emptyList()
		when {
			file.mime == "application/pdf" && provider == AiProvider.ANTHROPIC && f.length() <= MAX_PDF_BYTES ->
				listOf(AiPart.Pdf(base64(f.readBytes())))
			file.mime == "application/pdf" -> pdfPages(f)
			file.mime.startsWith("image/") -> listOfNotNull(image(f))
			else -> emptyList()
		}
	}

	private fun base64(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP)

	private fun jpeg(bitmap: Bitmap): AiPart.Image {
		val out = ByteArrayOutputStream()
		bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
		return AiPart.Image("image/jpeg", base64(out.toByteArray()))
	}

	/** Фото бланка, уменьшенное до [MAX_SIDE] по длинной стороне. */
	private fun image(file: File): AiPart.Image? {
		val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
		BitmapFactory.decodeFile(file.path, bounds)
		if (bounds.outWidth <= 0) return null
		var sample = 1
		while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
		val decoded = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
		val scale = MAX_SIDE.toFloat() / maxOf(decoded.width, decoded.height)
		val bitmap = if (scale < 1f) Bitmap.createScaledBitmap(decoded, (decoded.width * scale).toInt(), (decoded.height * scale).toInt(), true) else decoded
		return jpeg(bitmap)
	}

	/** Страницы PDF картинками (до [MAX_PDF_PAGES]) — для серверов, которые принимают только изображения. */
	private fun pdfPages(file: File): List<AiPart.Image> = runCatching {
		ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
			PdfRenderer(fd).use { renderer ->
				(0 until minOf(renderer.pageCount, MAX_PDF_PAGES)).map { index ->
					renderer.openPage(index).use { page ->
						val scale = MAX_SIDE.toFloat() / maxOf(page.width, page.height)
						val bitmap = Bitmap.createBitmap((page.width * scale).toInt(), (page.height * scale).toInt(), Bitmap.Config.ARGB_8888)
						bitmap.eraseColor(Color.WHITE)
						page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
						jpeg(bitmap)
					}
				}
			}
		}
	}.getOrDefault(emptyList())

	/** Ответ сервиса с кодом: тело успеха или ошибки. */
	private class HttpResult(val code: Int, val body: String)

	/** Запрос к сервису: [body] — POST с JSON, `null` — GET. Ключ — в заголовке по виду сервиса. */
	private suspend fun send(config: AiConfig, provider: AiProvider, url: String, body: String?): HttpResult = withContext(Dispatchers.IO) {
		val connection = try {
			(URL(url).openConnection() as HttpURLConnection).apply {
				requestMethod = if (body == null) "GET" else "POST"
				connectTimeout = 20_000
				// Распознавание нескольких страниц с размышлениями модели идёт минуты
				readTimeout = if (body == null) 30_000 else 300_000
				setRequestProperty("Accept", "application/json")
				when (provider) {
					AiProvider.ANTHROPIC -> {
						setRequestProperty("x-api-key", config.key)
						setRequestProperty("anthropic-version", AiProtocol.ANTHROPIC_VERSION)
						if (body != null && AiProtocol.usesFallbacks(config.model)) setRequestProperty("anthropic-beta", AiProtocol.FALLBACK_BETA)
					}
					AiProvider.GEMINI, AiProvider.OPENAI -> if (config.key.isNotBlank()) setRequestProperty("Authorization", "Bearer ${config.key.trim()}")
				}
				if (body != null) {
					doOutput = true
					setRequestProperty("Content-Type", "application/json; charset=utf-8")
					outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
				}
			}
		} catch (e: IOException) {
			throw AiException(R.string.ai_error_network, e.message, e)
		} catch (e: IllegalArgumentException) {
			throw AiException(R.string.ai_error_url, e.message, e)
		}
		try {
			val code = connection.responseCode
			val stream = if (code in 200..299) connection.inputStream else connection.errorStream
			HttpResult(code, stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty())
		} catch (e: IOException) {
			throw AiException(R.string.ai_error_network, e.message, e)
		} finally {
			connection.disconnect()
		}
	}

	private fun HttpResult.successOrThrow(): String {
		if (code in 200..299) return body
		val detail = AiProtocol.errorMessage(body)
		throw when (code) {
			401, 403 -> AiException(R.string.ai_error_key, detail)
			404 -> AiException(R.string.ai_error_not_found, detail)
			429 -> AiException(R.string.ai_error_limit, detail)
			else -> AiException(R.string.ai_error_server, listOfNotNull("HTTP $code", detail).joinToString(": "))
		}
	}

	/**
	 * Модели сервиса (`GET …/models` — у Anthropic, Gemini, Groq, OpenRouter, Ollama, LM Studio и других одинаково):
	 * для выбора в настройках вместо ввода названия руками.
	 */
	suspend fun models(config: AiConfig): List<String> {
		val provider = config.kind ?: throw AiException(R.string.ai_error_not_configured)
		val models = AiProtocol.parseModels(send(config, provider, AiProtocol.modelsEndpoint(provider, config.url), null).successOrThrow())
		if (models.isEmpty()) throw AiException(R.string.ai_error_no_models)
		return models
	}
}
