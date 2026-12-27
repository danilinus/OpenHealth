package com.example.openhealth.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.google.android.material.color.utilities.DynamicColor
import com.google.android.material.color.utilities.Hct
import com.google.android.material.color.utilities.MaterialDynamicColors
import com.google.android.material.color.utilities.SchemeTonalSpot

/**
 * Цветовая схема Material 3 из одного исходного цвета ([seed], ARGB): тот же алгоритм (HCT, тональные палитры, схема
 * Tonal Spot), которым Android строит Monet из обоев, — поэтому выбранный цвет даёт такую же гармоничную схему, как системная.
 */
fun seedColorScheme(seed: Int, dark: Boolean): ColorScheme {
	val scheme = SchemeTonalSpot(Hct.fromInt(seed or OPAQUE), dark, 0.0)
	val roles = MaterialDynamicColors()
	fun color(role: DynamicColor): Color = Color(role.getArgb(scheme))
	val light = !dark
	return if (light) {
		lightColorScheme(
			primary = color(roles.primary()), onPrimary = color(roles.onPrimary()),
			primaryContainer = color(roles.primaryContainer()), onPrimaryContainer = color(roles.onPrimaryContainer()),
			inversePrimary = color(roles.inversePrimary()),
			secondary = color(roles.secondary()), onSecondary = color(roles.onSecondary()),
			secondaryContainer = color(roles.secondaryContainer()), onSecondaryContainer = color(roles.onSecondaryContainer()),
			tertiary = color(roles.tertiary()), onTertiary = color(roles.onTertiary()),
			tertiaryContainer = color(roles.tertiaryContainer()), onTertiaryContainer = color(roles.onTertiaryContainer()),
			background = color(roles.background()), onBackground = color(roles.onBackground()),
			surface = color(roles.surface()), onSurface = color(roles.onSurface()),
			surfaceVariant = color(roles.surfaceVariant()), onSurfaceVariant = color(roles.onSurfaceVariant()),
			surfaceTint = color(roles.primary()),
			inverseSurface = color(roles.inverseSurface()), inverseOnSurface = color(roles.inverseOnSurface()),
			error = color(roles.error()), onError = color(roles.onError()),
			errorContainer = color(roles.errorContainer()), onErrorContainer = color(roles.onErrorContainer()),
			outline = color(roles.outline()), outlineVariant = color(roles.outlineVariant()), scrim = color(roles.scrim()),
			surfaceBright = color(roles.surfaceBright()), surfaceDim = color(roles.surfaceDim()),
			surfaceContainerLowest = color(roles.surfaceContainerLowest()), surfaceContainerLow = color(roles.surfaceContainerLow()),
			surfaceContainer = color(roles.surfaceContainer()), surfaceContainerHigh = color(roles.surfaceContainerHigh()),
			surfaceContainerHighest = color(roles.surfaceContainerHighest()),
		)
	} else {
		darkColorScheme(
			primary = color(roles.primary()), onPrimary = color(roles.onPrimary()),
			primaryContainer = color(roles.primaryContainer()), onPrimaryContainer = color(roles.onPrimaryContainer()),
			inversePrimary = color(roles.inversePrimary()),
			secondary = color(roles.secondary()), onSecondary = color(roles.onSecondary()),
			secondaryContainer = color(roles.secondaryContainer()), onSecondaryContainer = color(roles.onSecondaryContainer()),
			tertiary = color(roles.tertiary()), onTertiary = color(roles.onTertiary()),
			tertiaryContainer = color(roles.tertiaryContainer()), onTertiaryContainer = color(roles.onTertiaryContainer()),
			background = color(roles.background()), onBackground = color(roles.onBackground()),
			surface = color(roles.surface()), onSurface = color(roles.onSurface()),
			surfaceVariant = color(roles.surfaceVariant()), onSurfaceVariant = color(roles.onSurfaceVariant()),
			surfaceTint = color(roles.primary()),
			inverseSurface = color(roles.inverseSurface()), inverseOnSurface = color(roles.inverseOnSurface()),
			error = color(roles.error()), onError = color(roles.onError()),
			errorContainer = color(roles.errorContainer()), onErrorContainer = color(roles.onErrorContainer()),
			outline = color(roles.outline()), outlineVariant = color(roles.outlineVariant()), scrim = color(roles.scrim()),
			surfaceBright = color(roles.surfaceBright()), surfaceDim = color(roles.surfaceDim()),
			surfaceContainerLowest = color(roles.surfaceContainerLowest()), surfaceContainerLow = color(roles.surfaceContainerLow()),
			surfaceContainer = color(roles.surfaceContainer()), surfaceContainerHigh = color(roles.surfaceContainerHigh()),
			surfaceContainerHighest = color(roles.surfaceContainerHighest()),
		)
	}
}

/** Фон и рисунок значка, который рисуется вне темы Compose (уведомление), ARGB. */
data class IconColors(val background: Int, val content: Int)

/**
 * Цвета значка из исходного цвета профиля ([seed]): те же тона основной палитры, что у системных `system_accent1_200` и
 * `system_accent1_800`, — значки профилей со своим цветом и с Monet одинаковы по светлоте и контрасту.
 */
fun seedIconColors(seed: Int): IconColors {
	val palette = SchemeTonalSpot(Hct.fromInt(seed or OPAQUE), false, 0.0).primaryPalette
	return IconColors(background = palette.tone(80), content = palette.tone(20))
}

private const val OPAQUE = 0xFF000000.toInt()

/** Палитра для выбора цвета профиля (исходные цвета для [seedColorScheme]). */
val ProfileSeedPalette: List<Int> = listOf(
	0xFFE53935, 0xFFD81B60, 0xFF8E24AA, 0xFF5E35B1, 0xFF3949AB, 0xFF1E88E5, 0xFF00ACC1,
	0xFF00897B, 0xFF43A047, 0xFFC0CA33, 0xFFFFB300, 0xFFFB8C00, 0xFF6D4C41, 0xFF546E7A,
).map { it.toInt() }
