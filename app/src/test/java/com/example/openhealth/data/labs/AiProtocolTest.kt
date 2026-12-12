package com.example.openhealth.data.labs

import com.example.openhealth.domain.Sex
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.math.BigDecimal
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Ответы сервисов — выдуманные. */
class AiProtocolTest {
	private fun JsonObject.obj(key: String) = getValue(key).jsonObject
	private fun JsonObject.str(key: String) = getValue(key).jsonPrimitive.content

	@Test
	fun anthropicRequestSendsPdfImageAndSchema() {
		val body = AiProtocol.anthropicRequest(AiProtocol.ANTHROPIC_MODEL, listOf(AiPart.Pdf("UERG"), AiPart.Image("image/jpeg", "/9j/")))
		assertEquals("claude-opus-5-5", body.str("model"))
		assertEquals("default", body.str("fallbacks"))
		val output = body.obj("output_config")
		assertEquals("high", output.str("effort"))
		assertEquals("json_schema", output.obj("format").str("type"))
		val content = body.getValue("messages").jsonArray[0].jsonObject.getValue("content").jsonArray.map { it.jsonObject }
		assertEquals(listOf("document", "image", "text"), content.map { it.str("type") })
		assertEquals("application/pdf", content[0].obj("source").str("media_type"))
		assertEquals("image/jpeg", content[1].obj("source").str("media_type"))
		assertEquals("/9j/", content[1].obj("source").str("data"))
	}

	@Test
	fun unknownModelGetsNoFallbacks() {
		val body = AiProtocol.anthropicRequest("my-model", listOf(AiPart.Pdf("UERG")))
		assertTrue("fallbacks" !in body)
	}

	@Test
	fun schemaForbidsExtraFieldsEverywhere() {
		val schema = AiProtocol.SCHEMA
		assertEquals("false", schema.getValue("additionalProperties").jsonPrimitive.content)
		val items = schema.obj("properties").obj("rows").obj("items")
		assertEquals("false", items.getValue("additionalProperties").jsonPrimitive.content)
		assertEquals(5, items.getValue("required").jsonArray.size)
	}

	@Test
	fun openAiRequestUsesDataUrls() {
		val body = AiProtocol.openAiRequest("local-vision", listOf(AiPart.Image("image/png", "iVBO")))
		assertEquals("json_object", body.obj("response_format").str("type"))
		val user = body.getValue("messages").jsonArray[1].jsonObject.getValue("content").jsonArray
		assertEquals("data:image/png;base64,iVBO", user[1].jsonObject.obj("image_url").str("url"))
	}

	@Test
	fun anthropicReplyJoinsTextAndDetectsStops() {
		val ok = """{"stop_reason":"end_turn","content":[{"type":"thinking","thinking":"…"},{"type":"text","text":"{\"rows\":"},{"type":"text","text":"[]}"}]}"""
		assertEquals(AiProtocol.Reply.Text("{\"rows\":[]}"), AiProtocol.anthropicReply(ok))
		assertEquals(AiProtocol.Reply.Refused, AiProtocol.anthropicReply("""{"stop_reason":"refusal","content":[]}"""))
		assertEquals(AiProtocol.Reply.Truncated, AiProtocol.anthropicReply("""{"stop_reason":"max_tokens","content":[]}"""))
		assertEquals(AiProtocol.Reply.Empty, AiProtocol.anthropicReply("""{"stop_reason":"end_turn","content":[]}"""))
	}

	@Test
	fun openAiReplyTakesFirstChoice() {
		assertEquals(AiProtocol.Reply.Text("{}"), AiProtocol.openAiReply("""{"choices":[{"finish_reason":"stop","message":{"content":"{}"}}]}"""))
		assertEquals(AiProtocol.Reply.Truncated, AiProtocol.openAiReply("""{"choices":[{"finish_reason":"length","message":{"content":"{"}}]}"""))
		assertEquals(AiProtocol.Reply.Empty, AiProtocol.openAiReply("""{"choices":[]}"""))
	}

	@Test
	fun errorMessageFromBothShapes() {
		assertEquals("invalid x-api-key", AiProtocol.errorMessage("""{"type":"error","error":{"type":"authentication_error","message":"invalid x-api-key"}}"""))
		assertEquals("bad", AiProtocol.errorMessage("""{"error":"bad"}"""))
		assertNull(AiProtocol.errorMessage("<html>"))
	}

	@Test
	fun parseReportToleratesFencesNullsAndOddValues() {
		val text = """
			Вот результат:
			```json
			{"date": "2026-03-04", "laboratory": " Лаборатория Пример ", "sex": "female", "age_years": "34,5",
			 "rows": [
			   {"name": "Гемоглобин (HGB)", "result": "128", "unit": "г/л", "reference": ["Женщины: 120 - 150", "Мужчины: 130 - 170"], "section": "Кровь"},
			   {"name": "Белок", "result": "не обнаружено", "unit": null, "reference": "не обнаружено", "section": "Общий анализ мочи"},
			   {"name": "", "result": "5"},
			   {"name": "Без результата", "result": null}
			 ]}
			```
		""".trimIndent()
		val report = AiProtocol.parseReport(text)!!
		assertEquals(LocalDate.of(2026, 3, 4), report.date)
		assertEquals("Лаборатория Пример", report.laboratory)
		assertEquals(Sex.FEMALE, report.sex)
		assertEquals(BigDecimal("34.5"), report.ageYears)
		assertEquals(2, report.rows.size)
		assertEquals(2, report.rows[0].reference.size)
		assertEquals("", report.rows[1].unit)
		assertEquals(listOf("не обнаружено"), report.rows[1].reference)
	}

	@Test
	fun parseReportWithoutJsonOrWithNulls() {
		assertNull(AiProtocol.parseReport("Не могу прочитать бланк"))
		val empty = AiProtocol.parseReport("""{"date": null, "laboratory": null, "sex": null, "age_years": null, "rows": []}""")!!
		assertNull(empty.date)
		assertEquals(Sex.UNSPECIFIED, empty.sex)
		assertTrue(empty.rows.isEmpty())
	}

	@Test
	fun openAiRequestWithoutJsonMode() {
		assertTrue("response_format" !in AiProtocol.openAiRequest("m", emptyList(), jsonMode = false))
	}

	@Test
	fun modelListsOfDifferentServers() {
		assertEquals(listOf("llama-4-scout", "qwen-vl"), AiProtocol.parseModels("""{"object":"list","data":[{"id":"qwen-vl"},{"id":"llama-4-scout"}]}"""))
		assertEquals(listOf("gemini-2.5-flash"), AiProtocol.parseModels("""{"data":[{"id":"models/gemini-2.5-flash"}]}"""))
		assertEquals(listOf("llava:7b"), AiProtocol.parseModels("""{"models":[{"name":"llava:7b"}]}"""))
		assertTrue(AiProtocol.parseModels("not json").isEmpty())
		assertEquals("https://api.anthropic.com/v1/models", AiProtocol.modelsEndpoint(AiProvider.ANTHROPIC, AiProtocol.ANTHROPIC_URL))
		assertEquals("http://192.168.1.50:11434/v1/models", AiProtocol.modelsEndpoint(AiProvider.OPENAI, "http://192.168.1.50:11434/v1"))
	}

	@Test
	fun urlsAndEndpoints() {
		assertEquals("https://example.org", AiProtocol.normalizeUrl(" example.org/ "))
		assertEquals("http://10.0.0.2:8080", AiProtocol.normalizeUrl("http://10.0.0.2:8080"))
		assertEquals("https://api.anthropic.com/v1/messages", AiProtocol.endpoint(AiProvider.ANTHROPIC, AiProtocol.ANTHROPIC_URL))
		assertEquals("https://proxy.example/v1/messages", AiProtocol.endpoint(AiProvider.ANTHROPIC, "proxy.example/v1"))
		assertEquals("http://localhost:11434/v1/chat/completions", AiProtocol.endpoint(AiProvider.OPENAI, "http://localhost:11434/v1/"))
	}
}
