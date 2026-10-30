package com.example.openhealth.data.sync

import android.content.Context
import java.io.File
import java.security.MessageDigest

/**
 * Картинки профиля в обмене с сервером: аватар и фото препаратов. Файл на сервере называется отпечатком своего содержимого
 * (SHA-256) с расширением, поэтому одинаковая картинка на двух устройствах — один и тот же файл, а новая картинка — новое имя.
 * В документе профиля или препарата хранится только это имя; сам файл загружается до документа и скачивается после него.
 */
class ImageSync(private val context: Context) {
	private data class Known(val length: Long, val modified: Long, val name: String)

	private val known = HashMap<String, Known>()

	/** Имя файла [path] на сервере; `null` — пути нет или файла нет. Отпечаток запоминается, пока файл не изменился. */
	@Synchronized
	fun nameOf(path: String?): String? {
		val file = path?.let(::File)?.takeIf { it.isFile } ?: return null
		known[file.path]?.takeIf { it.length == file.length() && it.modified == file.lastModified() }?.let { return it.name }
		val digest = MessageDigest.getInstance("SHA-256")
		file.inputStream().use { input ->
			val buffer = ByteArray(64 * 1024)
			while (true) {
				val n = input.read(buffer)
				if (n < 0) break
				digest.update(buffer, 0, n)
			}
		}
		val extension = file.extension.lowercase().takeIf { it.matches(Regex("[a-z0-9]{1,5}")) } ?: "jpg"
		val name = digest.digest().joinToString("") { "%02x".format(it) } + "." + extension
		known[file.path] = Known(file.length(), file.lastModified(), name)
		return name
	}

	/** Место для скачанного файла [name]: папка [folder] во внутренней памяти приложения (там же, где свои картинки). */
	fun fileFor(folder: String, name: String): File = File(File(context.filesDir, folder).apply { mkdirs() }, name)
}
