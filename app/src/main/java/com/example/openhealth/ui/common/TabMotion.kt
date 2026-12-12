package com.example.openhealth.ui.common

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith

/**
 * Смена вкладки в ряду вкладок (`PrimaryTabRow` + `AnimatedContent`): новая страница выезжает на шестую часть ширины
 * со стороны выбранной вкладки и проявляется, старая уходит в другую сторону и гаснет. Одинаково во всех вкладках.
 */
fun AnimatedContentTransitionScope<Int>.tabTransition(): ContentTransform {
	val dir = if (targetState > initialState) 1 else -1
	return (fadeIn(tween(220, delayMillis = 90)) + slideInHorizontally(tween(320)) { it / 6 * dir })
		.togetherWith(fadeOut(tween(90)) + slideOutHorizontally(tween(320)) { -it / 6 * dir })
}
