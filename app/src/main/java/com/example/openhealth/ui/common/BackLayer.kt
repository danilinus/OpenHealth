package com.example.openhealth.ui.common

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sign

/** Общий вид закрываемого экрана при жесте «назад»: одинаков у переходов навигации (NavMotion) и у полноэкранных форм. */

/** Длительность возврата кнопкой (и полного «доигрывания» жеста). */
internal const val BackMs = 450

/** Замедление без «ступеньки» на старте: экран сразу движется, потом мягко тормозит. */
internal val BackRelease = CubicBezierEasing(0.25f, 0.6f, 0.3f, 1f)

/** Затемнение того, что под закрываемым экраном. */
internal const val BackScrimAlpha = 0.32f

/** Какая доля пути жеста до полного «захвата» (масштаб и вертикаль выходят на максимум). */
private const val GripRange = 0.35f
private const val GripScale = 0.1f
private val MaxCorner = 32.dp
private val MaxShadow = 12.dp

/** Насколько экран «взят в руку» (0…1) при пройденной пальцем доле пути [held]. */
internal fun backGrip(held: Float): Float = BackRelease.transform((held / GripRange).coerceIn(0f, 1f))

/**
 * Экран сдвинут на долю ширины [shift] в сторону [direction] (+1 — вправо); [grip] — уменьшение и сдвиг за пальцем по
 * вертикали ([dragY], px).
 */
internal fun GraphicsLayerScope.backLayer(shift: Float, grip: Float, direction: Float, dragY: Float) {
	val s = shift.coerceIn(0f, 1f)
	translationX = direction * size.width * shift
	val maxY = size.height / 20f - 8.dp.toPx()
	translationY = sign(dragY) * min(abs(dragY) * 0.15f, maxY.coerceAtLeast(0f)) * grip
	val scale = 1f - GripScale * grip
	scaleX = scale
	scaleY = scale
	alpha = 1f - 0.45f * ((s - 0.55f) / 0.45f).coerceIn(0f, 1f)
	shape = RoundedCornerShape(MaxCorner * (s / 0.05f).coerceAtMost(1f))
	clip = true
	shadowElevation = MaxShadow.toPx() * (s / 0.05f).coerceAtMost(1f)
}
