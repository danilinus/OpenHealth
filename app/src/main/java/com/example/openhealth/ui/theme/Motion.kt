package com.example.openhealth.ui.theme

import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

/**
 * Единый ритм анимаций (Material 3 Expressive). Три правила, чтобы всё двигалось «одним голосом»:
 *  - **пространственные** изменения (положение, размер, масштаб) — мягкая пружина с лёгким пружинением: [spatial];
 *  - **эффекты** (прозрачность, цвет) — пружина без перелёта: [effects];
 *  - **уход** с экрана быстрее появления и без пружины: [exit].
 * Переходы между экранами (ui/NavMotion.kt) устроены отдельно: они подчинены жесту «назад».
 */
object Motion {
	const val ExitMs = 150

	fun <T> spatial(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.8f, stiffness = 380f)

	/** Чуть быстрее [spatial] — для небольших элементов (кнопки, чипы, панели). */
	fun <T> spatialFast(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.8f, stiffness = 600f)

	fun <T> effects(): FiniteAnimationSpec<T> = spring(dampingRatio = 1f, stiffness = 700f)

	fun <T> exit(): FiniteAnimationSpec<T> = tween(ExitMs, easing = FastOutLinearInEasing)
}
