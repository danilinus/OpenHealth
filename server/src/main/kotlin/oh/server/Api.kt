package oh.server

import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.http.HttpMethod
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.cors.routing.CORS
import io.ktor.server.request.receive
import io.ktor.server.request.contentLength
import io.ktor.server.request.contentType
import io.ktor.http.ContentType
import io.ktor.server.response.respondBytes
import io.ktor.server.response.respond
import io.ktor.server.routing.RoutingCall
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.put
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import kotlinx.serialization.json.Json
import io.ktor.server.http.content.staticFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/** Приложение Ktor: все пути `/api/v1/...` требуют `Authorization: Bearer <токен>`. */
fun Application.ohModule(
	store: Store,
	token: String,
	web: File? = null,
	/** Принимать без токена запросы из домашней сети (см. [LanTrust]). */
	trustLan: Boolean = false,
	/** Адрес собеседника; подменяется в тестах. */
	remoteOf: (io.ktor.server.request.ApplicationRequest) -> String? = { it.local.remoteAddress },
	/** Автоматические копии базы (если включены); `null` — раздел «копии» отвечает «выключено». */
	backups: Backups? = null,
	/** Справочник референсов для приложений. */
	catalog: Catalog = Catalog(),
) {
	// Настольная оболочка (Tauri) открывает страницу со своего адреса: запросы к API разрешены с любого источника. Это безопасно:
	// доступ даёт токен в заголовке Authorization, а не cookie.
	install(CORS) {
		anyHost()
		allowHeader(HttpHeaders.Authorization)
		allowHeader(HttpHeaders.ContentType)
		allowMethod(HttpMethod.Put)
		allowMethod(HttpMethod.Delete)
		allowMethod(HttpMethod.Options)
	}
	install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true; encodeDefaults = true }) }
	val expected = token.toByteArray()

	/** Проверка токена; при неудаче сама отвечает 401. */
	suspend fun RoutingCall.authorized(): Boolean {
		val header = request.headers[HttpHeaders.Authorization]
		val given = header?.takeIf { it.startsWith("Bearer ") }?.removePrefix("Bearer ")?.toByteArray()
		val tokenOk = given != null && MessageDigest.isEqual(given, expected) // сравнение за постоянное время
		val ok = tokenOk || (trustLan && LanTrust.isTrusted(remoteOf(request), request.headers))
		if (!ok) respond(HttpStatusCode.Unauthorized)
		return ok
	}

	routing {
		// фронтенд (собранная веб-версия) отдаётся с того же адреса, если папка задана
		if (web != null && web.isDirectory) staticFiles("/", web, index = "index.html")
		route("/api/v1") {
			get("/ping") {
				// open — токен не понадобился (доверие домашней сети): клиент может не спрашивать его у пользователя
				if (call.authorized()) {
					val given = call.request.headers[HttpHeaders.Authorization]?.removePrefix("Bearer ")?.toByteArray()
					call.respond(Pong(open = given == null || !MessageDigest.isEqual(given, expected)))
				}
			}
			get("/profiles") {
				if (call.authorized()) call.respond(store.profiles())
			}
			// Справочник референсов: целиком, если версия новее той, что у приложения (`since`), иначе 204
			get("/catalog") {
				if (call.authorized()) {
					val since = call.request.queryParameters["since"]?.toIntOrNull() ?: 0
					val current = catalog.current()
					if (current == null || current.second <= since) call.respond(HttpStatusCode.NoContent)
					else call.respondBytes(current.first.toByteArray(Charsets.UTF_8), ContentType.Application.Json)
				}
			}
			put("/profiles/{id}") {
				if (!call.authorized()) return@put
				val id = call.parameters["id"]!!
				if (!validId(id)) return@put call.respond(HttpStatusCode.BadRequest)
				store.putProfile(id, call.receive<ProfileMeta>())
				call.respond(HttpStatusCode.NoContent)
			}
			delete("/profiles/{id}") {
				if (!call.authorized()) return@delete
				call.respond(if (store.deleteProfile(call.parameters["id"]!!)) HttpStatusCode.NoContent else HttpStatusCode.NotFound)
			}
			// Копии базы на сервере: список и «сделать сейчас»
			get("/backups") {
				if (call.authorized()) call.respond(withContext(Dispatchers.IO) { backups?.info() ?: BackupsInfo(false, 0, emptyList()) })
			}
			post("/backups") {
				if (!call.authorized()) return@post
				if (backups == null || !backups.enabled) return@post call.respond(HttpStatusCode.NotFound)
				call.respond(withContext(Dispatchers.IO) { backups.run(force = true) })
			}
			// Файлы профиля (картинки препаратов, аватар). Имя — отпечаток содержимого, см. Store.putFile
			get("/profiles/{id}/files") {
				if (call.authorized()) call.respond(store.files(call.parameters["id"]!!))
			}
			put("/profiles/{id}/files/{name}") {
				if (!call.authorized()) return@put
				val name = call.parameters["name"]!!
				if (!validFileName(name)) return@put call.respond(HttpStatusCode.BadRequest)
				val length = call.request.contentLength() ?: return@put call.respond(HttpStatusCode.LengthRequired)
				if (length > MAX_FILE_BYTES) return@put call.respond(HttpStatusCode.PayloadTooLarge)
				val bytes = call.receive<ByteArray>()
				val mime = call.request.contentType().withoutParameters().toString().takeIf { it.startsWith("image/") } ?: "application/octet-stream"
				when (store.putFile(call.parameters["id"]!!, name, mime, bytes)) {
					null -> call.respond(HttpStatusCode.NotFound)
					false -> call.respond(HttpStatusCode.BadRequest)
					true -> call.respond(HttpStatusCode.NoContent)
				}
			}
			get("/profiles/{id}/files/{name}") {
				if (!call.authorized()) return@get
				val file = store.file(call.parameters["id"]!!, call.parameters["name"]!!) ?: return@get call.respond(HttpStatusCode.NotFound)
				call.respondBytes(file.second, ContentType.parse(file.first))
			}
			post("/profiles/{id}/sync") {
				if (!call.authorized()) return@post
				val response = store.sync(call.parameters["id"]!!, call.receive<SyncRequest>())
				if (response == null) call.respond(HttpStatusCode.NotFound) else call.respond(response)
			}
		}
	}
}

/** Самый большой файл профиля: картинки на телефоне сжимаются, больше нескольких мегабайт не бывает. */
private const val MAX_FILE_BYTES = 10L * 1024 * 1024

/** Имя файла — 64 шестнадцатеричных знака отпечатка и расширение из букв и цифр. */
private fun validFileName(name: String) = Regex("[0-9a-f]{64}(\\.[a-z0-9]{1,5})?").matches(name)

private fun validId(id: String) = id.length in 1..64 && id.all { it.isLetterOrDigit() || it == '-' || it == '_' }
