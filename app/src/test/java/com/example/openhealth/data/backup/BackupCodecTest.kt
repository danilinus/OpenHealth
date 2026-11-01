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
}
