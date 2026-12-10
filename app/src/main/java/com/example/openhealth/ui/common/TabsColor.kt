@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.openhealth.ui.common

import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/**
 * Цвет полосы вкладок под двухстрочной верхней панелью (Medium / Large): тот же, что у панели в этот момент. Панель
 * плавно переходит от `containerColor` к `scrolledContainerColor` по доле сворачивания — так же и вкладки, кадр в кадр.
 * [scrollBehavior] = `null` — панель не сворачивается, цвет постоянный.
 */
@Composable
fun topBarTabsColor(scrollBehavior: TopAppBarScrollBehavior?, colors: TopAppBarColors = TopAppBarDefaults.topAppBarColors()): Color {
	val fraction = scrollBehavior?.state?.collapsedFraction ?: 0f
	return lerp(colors.containerColor, colors.scrolledContainerColor, FastOutLinearInEasing.transform(fraction))
}
