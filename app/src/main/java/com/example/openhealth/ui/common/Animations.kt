package com.example.openhealth.ui.common

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.openhealth.ui.theme.Motion

/** Появление блока внутри формы: раскрывается вниз, соседи плавно отъезжают. */
val RevealIn: EnterTransition = expandVertically(Motion.effects()) + fadeIn(Motion.effects())

/** Уход блока внутри формы — парный к [RevealIn]. */
val RevealOut = shrinkVertically(Motion.effects()) + fadeOut(Motion.exit())

/** Значение, которое при смене «прокручивается»: большее приходит снизу, меньшее — сверху. */
@Composable
fun <T> RollingValue(value: T, isUp: (old: T, new: T) -> Boolean, modifier: Modifier = Modifier, alignment: Alignment = Alignment.TopStart, content: @Composable (T) -> Unit) {
	AnimatedContent(
		targetState = value,
		transitionSpec = {
			val sign = if (isUp(initialState, targetState)) 1 else -1
			(slideInVertically(Motion.spatialFast()) { sign * it / 2 } + fadeIn(Motion.effects())) togetherWith
				(slideOutVertically(Motion.exit()) { -sign * it / 2 } + fadeOut(Motion.exit())) using SizeTransform(clip = false)
		},
		contentAlignment = alignment,
		label = "rolling value",
		modifier = modifier,
	) { content(it) }
}

/** Ошибка под полями: раскрывается и сворачивается; текст держится, пока строка уходит. */
@Composable
fun FormError(text: String?, modifier: Modifier = Modifier, top: Dp = 10.dp) {
	val last = remember { Holder<String>() }
	if (text != null) last.value = text
	val shown = last.value.orEmpty()
	AnimatedVisibility(visible = text != null, enter = RevealIn, exit = RevealOut, modifier = modifier) {
		Text(shown, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = top))
	}
}

/**
 * Место для полноэкранных форм ([FormScreen]): когда [form] становится `null` (сохранили), форма не исчезает мгновенно, а уходит
 * вниз, как от кнопки «Закрыть». Появлением занимается сама форма.
 */
@Composable
fun <T : Any> FormHost(form: T?, content: @Composable (T) -> Unit) {
	val held = remember { Holder<T>() }
	// Каждое открытие — новая форма с чистым состоянием, даже если прежняя такая же ещё уходит
	if (form != null) {
		if (!held.open || held.value != form) held.generation++
		held.value = form
	}
	held.open = form != null
	val shown = held.value
	val generation = held.generation
	val drop = with(LocalDensity.current) { 48.dp.roundToPx() }
	AnimatedVisibility(visible = form != null, enter = EnterTransition.None, exit = slideOutVertically(Motion.exit()) { drop } + fadeOut(Motion.exit())) {
		if (shown != null) key(generation) { content(shown) }
	}
}

/** Последнее показанное значение: читается и пишется только при сборке экрана. */
private class Holder<T> {
	var value: T? = null
	var open = false
	var generation = 0
}
