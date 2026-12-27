package com.example.openhealth.data.backup

import com.example.openhealth.R
import com.example.openhealth.data.UserException
import androidx.annotation.StringRes
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Документ профиля в копии: те же `type`, `id` и JSON-содержимое, что и в обмене с сервером. */
@Serializable
data class BackupDoc(val type: String, val id: String, val data: String)

/** Профиль в копии. [images] — картинки профиля: ключ «папка/имя файла», значение — содержимое в Base64. */
@Serializable
data class BackupProfile(
	val id: String,
	val name: String,
	val sex: String,
	val docs: List<BackupDoc>,
	val images: Map<String, String> = emptyMap(),
)

@Serializable
data class BackupFile(
	val format: String = FORMAT,
	val version: Int = VERSION,
	val createdAt: Long,
	val profiles: List<BackupProfile>,
	/** Настройки приложения; `null` — их не сохраняли или файл старой версии. */
	val settings: SettingsBackup? = null,
) {
	companion object {
		const val FORMAT = "openhealth-backup"
		const val VERSION = 1
	}
}

/** Файл копии с паролем: тот же JSON, зашифрованный AES-256-GCM; ключ получается из пароля через PBKDF2. */
@Serializable
private data class BackupEnvelope(
	val format: String = ENCRYPTED_FORMAT,
	val version: Int = BackupFile.VERSION,
	val salt: String,
	val iv: String,
	val data: String,
)

private const val ENCRYPTED_FORMAT = "openhealth-backup-encrypted"

/** Файл не копия, повреждён или пароль не подошёл. Текст понятен пользователю. */
class BackupException(@StringRes textRes: Int, cause: Throwable? = null) : UserException(textRes, emptyList(), cause)

/**
 * Профили, которые попадут в копию: из [all] — только отмеченные [selected] (порядок как в [all]); `null` — все.
 * Отметки профилей, которых уже нет, ничего не добавляют.
 */
fun <P> backupSelection(all: List<P>, selected: Set<String>?, id: (P) -> String): List<P> =
	if (selected == null) all else all.filter { id(it) in selected }

/**
 * Формат файла резервной копии: JSON со всеми профилями, по желанию зашифрованный паролем. Чистая JVM-логика без Android,
 * поэтому покрыта юнит-тестами.
 */
object BackupCodec {
	private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
	private const val PBKDF2_ITERATIONS = 150_000
	private const val KEY_BITS = 256
	private const val TAG_BITS = 128

	/** Без пароля ключ ИИ-сервиса и токены серверов в файл не пишутся ([SettingsBackup.withoutSecrets]). */
	fun encode(file: BackupFile, password: String?): ByteArray {
		val safe = if (password.isNullOrEmpty()) file.copy(settings = file.settings?.withoutSecrets()) else file
		val plain = json.encodeToString(BackupFile.serializer(), safe).toByteArray(Charsets.UTF_8)
		if (password.isNullOrEmpty()) return plain
		val random = SecureRandom()
		val salt = ByteArray(16).also(random::nextBytes)
		val iv = ByteArray(12).also(random::nextBytes)
		val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
			init(Cipher.ENCRYPT_MODE, key(password, salt), GCMParameterSpec(TAG_BITS, iv))
		}
		val envelope = BackupEnvelope(
			salt = Base64.getEncoder().encodeToString(salt),
			iv = Base64.getEncoder().encodeToString(iv),
			data = Base64.getEncoder().encodeToString(cipher.doFinal(plain)),
		)
		return json.encodeToString(BackupEnvelope.serializer(), envelope).toByteArray(Charsets.UTF_8)
	}

	/** Файл зашифрован паролем: для чтения нужен пароль. */
	fun isEncrypted(bytes: ByteArray): Boolean = envelope(bytes) != null

	fun decode(bytes: ByteArray, password: String?): BackupFile {
		val plain = envelope(bytes)?.let { decrypt(it, password) } ?: bytes
		val file = try {
			json.decodeFromString(BackupFile.serializer(), plain.toString(Charsets.UTF_8))
		} catch (e: Exception) {
			throw BackupException(R.string.backup_error_format, e)
		}
		if (file.format != BackupFile.FORMAT) throw BackupException(R.string.backup_error_format)
		if (file.version > BackupFile.VERSION) throw BackupException(R.string.backup_error_newer)
		return file
	}

	private fun envelope(bytes: ByteArray): BackupEnvelope? = try {
		json.decodeFromString(BackupEnvelope.serializer(), bytes.toString(Charsets.UTF_8)).takeIf { it.format == ENCRYPTED_FORMAT }
	} catch (e: Exception) {
		null
	}

	private fun decrypt(envelope: BackupEnvelope, password: String?): ByteArray {
		if (password.isNullOrEmpty()) throw BackupException(R.string.backup_error_password_needed)
		return try {
			val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
				init(
					Cipher.DECRYPT_MODE,
					key(password, Base64.getDecoder().decode(envelope.salt)),
					GCMParameterSpec(TAG_BITS, Base64.getDecoder().decode(envelope.iv)),
				)
			}
			cipher.doFinal(Base64.getDecoder().decode(envelope.data))
		} catch (e: GeneralSecurityException) {
			// GCM проверяет подлинность: неверный пароль и повреждённый файл различить нельзя
			throw BackupException(R.string.backup_error_password, e)
		} catch (e: IllegalArgumentException) {
			throw BackupException(R.string.backup_error_damaged, e)
		}
	}

	private fun key(password: String, salt: ByteArray): SecretKeySpec {
		val spec = PBEKeySpec(password.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_BITS)
		val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
		return SecretKeySpec(bytes, "AES")
	}
}
