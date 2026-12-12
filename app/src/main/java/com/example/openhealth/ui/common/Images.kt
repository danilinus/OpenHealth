package com.example.openhealth.ui.common

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Копирует выбранную в галерее картинку в файлы приложения и возвращает её путь. Имя уникально: кэш изображений не путается. */
suspend fun storeImage(context: Context, folder: String, id: String, uri: Uri): String = withContext(Dispatchers.IO) {
	val dir = File(context.filesDir, folder).apply { mkdirs() }
	val target = File(dir, "$id-${System.currentTimeMillis()}.jpg")
	val input = context.contentResolver.openInputStream(uri) ?: error("Не удалось открыть изображение")
	input.use { source -> target.outputStream().use { source.copyTo(it) } }
	target.absolutePath
}

/**
 * Отпускает картинку: файл удаляется, только если его не использует никто другой ([usedElsewhere] — пути картинок
 * других препаратов и наборов). Одна картинка может стоять у нескольких: при выборе из уже добавленных файл не копируется.
 */
suspend fun releaseImage(path: String?, usedElsewhere: Collection<String>) {
	if (path != null && path !in usedElsewhere) removeImage(path)
}

/** Удаляет ранее сохранённую картинку. */
suspend fun removeImage(path: String?) = withContext(Dispatchers.IO) {
	path?.let { File(it).delete() }
}

/** Декодирует картинку, уменьшая её так, чтобы сторона была не меньше [size] пикселей. */
private fun decodeSampled(path: String, size: Int): ImageBitmap? {
	val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
	BitmapFactory.decodeFile(path, bounds)
	val side = maxOf(bounds.outWidth, bounds.outHeight, 1)
	var sample = 1
	while (side / (sample * 2) >= size) sample *= 2
	return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
}

/** Недавно декодированные картинки: путь уникален для каждого сохранённого файла, поэтому устаревания нет. */
private val decoded = android.util.LruCache<String, ImageBitmap>(24)

/** Круглая картинка из файла; если файла нет — [fallback]. */
@Composable
fun LocalImage(path: String?, size: Dp, modifier: Modifier = Modifier, fallback: @Composable () -> Unit) {
	// Уже декодированная картинка показывается сразу, без мигания инициалами при переходе между экранами
	val bitmap by produceState(path?.let { decoded.get(it) }, path) {
		value = path?.let { p ->
			decoded.get(p) ?: withContext(Dispatchers.IO) { decodeSampled(p, 256) }?.also { decoded.put(p, it) }
		}
	}
	Box(modifier.size(size).clip(CircleShape), contentAlignment = Alignment.Center) {
		val image = bitmap
		if (image != null) {
			Image(image, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
		} else {
			fallback()
		}
	}
}

/** Аватар профиля: фото, а без него — инициалы на цветной основе (цвет выбирается по имени из токенов темы). */
@Composable
fun ProfileAvatar(name: String, path: String?, size: Dp, modifier: Modifier = Modifier) {
	val colors = MaterialTheme.colorScheme
	val (background, foreground) = remember(name, colors) {
		when (abs(name.hashCode()) % 3) {
			0 -> colors.primaryContainer to colors.onPrimaryContainer
			1 -> colors.secondaryContainer to colors.onSecondaryContainer
			else -> colors.tertiaryContainer to colors.onTertiaryContainer
		}
	}
	LocalImage(path, size, modifier) {
		Box(Modifier.fillMaxSize().background(background), contentAlignment = Alignment.Center) {
			Text(initials(name), style = MaterialTheme.typography.titleMediumEmphasized, color = foreground)
		}
	}
}

/** Инициалы: первые буквы первых двух слов, заглавные. */
fun initials(name: String): String =
	// Пометки в скобках («[test] Мама») и знаки не в счёт: инициалы — первые буквы слов
	(name.replace(Regex("\\[.*?]|\\(.*?\\)"), " ").takeIf { it.isNotBlank() } ?: name)
		.split(Regex("\\s+")).mapNotNull { word -> word.firstOrNull { it.isLetterOrDigit() } }.take(2)
		.joinToString("") { it.uppercaseChar().toString() }
