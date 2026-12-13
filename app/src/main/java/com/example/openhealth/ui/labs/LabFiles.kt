package com.example.openhealth.ui.labs

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.FileProvider
import com.example.openhealth.R
import com.example.openhealth.data.sync.SyncManager
import com.example.openhealth.domain.LabFile
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Файлы наборов анализов на устройстве: копии лежат во внутренней памяти (`files/labfiles`), наружу отдаются через
 * FileProvider. Оригинал у пользователя не трогается: его можно удалить, копия останется в наборе.
 */
internal object LabFiles {
	private fun dir(context: Context) = File(context.filesDir, SyncManager.LAB_FILES_FOLDER).apply { mkdirs() }

	/** Копирует выбранный документ [uri] в память приложения и возвращает файл набора [panelId] (ещё не сохранённый). */
	suspend fun import(context: Context, panelId: String, uri: Uri): LabFile = withContext(Dispatchers.IO) {
		val resolver = context.contentResolver
		var name: String? = null
		resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
			if (cursor.moveToFirst() && !cursor.isNull(0)) name = cursor.getString(0)
		}
		val mime = resolver.getType(uri) ?: mimeOf(name.orEmpty())
		val id = UUID.randomUUID().toString()
		val target = File(dir(context), "$id.${extensionOf(name, mime)}")
		val input = resolver.openInputStream(uri) ?: error("Не удалось открыть файл")
		input.use { source -> target.outputStream().use { source.copyTo(it) } }
		val now = System.currentTimeMillis()
		LabFile(id, panelId, name?.takeIf { it.isNotBlank() } ?: target.name, mime, target.absolutePath, target.length(), now, now)
	}

	/** Пустой файл для снимка камерой: камера пишет в него по адресу FileProvider. */
	fun newPhoto(context: Context): Pair<File, Uri> {
		val file = File(dir(context), "${UUID.randomUUID()}.jpg")
		return file to uri(context, file)
	}

	/** Файл набора из готового снимка [file] (камера уже записала его). */
	fun fromPhoto(panelId: String, file: File, name: String): LabFile {
		val now = System.currentTimeMillis()
		return LabFile(file.nameWithoutExtension, panelId, name, "image/jpeg", file.absolutePath, file.length(), now, now)
	}

	fun uri(context: Context, file: File): Uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)

	/** Открывает файл в подходящем приложении (просмотр картинок, PDF). */
	fun open(context: Context, file: LabFile) {
		val path = file.path?.let(::File)?.takeIf { it.isFile } ?: return missing(context)
		val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri(context, path), file.mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
		try {
			context.startActivity(intent)
		} catch (e: ActivityNotFoundException) {
			Toast.makeText(context, R.string.lab_file_no_app, Toast.LENGTH_SHORT).show()
		}
	}

	/** «Поделиться» файлом: отправить врачу, сохранить в другое место. */
	fun share(context: Context, file: LabFile) {
		val path = file.path?.let(::File)?.takeIf { it.isFile } ?: return missing(context)
		val send = Intent(Intent.ACTION_SEND).setType(file.mime).putExtra(Intent.EXTRA_STREAM, uri(context, path))
			.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
		context.startActivity(Intent.createChooser(send, file.name))
	}

	private fun missing(context: Context) = Toast.makeText(context, R.string.lab_file_missing, Toast.LENGTH_SHORT).show()

	/**
	 * Файлы из [others] с тем же содержимым, что у [file]: тот же бланк уже прикреплён к другому набору. Сначала
	 * сравнивается размер, совпавшие — по SHA-256.
	 */
	suspend fun copiesOf(file: LabFile, others: List<LabFile>): List<LabFile> = withContext(Dispatchers.IO) {
		val own = file.path?.let(::File)?.takeIf { it.isFile } ?: return@withContext emptyList()
		val size = own.length()
		val sameSize = others.filter { o ->
			o.id != file.id && !o.deleted && o.path != file.path && o.path?.let(::File)?.let { it.isFile && it.length() == size } == true
		}
		if (sameSize.isEmpty()) return@withContext emptyList()
		val hash = sha256(own)
		sameSize.filter { sha256(File(it.path!!)) == hash }
	}

	private fun sha256(file: File): String {
		val digest = java.security.MessageDigest.getInstance("SHA-256")
		file.inputStream().use { input ->
			val buffer = ByteArray(64 * 1024)
			while (true) {
				val read = input.read(buffer)
				if (read < 0) break
				digest.update(buffer, 0, read)
			}
		}
		return digest.digest().joinToString("") { "%02x".format(it) }
	}

	/** Название набора для сообщений: своё название или дата. */
	fun panelLabel(panel: com.example.openhealth.domain.LabPanel?, date: (java.time.LocalDate) -> String): String =
		panel?.let { p -> p.name.takeIf { it.isNotBlank() }?.let { "$it, ${date(p.date)}" } ?: date(p.date) }.orEmpty()

	/** Удаляет копию файла с устройства (запись в базе удаляется отдельно). */
	suspend fun remove(path: String?) = withContext(Dispatchers.IO) { path?.let { File(it).delete() } }

	fun isImage(mime: String) = mime.startsWith("image/")

	fun isPdf(mime: String) = mime == "application/pdf"

	/** Распознаётся на телефоне: PDF с текстом и картинки (OCR). */
	fun isReadable(mime: String) = isPdf(mime) || isImage(mime)

	/** Превью файла стороной не меньше [size] px: картинка с учётом поворота из EXIF или первая страница PDF. */
	suspend fun preview(path: String, mime: String, size: Int): ImageBitmap? = withContext(Dispatchers.IO) {
		cache.get(path)?.let { return@withContext it }
		val bitmap = try {
			when {
				isImage(mime) -> decodeImage(path, size)
				isPdf(mime) -> renderPdf(path, size)
				else -> null
			}
		} catch (e: Exception) {
			null
		}
		bitmap?.asImageBitmap()?.also { cache.put(path, it) }
	}

	private val cache = android.util.LruCache<String, ImageBitmap>(32)

	private fun decodeImage(path: String, size: Int): Bitmap? {
		val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
		BitmapFactory.decodeFile(path, bounds)
		val side = minOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
		var sample = 1
		while (side / (sample * 2) >= size) sample *= 2
		val bitmap = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
		val degrees = when (ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
			ExifInterface.ORIENTATION_ROTATE_90 -> 90f
			ExifInterface.ORIENTATION_ROTATE_180 -> 180f
			ExifInterface.ORIENTATION_ROTATE_270 -> 270f
			else -> 0f
		}
		if (degrees == 0f) return bitmap
		return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(degrees) }, true)
	}

	private fun renderPdf(path: String, size: Int): Bitmap? =
		ParcelFileDescriptor.open(File(path), ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
			PdfRenderer(descriptor).use { renderer ->
				if (renderer.pageCount == 0) return null
				renderer.openPage(0).use { page ->
					val scale = size.toFloat() / minOf(page.width, page.height).coerceAtLeast(1)
					val bitmap = Bitmap.createBitmap((page.width * scale).toInt().coerceAtLeast(1), (page.height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
					// Страница PDF прозрачная: подложка белая, как у бумаги (это содержимое документа, а не цвет темы)
					bitmap.eraseColor(android.graphics.Color.WHITE)
					page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
					bitmap
				}
			}
		}

	private fun mimeOf(name: String): String =
		MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase()) ?: "application/octet-stream"

	private fun extensionOf(name: String?, mime: String): String {
		val fromName = name?.substringAfterLast('.', "")?.lowercase()?.takeIf { it.matches(Regex("[a-z0-9]{1,5}")) }
		return fromName ?: MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "bin"
	}
}
