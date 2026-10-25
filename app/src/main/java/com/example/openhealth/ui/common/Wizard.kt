package com.example.openhealth.ui.common

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * Мастер на весь экран: вместо нижнего листа. Закрывается системным «назад» и по [onDismiss] из содержимого.
 * Переходы между страницами — [wizardSlide].
 */
@Composable
fun WizardDialog(onDismiss: () -> Unit, content: @Composable () -> Unit) {
	Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
		Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
			content()
		}
	}
}

/** Переход между страницами мастера: вперёд — справа налево, назад — слева направо, с затуханием. */
fun wizardSlide(): AnimatedContentTransitionScope<Int>.() -> ContentTransform = {
	// Сначала уходит старая страница, потом приходит новая: они не накладываются друг на друга.
	val dir = if (targetState > initialState) 1 else -1
	(slideInHorizontally(animationSpec = tween(260, delayMillis = 120)) { it / 6 * dir } + fadeIn(tween(260, delayMillis = 120)))
		.togetherWith(slideOutHorizontally(animationSpec = tween(120)) { -it / 6 * dir } + fadeOut(tween(120)))
		.using(SizeTransform(clip = true))
}
