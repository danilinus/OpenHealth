package com.example.openhealth.data.labs

import com.example.openhealth.domain.AiLabReport
import com.example.openhealth.domain.LabSpecimen
import com.example.openhealth.domain.LabTableRow
import com.example.openhealth.domain.Sex
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.time.LocalDate

/**
 * Вид внешнего распознавателя: Anthropic Messages API, Google Gemini или сервер с OpenAI-совместимым `/chat/completions`
 * (свой, локальный). Gemini говорит по тому же OpenAI-совместимому протоколу ([openAiCompatible]), отличаются только
 * адрес и модель по умолчанию.
 */
enum class AiProvider(val code: String) {
	ANTHROPIC("anthropic"),
	GEMINI("gemini"),
	OPENAI("openai");

	val openAiCompatible: Boolean get() = this != ANTHROPIC

	companion object {
		fun of(code: String?): AiProvider? = entries.firstOrNull { it.code == code }
	}
}

/** Часть запроса: PDF целиком (base64) или картинка страницы/фото (base64, [mime] — `image/jpeg`, `image/png`). */
sealed interface AiPart {
	data class Pdf(val base64: String) : AiPart
	data class Image(val mime: String, val base64: String) : AiPart
}

/**
 * Протокол распознавания бланка внешним сервисом: инструкция, схема ответа, тело запроса для Anthropic и для
 * OpenAI-совместимого сервера, извлечение ответа. Без Android — покрыто юнит-тестами.
 */
object AiProtocol {
	const val ANTHROPIC_URL = "https://api.anthropic.com"
	const val ANTHROPIC_MODEL = "claude-opus-5-5"
	const val ANTHROPIC_VERSION = "2026-10-21"
	/** OpenAI-совместимый адрес Gemini API: ключ из Google AI Studio передаётся как Bearer. */
	const val GEMINI_URL = "https://generativelanguage.googleapis.com/v1beta/openai"
	const val GEMINI_MODEL = "gemini-2.5-flash"
	/** Модели, у которых есть запасная модель на случай отказа (server-side fallbacks); у других параметр не шлём. */
	private val FALLBACK_MODELS = setOf("claude-opus-5-5", "claude-opus-5", "claude-sonnet-5-5", "claude-fable-5-1", "claude-fable-5-2")
	const val FALLBACK_BETA = "server-side-fallback-2026-07-01"

	val INSTRUCTION = """
		Ты переносишь результаты из бланка лабораторных анализов в JSON. Правила:
		- Переписывай как в бланке: ничего не вычисляй, не пересчитывай единицы, не исправляй и не дополняй значения.
		- rows — каждая строка таблицы с результатом исследования, по порядку бланка. Не пропускай ни одной строки с результатом: «Лимфоциты%» и «Лимфоциты» — две разные строки. Пропусти шапку, подписи, комментарии и строки без результата.
		- name — название показателя как в бланке, вместе с сокращением, если оно есть, например «Гемоглобин (HGB)», и со знаком «%», если он есть; без порядкового номера строки.
		- result — результат как в бланке, со знаками <, > и ± (как «0,03/+-»); если результат словом — само слово («не обнаружено»). Флаги H/L, стрелки и звёздочки не переноси.
		- unit — только единица измерения как в бланке («Ед/мкл», «г/л»), без нормы; если она напечатана в колонке нормы («1,5-4 10^9 л»), перенеси её сюда («10^9/л»); пустая строка, если её нет.
		- reference — норма как в бланке. Если норм несколько для разных групп (пол, возраст, срок беременности, фаза цикла), каждая — отдельный элемент вместе с подписью группы, например «Мужчины: 130 - 170». Норму, записанную рядом с единицей («Ед/мкл <500»), тоже переноси сюда («<500»). Пустой список, если нормы нет.
		- section — заголовок раздела целиком, как в бланке, с уточнением в скобках («Общий анализ мочи (физико-химические свойства)», «Общий анализ мочи (микроскопия осадка)», «Сыворотка»); пустая строка, если нет.
		- specimen — материал, из которого сделан анализ этой строки: по названию показателя, разделу и заголовку бланка, на котором строка напечатана («Анализ мочи общий» — urine для всех его строк, общий и биохимический анализ крови — blood). Бланков может быть несколько: смотри заголовок каждого. Непонятно — unknown.
		- date — дата взятия биоматериала (если её нет — дата выполнения) в формате ГГГГ-ММ-ДД, иначе null.
		- laboratory — название лаборатории, иначе null.
		- sex и age_years — пол (male или female) и возраст пациента в годах, если указаны в бланке, иначе null.
		- Не переноси ФИО, адреса, телефоны, номера документов и другие личные данные: в ответе только перечисленные поля.
	""".trimIndent()

	private val OPENAI_FORMAT = """
		Ответь только JSON-объектом без пояснений: {"date": ..., "laboratory": ..., "sex": ..., "age_years": ..., "rows": [{"name": ..., "result": ..., "unit": ..., "reference": [...], "section": ..., "specimen": "blood|urine|stool|saliva|csf|swab|semen|unknown"}]}.
	""".trimIndent()

	private val SPECIMENS = listOf("blood", "urine", "stool", "saliva", "csf", "swab", "semen", "unknown")

	private const val REQUEST = "Перенеси результаты этого бланка."

	private fun nullable(type: JsonObject) = buildJsonObject {
		putJsonArray("anyOf") { add(type); add(buildJsonObject { put("type", "null") }) }
	}

	private fun type(name: String) = buildJsonObject { put("type", name) }

	/** Схема ответа для structured outputs: все поля обязательны, лишних нет. */
	val SCHEMA: JsonObject = buildJsonObject {
		put("type", "object")
		put("additionalProperties", false)
		putJsonArray("required") { listOf("date", "laboratory", "sex", "age_years", "rows").forEach { add(JsonPrimitive(it)) } }
		putJsonObject("properties") {
			put("date", nullable(buildJsonObject { put("type", "string"); put("format", "date") }))
			put("laboratory", nullable(type("string")))
			put("sex", nullable(buildJsonObject { put("type", "string"); putJsonArray("enum") { add(JsonPrimitive("male")); add(JsonPrimitive("female")) } }))
			put("age_years", nullable(type("number")))
			putJsonObject("rows") {
				put("type", "array")
				putJsonObject("items") {
					put("type", "object")
					put("additionalProperties", false)
					putJsonArray("required") { listOf("name", "result", "unit", "reference", "section", "specimen").forEach { add(JsonPrimitive(it)) } }
					putJsonObject("properties") {
						put("name", type("string"))
						put("result", type("string"))
						put("unit", type("string"))
						putJsonObject("reference") { put("type", "array"); put("items", type("string")) }
						put("section", type("string"))
						putJsonObject("specimen") {
							put("type", "string")
							putJsonArray("enum") { SPECIMENS.forEach { add(JsonPrimitive(it)) } }
						}
					}
				}
			}
		}
	}

	/** Тело запроса к Anthropic Messages API: PDF — блоком документа, картинки — блоками изображений, ответ по схеме. */
	fun anthropicRequest(model: String, parts: List<AiPart>): JsonObject = buildJsonObject {
		put("model", model)
		put("max_tokens", 16000)
		put("system", INSTRUCTION)
		putJsonObject("output_config") {
			put("effort", "high")
			putJsonObject("format") { put("type", "json_schema"); put("schema", SCHEMA) }
		}
		if (usesFallbacks(model)) put("fallbacks", "default")
		putJsonArray("messages") {
			add(buildJsonObject {
				put("role", "user")
				putJsonArray("content") {
					parts.forEach { part ->
						add(buildJsonObject {
							when (part) {
								is AiPart.Pdf -> {
									put("type", "document")
									putJsonObject("source") { put("type", "base64"); put("media_type", "application/pdf"); put("data", part.base64) }
								}
								is AiPart.Image -> {
									put("type", "image")
									putJsonObject("source") { put("type", "base64"); put("media_type", part.mime); put("data", part.base64) }
								}
							}
						})
					}
					add(buildJsonObject { put("type", "text"); put("text", REQUEST) })
				}
			})
		}
	}

	fun usesFallbacks(model: String): Boolean = model in FALLBACK_MODELS

	/**
	 * Тело запроса к OpenAI-совместимому `/chat/completions`: картинки как `data:`-адреса (PDF сюда приходит уже
	 * страницами-картинками), ответ — JSON-объект.
	 */
	fun openAiRequest(model: String, parts: List<AiPart.Image>, jsonMode: Boolean = true): JsonObject = buildJsonObject {
		put("model", model)
		if (jsonMode) putJsonObject("response_format") { put("type", "json_object") }
		putJsonArray("messages") {
			add(buildJsonObject { put("role", "system"); put("content", INSTRUCTION + "\n" + OPENAI_FORMAT) })
			add(buildJsonObject {
				put("role", "user")
				putJsonArray("content") {
					add(buildJsonObject { put("type", "text"); put("text", REQUEST) })
					parts.forEach { part ->
						add(buildJsonObject {
							put("type", "image_url")
							putJsonObject("image_url") { put("url", "data:${part.mime};base64,${part.base64}") }
						})
					}
				}
			})
		}
	}

	/** Итог ответа сервиса: текст с JSON или причина, почему его нет. */
	sealed interface Reply {
		data class Text(val text: String) : Reply
		/** Сервис отказался отвечать (`stop_reason: refusal`). */
		data object Refused : Reply
		/** Ответ обрезан по длине. */
		data object Truncated : Reply
		data object Empty : Reply
	}

	private val json = Json { ignoreUnknownKeys = true }

	/** Текст ответа Anthropic: текстовые блоки по порядку (блоки размышлений и прочие пропускаются). */
	fun anthropicReply(body: String): Reply {
		val root = json.parseToJsonElement(body).jsonObject
		when (root["stop_reason"]?.jsonPrimitive?.contentOrNull) {
			"refusal" -> return Reply.Refused
			"max_tokens" -> return Reply.Truncated
		}
		val text = root["content"]?.jsonArray.orEmpty()
			.mapNotNull { it as? JsonObject }
			.filter { it["type"]?.jsonPrimitive?.contentOrNull == "text" }
			.joinToString("") { it["text"]?.jsonPrimitive?.contentOrNull.orEmpty() }
		return if (text.isBlank()) Reply.Empty else Reply.Text(text)
	}

	/** Текст ответа OpenAI-совместимого сервера: `choices[0].message.content`. */
	fun openAiReply(body: String): Reply {
		val choice = json.parseToJsonElement(body).jsonObject["choices"]?.jsonArray?.firstOrNull() as? JsonObject ?: return Reply.Empty
		if (choice["finish_reason"]?.jsonPrimitive?.contentOrNull == "length") return Reply.Truncated
		val text = (choice["message"] as? JsonObject)?.get("content")?.let { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()
		return if (text.isBlank()) Reply.Empty else Reply.Text(text)
	}

	/** Сообщение об ошибке из тела ответа (`{"error": {"message": …}}` у обоих видов сервисов), если есть. */
	fun errorMessage(body: String): String? = runCatching {
		val error = json.parseToJsonElement(body).jsonObject["error"]
		when (error) {
			is JsonObject -> error["message"]?.jsonPrimitive?.contentOrNull
			is JsonPrimitive -> error.contentOrNull
			else -> null
		}
	}.getOrNull()?.take(300)

	/**
	 * Бланк из текста ответа: JSON-объект (у OpenAI-совместимых серверов бывает обёрнут в ```json … ``` или окружён
	 * текстом — берётся от первой «{» до последней «}»). Неизвестные поля пропускаются, непонятные значения — пустые.
	 */
	fun parseReport(text: String): AiLabReport? {
		val start = text.indexOf('{')
		val end = text.lastIndexOf('}')
		if (start < 0 || end <= start) return null
		val root = runCatching { json.parseToJsonElement(text.substring(start, end + 1)).jsonObject }.getOrNull() ?: return null
		fun JsonElement?.str(): String? = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
		val rows = (root["rows"] as? JsonArray).orEmpty().mapNotNull { item ->
			val row = item as? JsonObject ?: return@mapNotNull null
			val name = row["name"].str() ?: return@mapNotNull null
			val result = row["result"].str() ?: return@mapNotNull null
			val reference = when (val ref = row["reference"]) {
				is JsonArray -> ref.mapNotNull { it.str() }
				else -> listOfNotNull(ref.str())
			}
			LabTableRow(name, result, row["unit"].str().orEmpty(), reference, row["section"].str().orEmpty(), LabSpecimen.of(row["specimen"].str()?.lowercase()))
		}
		return AiLabReport(
			date = root["date"].str()?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() },
			laboratory = root["laboratory"].str(),
			sex = when (root["sex"].str()?.lowercase()) {
				"male", "m", "муж", "мужской" -> Sex.MALE
				"female", "f", "жен", "женский" -> Sex.FEMALE
				else -> Sex.UNSPECIFIED
			},
			ageYears = root["age_years"].str()?.replace(',', '.')?.toBigDecimalOrNull(),
			rows = rows,
		)
	}

	/** Адрес списка моделей: `/v1/models` у Anthropic, `…/models` у OpenAI-совместимых. */
	fun modelsEndpoint(provider: AiProvider, baseUrl: String): String {
		val base = normalizeUrl(baseUrl)
		return when (provider) {
			AiProvider.ANTHROPIC -> if (base.endsWith("/v1")) "$base/models" else "$base/v1/models"
			AiProvider.GEMINI, AiProvider.OPENAI -> "$base/models"
		}
	}

	/**
	 * Названия моделей из ответа `…/models`: `{"data": [{"id": …}]}` (OpenAI, Anthropic, Groq, LM Studio) или
	 * `{"models": [{"name"/"model": …}]}` (Ollama `/api/tags`). У Gemini имя бывает с префиксом `models/` — он убирается.
	 */
	fun parseModels(body: String): List<String> = runCatching {
		val root = json.parseToJsonElement(body).jsonObject
		val items = (root["data"] as? JsonArray) ?: (root["models"] as? JsonArray) ?: JsonArray(emptyList())
		items.mapNotNull { item ->
			val obj = item as? JsonObject ?: return@mapNotNull null
			listOf("id", "name", "model").firstNotNullOfOrNull { (obj[it] as? JsonPrimitive)?.contentOrNull }?.removePrefix("models/")
		}.filter { it.isNotBlank() }.distinct().sorted()
	}.getOrDefault(emptyList())

	/** Адрес сервиса без завершающей «/», с https:// по умолчанию. */
	fun normalizeUrl(url: String): String {
		val trimmed = url.trim().trimEnd('/')
		if (trimmed.isEmpty()) return ""
		return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) trimmed else "https://$trimmed"
	}

	/** Адрес запроса: у Anthropic — `/v1/messages`; у OpenAI-совместимого — `/chat/completions` (адрес обычно уже с `/v1`). */
	fun endpoint(provider: AiProvider, baseUrl: String): String {
		val base = normalizeUrl(baseUrl)
		return when (provider) {
			AiProvider.ANTHROPIC -> if (base.endsWith("/v1")) "$base/messages" else "$base/v1/messages"
			AiProvider.GEMINI, AiProvider.OPENAI -> "$base/chat/completions"
		}
	}
}
