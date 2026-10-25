package com.example.openhealth.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

/**
 * Единый набор тактильных откликов — каждый смысл всегда отзывается одинаково:
 *  - [tick] — выбор из набора (вкладка, чип, подсказка);
 *  - [toggle] — переключатель и выбор элемента (включить/выключить);
 *  - [longPress] — долгое нажатие открыло меню или режим;
 *  - [confirm] — действие выполнено (сохранить, удалить);
 *  - [reject] — действие не удалось или отменено.
 */
class Haptics(private val base: HapticFeedback) {
	fun tick() = base.performHapticFeedback(HapticFeedbackType.SegmentTick)
	fun toggle(on: Boolean) = base.performHapticFeedback(if (on) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
	fun longPress() = base.performHapticFeedback(HapticFeedbackType.LongPress)
	fun confirm() = base.performHapticFeedback(HapticFeedbackType.Confirm)
	fun reject() = base.performHapticFeedback(HapticFeedbackType.Reject)
}

@Composable
fun rememberHaptics(): Haptics {
	val base = LocalHapticFeedback.current
	return remember(base) { Haptics(base) }
}

/** Переключатель с тактильным откликом (включить/выключить). */
@Composable
fun HapticSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier) {
	val haptics = rememberHaptics()
	androidx.compose.material3.Switch(checked, { haptics.toggle(it); onCheckedChange(it) }, modifier)
}
