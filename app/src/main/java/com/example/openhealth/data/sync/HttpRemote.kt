package com.example.openhealth.data.sync

import com.example.openhealth.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Сервер по HTTP(S): `Authorization: Bearer <токен>`, JSON. Без внешних библиотек — только `HttpURLConnection`. */
class HttpRemote(baseUrl: String, private val token: String) : RemoteApi {
	private val base = normalizeUrl(baseUrl)
	private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

	private suspend fun call(method: String, path: String, body: String? = null): String = withContext(Dispatchers.IO) {
		val connection = try {
			(URL("$base/api/v1$path").openConnection() as HttpURLConnection).apply {
				requestMethod = method
				connectTimeout = 15_000
				readTimeout = 30_000
				setRequestProperty("Authorization", "Bearer $token")
				setRequestProperty("Accept", "application/json")
				if (body != null) {
					doOutput = true
					setRequestProperty("Content-Type", "application/json; charset=utf-8")
					outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
				}
			}
		} catch (e: IOException) {
			throw SyncException(R.string.sync_error_no_connection, listOf(e.message.orEmpty()), e)
		} catch (e: IllegalArgumentException) {
			throw SyncException(R.string.sync_error_url, cause = e)
		}
		try {
			val code = connection.responseCode
			when {
				code == 401 -> throw SyncException(R.string.sync_error_token)
				code == 404 -> throw SyncException(R.string.sync_error_no_profile)
				code !in 200..299 -> throw SyncException(R.string.sync_error_code, listOf(code))
			}
			if (code == 204) "" else connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
		} catch (e: IOException) {
			throw SyncException(R.string.sync_error_no_connection, listOf(e.message.orEmpty()), e)
		} finally {
			connection.disconnect()
		}
	}

	/** Загрузка и скачивание файлов (картинок) профиля. Имя файла — отпечаток его содержимого, см. docs/SYNC.md. */
	private suspend fun <T> file(method: String, path: String, body: ByteArray?, read: (HttpURLConnection) -> T): T = withContext(Dispatchers.IO) {
		val connection = try {
			(URL("$base/api/v1$path").openConnection() as HttpURLConnection).apply {
				requestMethod = method
				connectTimeout = 15_000
				readTimeout = 60_000
				setRequestProperty("Authorization", "Bearer $token")
				if (body != null) {
					doOutput = true
					setFixedLengthStreamingMode(body.size)
					setRequestProperty("Content-Type", "image/jpeg")
					outputStream.use { it.write(body) }
				}
			}
		} catch (e: IOException) {
			throw SyncException(R.string.sync_error_no_connection, listOf(e.message.orEmpty()), e)
		}
		try {
			val code = connection.responseCode
			when {
				code == 401 -> throw SyncException(R.string.sync_error_token)
				code !in 200..299 && code != 404 -> throw SyncException(R.string.sync_error_code, listOf(code))
			}
			read(connection)
		} catch (e: IOException) {
			throw SyncException(R.string.sync_error_no_connection, listOf(e.message.orEmpty()), e)
		} finally {
			connection.disconnect()
		}
	}

	/** Имена файлов профиля на сервере; у сервера без поддержки файлов — пустое множество. */
	suspend fun fileNames(profileId: String): Set<String> = file("GET", "/profiles/$profileId/files", null) { c ->
		if (c.responseCode != 200) emptySet() else json.decodeFromString(ListSerializer(RemoteFile.serializer()), c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }).map { it.name }.toSet()
	}

	/** Загружает файл [name] (отпечаток [bytes]); `false` — сервер не умеет хранить файлы или не принял. */
	suspend fun putFile(profileId: String, name: String, bytes: ByteArray): Boolean = file("PUT", "/profiles/$profileId/files/$name", bytes) { it.responseCode in 200..299 }

	/** Скачивает файл [name]; `null` — его на сервере нет. */
	suspend fun getFile(profileId: String, name: String): ByteArray? = file("GET", "/profiles/$profileId/files/$name", null) { c ->
		if (c.responseCode == 200) c.inputStream.use { it.readBytes() } else null
	}

	/** Проверяет адрес и токен. */
	suspend fun ping() {
		call("GET", "/ping")
	}

	/** Справочник референсов, если на сервере версия новее [since]; `null` — новее нет (204). */
	suspend fun catalog(since: Int): String? = call("GET", "/catalog?since=$since").takeIf { it.isNotBlank() }

	suspend fun profiles(): List<RemoteProfile> = json.decodeFromString(ListSerializer(RemoteProfile.serializer()), call("GET", "/profiles"))

	override suspend fun putProfile(profileId: String, name: String, sex: String?) {
		call("PUT", "/profiles/$profileId", json.encodeToString(RemoteProfile.serializer(), RemoteProfile(profileId, name, sex)))
	}

	override suspend fun sync(profileId: String, request: SyncRequest): SyncResponse =
		try {
			json.decodeFromString(SyncResponse.serializer(), call("POST", "/profiles/$profileId/sync", json.encodeToString(SyncRequest.serializer(), request)))
		} catch (e: kotlinx.serialization.SerializationException) {
			throw SyncException(R.string.sync_error_answer, cause = e)
		}

	companion object {
		/** Адрес без пробелов и конечного «/»; без схемы считается https. */
		fun normalizeUrl(text: String): String {
			val t = text.trim().trimEnd('/')
			return if ("://" in t) t else "https://$t"
		}
	}
}
