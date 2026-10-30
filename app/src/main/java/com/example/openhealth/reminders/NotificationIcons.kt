package com.example.openhealth.reminders

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorNode
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.toPath
import androidx.core.content.ContextCompat
import com.example.openhealth.R
import com.example.openhealth.domain.Medication
import com.example.openhealth.domain.Profile
import com.example.openhealth.ui.common.initials
import com.example.openhealth.domain.RecordType
import com.example.openhealth.ui.common.iconRes
import com.example.openhealth.ui.profile.recordIcon
import java.io.File

/**
 * Крупный значок уведомления: картинка препарата или значок его формы; для записи — значок вида. Рисуется в круге
 * фиксированной палитры значков приложения (системные цвета темы в уведомлении недоступны).
 */
internal object NotificationIcons {
	private const val SIZE_DP = 48

	fun medication(context: Context, medication: Medication, profile: Profile? = null): Bitmap {
		val size = pixels(context)
		return badged(context, base = medicationBase(context, medication, size), profile = profile)
	}

	private fun medicationBase(context: Context, medication: Medication, size: Int): Bitmap {
		medication.imagePath?.let { path -> photo(path, size)?.let { return it } }
		return circle(context, size) { canvas, inner ->
			val drawable = ContextCompat.getDrawable(context, medication.form.iconRes())?.mutate() ?: return@circle
			drawable.setTint(context.getColor(R.color.logo_a1_800))
			drawable.setBounds(inner.left.toInt(), inner.top.toInt(), inner.right.toInt(), inner.bottom.toInt())
			drawable.draw(canvas)
		}
	}

	fun record(context: Context, type: RecordType, profile: Profile? = null): Bitmap =
		badged(
			context,
			base = circle(context, pixels(context)) { canvas, inner -> drawVector(canvas, recordIcon(type), inner, context.getColor(R.color.logo_a1_800)) },
			profile = profile,
		)

	/** Крупный значок объединённого уведомления: аватар профиля (фото или инициалы) в круге. */
	fun profile(context: Context, profile: Profile): Bitmap = avatar(context, profile, pixels(context))

	/**
	 * Добавляет к значку маленький аватар профиля в левом нижнем углу, без обводки: сразу видно, чьё это уведомление.
	 * Основной значок слегка уменьшается, а аватар центрируется на его краю так, чтобы целиком оставаться в границах
	 * картинки и ничего не обрезалось. Без [profile] значок остаётся как был.
	 */
	private fun badged(context: Context, base: Bitmap, profile: Profile?): Bitmap {
		if (profile == null) return base
		val size = base.width
		val result = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
		val canvas = Canvas(result)
		val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
		// значок — круг радиусом 0.46 стороны по центру; центр аватара — на его краю под углом 225°
		val radius = size * 0.46f
		canvas.drawBitmap(base, null, RectF(size / 2f - radius, size / 2f - radius, size / 2f + radius, size / 2f + radius), paint)
		val badge = size * 0.34f
		val edge = radius * 0.7071f
		val cx = size / 2f - edge
		val cy = size / 2f + edge
		canvas.drawBitmap(avatar(context, profile, badge.toInt()), cx - badge / 2f, cy - badge / 2f, paint)
		return result
	}

	/** Аватар профиля кругом: фото, а без него — инициалы на фоне палитры. */
	private fun avatar(context: Context, profile: Profile, size: Int): Bitmap {
		profile.avatarPath?.let { path -> photo(path, size)?.let { return it } }
		val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
		val canvas = Canvas(bitmap)
		canvas.drawCircle(size / 2f, size / 2f, size / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = context.getColor(R.color.logo_a1_800) })
		val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
			color = context.getColor(R.color.logo_a1_200)
			textSize = size * 0.46f
			textAlign = Paint.Align.CENTER
			typeface = android.graphics.Typeface.DEFAULT_BOLD
		}
		val baseline = size / 2f - (text.ascent() + text.descent()) / 2f
		canvas.drawText(initials(profile.name).ifEmpty { "?" }, size / 2f, baseline, text)
		return bitmap
	}

	private fun pixels(context: Context): Int = (SIZE_DP * context.resources.displayMetrics.density).toInt()

	/** Круг с фоном палитры; [draw] рисует значок в квадрате [inner] с отступом по четверти стороны. */
	private fun circle(context: Context, size: Int, draw: (Canvas, RectF) -> Unit): Bitmap {
		val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
		val canvas = Canvas(bitmap)
		val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = context.getColor(R.color.logo_a1_200) }
		canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint)
		val pad = size / 4f
		draw(canvas, RectF(pad, pad, size - pad, size - pad))
		return bitmap
	}

	/** Картинка препарата, обрезанная кругом; `null`, если файла нет или он не читается. */
	private fun photo(path: String, size: Int): Bitmap? {
		if (!File(path).exists()) return null
		val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
		BitmapFactory.decodeFile(path, bounds)
		var sample = 1
		while (maxOf(bounds.outWidth, bounds.outHeight, 1) / (sample * 2) >= size) sample *= 2
		val source = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
		val side = minOf(source.width, source.height)
		val square = Bitmap.createBitmap(source, (source.width - side) / 2, (source.height - side) / 2, side, side)
		val result = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
		val canvas = Canvas(result)
		canvas.drawCircle(size / 2f, size / 2f, size / 2f, Paint(Paint.ANTI_ALIAS_FLAG))
		val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { xfermode = android.graphics.PorterDuffXfermode(PorterDuff.Mode.SRC_IN) }
		canvas.drawBitmap(square, null, RectF(0f, 0f, size.toFloat(), size.toFloat()), paint)
		return result
	}

	/** Рисует векторный значок Compose (контуры путей, без градиентов) в [bounds]. */
	private fun drawVector(canvas: Canvas, icon: ImageVector, bounds: RectF, color: Int) {
		val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
			style = Paint.Style.FILL
			colorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN)
		}
		canvas.save()
		canvas.translate(bounds.left, bounds.top)
		canvas.scale(bounds.width() / icon.viewportWidth, bounds.height() / icon.viewportHeight)
		drawNode(canvas, icon.root, paint)
		canvas.restore()
	}

	private fun drawNode(canvas: Canvas, node: VectorNode, paint: Paint) {
		when (node) {
			is VectorGroup -> {
				canvas.save()
				val matrix = Matrix().apply {
					postTranslate(-node.pivotX, -node.pivotY)
					postScale(node.scaleX, node.scaleY)
					postRotate(node.rotation)
					postTranslate(node.pivotX + node.translationX, node.pivotY + node.translationY)
				}
				canvas.concat(matrix)
				node.forEach { drawNode(canvas, it, paint) }
				canvas.restore()
			}
			is VectorPath -> {
				val path = node.pathData.toPath().asAndroidPath()
				path.fillType = if (node.pathFillType == androidx.compose.ui.graphics.PathFillType.EvenOdd) android.graphics.Path.FillType.EVEN_ODD else android.graphics.Path.FillType.WINDING
				canvas.drawPath(path, paint)
			}
		}
	}
}
