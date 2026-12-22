package com.example.openhealth.data.backup

import com.example.openhealth.data.labs.AiConfig
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BackupCodecTest {
	private val file = BackupFile(
		createdAt = 42L,
		profiles = listOf(
			BackupProfile(
				id = "p1", name = "[test] Профиль", sex = "UNSPECIFIED",
				docs = listOf(BackupDoc("records", "r1", """{"values":{"weight":"70.5"}}""")),
				images = mapOf("avatars/a.jpg" to "AAEC"),
			),
		),
	)

	@Test
	fun plainRoundTrip() {
		val bytes = BackupCodec.encode(file, null)
		assertFalse(BackupCodec.isEncrypted(bytes))
		assertEquals(file, BackupCodec.decode(bytes, null))
	}

	@Test
	fun encryptedRoundTripNeedsPassword() {
		val bytes = BackupCodec.encode(file, "пароль-123")
		assertTrue(BackupCodec.isEncrypted(bytes))
		assertEquals(file, BackupCodec.decode(bytes, "пароль-123"))
		assertFailsWith<BackupException> { BackupCodec.decode(bytes, null) }
		assertFailsWith<BackupException> { BackupCodec.decode(bytes, "другой") }
	}

	@Test
	fun encryptedFileDoesNotLeakContent() {
		val text = BackupCodec.encode(file, "secret").toString(Charsets.UTF_8)
		assertFalse("weight" in text)
		assertFalse("Профиль" in text)
	}

	@Test
	fun foreignFileIsRejected() {
		assertFailsWith<BackupException> { BackupCodec.decode("""{"a":1}""".toByteArray(), null) }
		assertFailsWith<BackupException> { BackupCodec.decode(ByteArray(10), null) }
	}

	@Test
	fun newerVersionIsRejected() {
		val newer = BackupCodec.encode(file.copy(version = BackupFile.VERSION + 1), null)
		assertFailsWith<BackupException> { BackupCodec.decode(newer, null) }
	}

	private val settings = SettingsBackup(
		app = AppPreferences(themeMode = "DARK", amoled = true, snoozeMinutes = 15, reportFlags = setOf("A")),
		health = mapOf("p1" to HealthLink(true, setOf("WEIGHT"), setOf("PULSE"))),
		ai = AiConfig("OPENAI", "https://ai.example/v1", "test-key-1", "model-1"),
		servers = mapOf("p1" to ServerLink("https://server.example", "test-token-1")),
	)

	@Test
	fun settingsWithPasswordKeepSecrets() {
		val full = file.copy(settings = settings)
		assertEquals(full, BackupCodec.decode(BackupCodec.encode(full, "пароль"), "пароль"))
	}

	@Test
	fun settingsWithoutPasswordHaveNoSecrets() {
		val bytes = BackupCodec.encode(file.copy(settings = settings), null)
		val text = bytes.toString(Charsets.UTF_8)
		assertFalse("test-key-1" in text)
		assertFalse("test-token-1" in text)
		val read = BackupCodec.decode(bytes, null).settings!!
		assertEquals(settings.app, read.app)
		assertEquals(settings.health, read.health)
		assertEquals("model-1", read.ai?.model)
		assertTrue(read.secretsOmitted)
		// Нечего было убирать — и предупреждать не о чем
		assertFalse(SettingsBackup(ai = settings.ai!!.copy(key = "")).withoutSecrets().secretsOmitted)
	}

	@Test
	fun oldFileHasNoSettings() {
		val old = """{"format":"openhealth-backup","version":1,"createdAt":1,"profiles":[]}"""
		assertNull(BackupCodec.decode(old.toByteArray(), null).settings)
	}

	@Test
	fun restoredAiKeepsDeviceKeyOfSameService() {
		val stripped = settings.withoutSecrets()
		val device = settings.ai!!.copy(key = "device-key", model = "old")
		assertEquals(settings.ai!!.copy(key = "device-key"), stripped.mergedAi(device))
		assertEquals("", stripped.mergedAi(device.copy(url = "https://other.example"))?.key)
		assertEquals(settings.ai, settings.mergedAi(device))
		assertEquals(device, SettingsBackup().mergedAi(device))
	}

	@Test
	fun partialSelectionKeepsOnlyCheckedProfiles() {
		val all = listOf("p1", "p2", "p3").map { BackupProfile(it, "[test] $it", "UNSPECIFIED", emptyList()) }
		assertEquals(all, backupSelection(all, null) { it.id })
		val part = backupSelection(all, setOf("p3", "p1", "gone")) { it.id }
		assertEquals(listOf("p1", "p3"), part.map { it.id })
		assertTrue(backupSelection(all, emptySet()) { it.id }.isEmpty())
		// Копия из части профилей читается так же, как полная
		val partial = BackupFile(createdAt = 1L, profiles = part)
		assertEquals(partial, BackupCodec.decode(BackupCodec.encode(partial, "пароль"), "пароль"))
	}
}
