package com.example.openhealth.data.backup

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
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
