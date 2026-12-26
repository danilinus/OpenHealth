package com.example.openhealth.ui.common

import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalFocusManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

/**
 * Снимает фокус с поля ввода, когда пользователь прокручивает экран пальцем или сворачивает приложение: курсор и клавиатура
 * не мешают читать и не появляются сами при возврате. Введённое остаётся. Прокрутка самой программой (поле поднимается над
 * клавиатурой) фокус не трогает. [scroll] — `interactionSource` состояния прокрутки.
 */
@Composable
fun ReleaseFocusOnScroll(scroll: InteractionSource) {
	val focus = LocalFocusManager.current
	LaunchedEffect(scroll) { scroll.interactions.collect { if (it is DragInteraction.Start) focus.clearFocus() } }
	LifecycleEventEffect(Lifecycle.Event.ON_STOP) { focus.clearFocus() }
}
