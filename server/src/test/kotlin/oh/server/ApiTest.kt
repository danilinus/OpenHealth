package oh.server

import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.headers
import io.ktor.client.request.options
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.readRawBytes
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ApiTest {
	private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
	private val token = "test-token-0123456789"

	private fun withServer(trustLan: Boolean = false, remote: String = "127.0.0.1", block: suspend ApplicationTestBuilder.() -> Unit) {
		val file = File.createTempFile("fa-test", ".db").also { it.deleteOnExit() }
		val store = Store(file.path)
		try {
			testApplication {
				application { ohModule(store, token, trustLan = trustLan, remoteOf = { remote }) }
				block()
			}
		} finally {
			store.close()
		}
	}

	private suspend fun ApplicationTestBuilder.sync(profile: String, request: SyncRequest): SyncResponse {
		val response = client.post("/api/v1/profiles/$profile/sync") {
			bearerAuth(token)
			contentType(ContentType.Application.Json)
			setBody(json.encodeToString(request))
		}
		assertEquals(HttpStatusCode.OK, response.status)
		return json.decodeFromString(response.bodyAsText())
	}

	private suspend fun ApplicationTestBuilder.createProfile(id: String) {
		val r = client.put("/api/v1/profiles/$id") {
			bearerAuth(token)
			contentType(ContentType.Application.Json)
			setBody(json.encodeToString(ProfileMeta("Тест", "📒")))
		}
		assertEquals(HttpStatusCode.NoContent, r.status)
	}

	@Test
	fun catalogIsServedOnlyWhenNewer() = withServer {
		assertEquals(HttpStatusCode.Unauthorized, client.get("/api/v1/catalog").status)
		val full = client.get("/api/v1/catalog?since=0") { bearerAuth(token) }
		assertEquals(HttpStatusCode.OK, full.status)
		val version = Catalog.version(full.bodyAsText())!!
		assertTrue(version > 0)
		assertEquals(HttpStatusCode.NoContent, client.get("/api/v1/catalog?since=$version") { bearerAuth(token) }.status)
	}

	@Test
	fun catalogFromDataFolderWinsWhenNewer() {
		val override = File.createTempFile("references", ".json").also { it.deleteOnExit() }
		val bundled = Catalog().current()!!.second
		override.writeText("""{"version": ${bundled + 1}, "labs": []}""")
		assertEquals(bundled + 1, Catalog(override).current()!!.second)
		override.writeText("""{"version": 0}""")
		assertEquals(bundled, Catalog(override).current()!!.second)
	}

	@Test
	fun requiresTheToken() = withServer {
		assertEquals(HttpStatusCode.Unauthorized, client.get("/api/v1/profiles").status)
		assertEquals(HttpStatusCode.Unauthorized, client.get("/api/v1/profiles") { bearerAuth("wrong") }.status)
		assertEquals(HttpStatusCode.OK, client.get("/api/v1/ping") { bearerAuth(token) }.status)
	}

	@Test
	fun profilesAreListedAndSyncOfUnknownProfileIs404() = withServer {
		createProfile("l1")
		val list: List<ProfileInfo> = json.decodeFromString(client.get("/api/v1/profiles") { bearerAuth(token) }.bodyAsText())
		assertEquals(listOf("l1"), list.map { it.id })
		assertEquals("📒", list.single().sex)
		val r = client.post("/api/v1/profiles/nope/sync") {
			bearerAuth(token); contentType(ContentType.Application.Json); setBody(json.encodeToString(SyncRequest()))
		}
		assertEquals(HttpStatusCode.NotFound, r.status)
	}

	@Test
	fun pushedDocumentsReachAnotherClient() = withServer {
		createProfile("l1")
		val first = sync("l1", SyncRequest(0, listOf(Push("operations", "o1", 0, false, "{\"a\":1}"), Push("accounts", "a1", 0, false, "{}"))))
		assertEquals(2, first.accepted.size)
		assertEquals(2L, first.rev)
		assertTrue(first.changes.isEmpty(), "свои изменения обратно не приходят")

		val second = sync("l1", SyncRequest(0))
		assertEquals(setOf("o1", "a1"), second.changes.map { it.id }.toSet())
		assertEquals("{\"a\":1}", second.changes.first { it.id == "o1" }.data)

		val none = sync("l1", SyncRequest(second.rev))
		assertTrue(none.changes.isEmpty())
	}

	@Test
	fun staleBaseRevIsAConflictAndServerKeepsItsVersion() = withServer {
		createProfile("l1")
		val created = sync("l1", SyncRequest(0, listOf(Push("operations", "o1", 0, false, "v1"))))
		val rev1 = created.accepted.single().rev
		// устройство A правит с версии rev1
		val a = sync("l1", SyncRequest(created.rev, listOf(Push("operations", "o1", rev1, false, "A"))))
		assertEquals(1, a.accepted.size)
		// устройство B правит с той же устаревшей версии rev1
		val b = sync("l1", SyncRequest(created.rev, listOf(Push("operations", "o1", rev1, false, "B"))))
		assertEquals(0, b.accepted.size)
		assertEquals(1, b.conflicts.size)
		assertEquals("A", b.changes.single { it.id == "o1" }.data, "клиент получает победившую версию")
	}

	@Test
	fun deletionIsSyncedAsATombstone() = withServer {
		createProfile("l1")
		val created = sync("l1", SyncRequest(0, listOf(Push("operations", "o1", 0, false, "x"))))
		val rev = created.accepted.single().rev
		val deleted = sync("l1", SyncRequest(created.rev, listOf(Push("operations", "o1", rev, true, ""))))
		assertEquals(1, deleted.accepted.size)
		val other = sync("l1", SyncRequest(created.rev))
		assertTrue(other.changes.single().deleted)
	}

	@Test
	fun corsAllowsTheDesktopShellOrigin() = withServer {
		val r = client.get("/api/v1/ping") {
			bearerAuth(token)
			headers.append("Origin", "http://tauri.localhost")
		}
		assertEquals("*", r.headers["Access-Control-Allow-Origin"])
		val pre = client.options("/api/v1/profiles/x/sync") {
			headers.append("Origin", "http://tauri.localhost")
			headers.append("Access-Control-Request-Method", "POST")
			headers.append("Access-Control-Request-Headers", "authorization,content-type")
		}
		assertEquals(HttpStatusCode.OK, pre.status)
	}

	@Test
	fun homeNetworkNeedsNoTokenOnlyWhenEnabledAndDirect() {
		withServer(trustLan = true, remote = "192.168.1.50") {
			val open = client.get("/api/v1/ping")
			assertEquals(HttpStatusCode.OK, open.status)
			assertTrue(json.decodeFromString<Pong>(open.bodyAsText()).open)
			assertEquals(HttpStatusCode.OK, client.get("/api/v1/profiles").status)
			// со своим токеном запрос не «открытый»
			assertTrue(!json.decodeFromString<Pong>(client.get("/api/v1/ping") { bearerAuth(token) }.bodyAsText()).open)
			// через прокси (заголовки) — только по токену
			assertEquals(HttpStatusCode.Unauthorized, client.get("/api/v1/ping") { headers.append("X-Forwarded-For", "203.0.113.5") }.status)
			assertEquals(HttpStatusCode.Unauthorized, client.get("/api/v1/ping") { headers.append("CF-Connecting-IP", "203.0.113.5") }.status)
		}
		// выключено (по умолчанию) — токен нужен всегда
		withServer(trustLan = false, remote = "192.168.1.50") { assertEquals(HttpStatusCode.Unauthorized, client.get("/api/v1/ping").status) }
		// адрес самой машины (прокси или туннель на том же компьютере) и публичные адреса — только по токену
		withServer(trustLan = true, remote = "127.0.0.1") { assertEquals(HttpStatusCode.Unauthorized, client.get("/api/v1/ping").status) }
		withServer(trustLan = true, remote = "8.8.8.8") { assertEquals(HttpStatusCode.Unauthorized, client.get("/api/v1/ping").status) }
	}

	@Test
	fun lanTrustRecognisesPrivateRangesOnly() {
		for (ok in listOf("192.168.0.5", "10.1.2.3", "172.16.0.1", "172.31.255.1", "169.254.3.4", "fd12:3456::1", "fe80::1%eth0", "::ffff:192.168.1.9")) assertTrue(LanTrust.isPrivate(ok), ok)
		for (bad in listOf("127.0.0.1", "::1", "8.8.8.8", "172.32.0.1", "100.64.0.1", "203.0.113.9", "localhost", "example.com", "0.0.0.0", "2001:db8::1", "")) assertTrue(!LanTrust.isPrivate(bad), bad)
	}

	@Test
	fun backupsAreListedAndMadeOnRequest() {
		val dir = java.nio.file.Files.createTempDirectory("fa-api-backups").toFile()
		val store = Store(File(dir, "openhealth.db").path)
		val backups = Backups(store, File(dir, "backups"), keep = 3)
		try {
			testApplication {
				application { ohModule(store, token, backups = backups) }
				assertEquals(HttpStatusCode.Unauthorized, client.get("/api/v1/backups").status)
				val empty = json.decodeFromString<BackupsInfo>(client.get("/api/v1/backups") { bearerAuth(token) }.bodyAsText())
				assertTrue(empty.enabled)
				assertEquals(0, empty.items.size)
				store.putProfile("a", ProfileMeta("Тест"))
				val run = json.decodeFromString<BackupRun>(client.post("/api/v1/backups") { bearerAuth(token) }.bodyAsText())
				assertTrue(run.made)
				val listed = json.decodeFromString<BackupsInfo>(client.get("/api/v1/backups") { bearerAuth(token) }.bodyAsText())
				assertEquals(listOf(run.name), listed.items.map { it.name })
			}
		} finally { store.close(); dir.deleteRecursively() }
	}

	@Test
	fun filesAreStoredByContentHashAndServedBack() = withServer {
		createProfile("p1")
		val bytes = ByteArray(2000) { (it % 251).toByte() }
		val name = sha256(bytes) + ".jpg"
		suspend fun put(profile: String, fileName: String, body: ByteArray, token: String? = this@ApiTest.token) = client.put("/api/v1/profiles/$profile/files/$fileName") {
			token?.let { bearerAuth(it) }
			contentType(ContentType.Image.JPEG)
			setBody(body)
		}
		assertEquals(HttpStatusCode.Unauthorized, put("p1", name, bytes, token = null).status)
		assertEquals(HttpStatusCode.NoContent, put("p1", name, bytes).status)
		// повторная загрузка того же содержимого ничего не меняет
		assertEquals(HttpStatusCode.NoContent, put("p1", name, bytes).status)
		val got = client.get("/api/v1/profiles/p1/files/$name") { bearerAuth(token) }
		assertEquals(HttpStatusCode.OK, got.status)
		assertEquals("image/jpeg", got.headers["Content-Type"])
		assertTrue(got.readRawBytes().contentEquals(bytes))
		assertEquals(listOf(FileInfo(name, 2000)), json.decodeFromString<List<FileInfo>>(client.get("/api/v1/profiles/p1/files") { bearerAuth(token) }.bodyAsText()))
		// имя не совпадает с содержимым, неверное имя, чужой профиль, нет профиля
		assertEquals(HttpStatusCode.BadRequest, put("p1", name, bytes.reversedArray()).status)
		assertEquals(HttpStatusCode.BadRequest, put("p1", "photo.jpg", bytes).status)
		assertEquals(HttpStatusCode.NotFound, put("nope", name, bytes).status)
		assertEquals(HttpStatusCode.NotFound, client.get("/api/v1/profiles/p1/files/${sha256(byteArrayOf(1))}") { bearerAuth(token) }.status)
		assertEquals(emptyList(), json.decodeFromString<List<FileInfo>>(client.get("/api/v1/profiles/p2/files") { bearerAuth(token) }.bodyAsText()))
	}
}
