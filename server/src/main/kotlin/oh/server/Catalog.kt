package oh.server

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File

/**
 * Справочник референсов для приложений (`catalog/references.json` репозитория, встроен в сервер). Владелец может
 * выложить более новый файл в папку данных (`<OH_DATA>/references.json`): действует тот, у которого версия выше.
 */
class Catalog(private val override: File? = null) {
	private val bundled: String? by lazy { Catalog::class.java.getResource("/references.json")?.readText(Charsets.UTF_8) }

	/** Текст действующего справочника и его версия; `null` — справочника нет. */
	fun current(): Pair<String, Int>? =
		listOfNotNull(bundled, override?.takeIf { it.isFile }?.readText(Charsets.UTF_8))
			.mapNotNull { text -> version(text)?.let { text to it } }
			.maxByOrNull { it.second }

	companion object {
		fun version(text: String): Int? = runCatching { Json.parseToJsonElement(text).jsonObject["version"]?.jsonPrimitive?.int }.getOrNull()
	}
}
