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
import com.example.openhealth.domain.RecordType
import com.example.openhealth.ui.common.iconRes
import com.example.openhealth.ui.profile.recordIcon
import com.example.openhealth.ui.theme.IconColors
import java.io.File

/**
 * Крупный значок уведомления: картинка препарата или значок его формы; для записи — значок вида. Рисуется в круге
 * цвета профиля ([IconColors]); без него — палитры значков приложения (тема Compose в уведомлении недоступна).
 */
internal object NotificationIcons {
	private const val SIZE_DP = 48

	/** Палитра значков приложения: системный акцент (Android 12+) или фирменный зелёный. */
	private fun appColors(context: Context) = IconColors(context.getColor(R.color.logo_a1_200), context.getColor(R.color.logo_a1_800))

	fun medication(context: Context, medication: Medication, profileColors: IconColors? = null): Bitmap {
		val colors = profileColors ?: appColors(context)
		val size = pixels(context)
		medication.imagePath?.let { path -> photo(path, size)?.let { return it } }
		return circle(size, colors.background) { canvas, inner ->
			val drawable = ContextCompat.getDrawable(context, medication.form.iconRes())?.mutate() ?: return@circle
			drawable.setTint(colors.content)
			drawable.setBounds(inner.left.toInt(), inner.top.toInt(), inner.right.toInt(), inner.bottom.toInt())
			drawable.draw(canvas)
		}
	}

	/**
	 * Общий значок нескольких лекарств: значки препаратов (картинка или форма) в круге палитры — два рядом, три
	 * треугольником, четыре и больше квадратом (на четвёртом месте при избытке — «+N»).
	 */
	fun group(context: Context, medications: List<Medication>, profileColors: IconColors? = null): Bitmap {
		val colors = profileColors ?: appColors(context)
		val size = pixels(context)
		val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
		val canvas = Canvas(bitmap)
		val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colors.background }
		canvas.drawCircle(size / 2f, size / 2f, size / 2f, fill)
		val total = medications.size
		val shown = if (total > 4) 3 else total
		// центры и диаметр мелких значков — доли стороны
		val (centers, diameter) = when (total.coerceAtMost(4)) {
			1 -> listOf(0.5f to 0.5f) to 0.64f
			2 -> listOf(0.3f to 0.5f, 0.7f to 0.5f) to 0.5f
			3 -> listOf(0.5f to 0.28f, 0.28f to 0.7f, 0.72f to 0.7f) to 0.44f
			else -> listOf(0.28f to 0.28f, 0.72f to 0.28f, 0.28f to 0.72f, 0.72f to 0.72f) to 0.42f
		}
		val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
			style = Paint.Style.STROKE
			strokeWidth = size / 40f
			color = colors.content
			alpha = 90
		}
		val side = size * diameter
		medications.take(shown).forEachIndexed { index, medication ->
			val (cx, cy) = centers[index]
			val rect = RectF(size * cx - side / 2, size * cy - side / 2, size * cx + side / 2, size * cy + side / 2)
			canvas.drawBitmap(medication(context, medication, colors), null, rect, Paint(Paint.FILTER_BITMAP_FLAG))
			canvas.drawCircle(rect.centerX(), rect.centerY(), side / 2, ring)
		}
		if (total > 4) {
			val (cx, cy) = centers[3]
			val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
				color = colors.content
				textAlign = Paint.Align.CENTER
				textSize = side * 0.55f
				isFakeBoldText = true
			}
			canvas.drawText("+${total - 3}", size * cx, size * cy + text.textSize * 0.35f, text)
		}
		return bitmap
	}

	fun record(context: Context, type: RecordType, profileColors: IconColors? = null): Bitmap {
		val colors = profileColors ?: appColors(context)
		return circle(pixels(context), colors.background) { canvas, inner -> drawVector(canvas, recordIcon(type), inner, colors.content) }
	}

	private fun pixels(context: Context): Int = (SIZE_DP * context.resources.displayMetrics.density).toInt()

	/** Круг цвета [background]; [draw] рисует значок в квадрате [inner] с отступом по четверти стороны. */
	private fun circle(size: Int, background: Int, draw: (Canvas, RectF) -> Unit): Bitmap {
		val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
		val canvas = Canvas(bitmap)
		val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = background }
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
