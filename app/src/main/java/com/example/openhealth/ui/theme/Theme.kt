package com.example.openhealth.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.example.openhealth.data.AppSettings
import com.example.openhealth.data.ThemeMode
import com.example.openhealth.domain.ProfileColorMode

// Запасная палитра для Android < 12 и для выключенного Monet (изумрудный — «здоровье»).
/** Смысловой цвет «принято»: не зависит от Monet, чтобы выполненное всегда читалось зелёным. Единственное исключение из токенов темы. */
val SuccessGreen = Color(0xFF2E9E6B)

/**
 * Смысловые цвета зон референса (вместе с [SuccessGreen] — норма и `colorScheme.error` — красная зона): жёлтая и
 * оранжевая. Как и «принято», не зависят от Monet, чтобы светофор читался одинаково в любой теме.
 */
val ZoneYellow = Color(0xFFE0B100)
val ZoneOrange = Color(0xFFF07A1A)

private val LightFallback = lightColorScheme(
	primary = Color(0xFF006C4C),
	onPrimary = Color(0xFFFFFFFF),
	primaryContainer = Color(0xFF89F8C7),
	onPrimaryContainer = Color(0xFF002114),
	secondary = Color(0xFF4D6357),
	tertiary = Color(0xFF3D6373),
)

private val DarkFallback = darkColorScheme(
	primary = Color(0xFF6CDBAC),
	onPrimary = Color(0xFF003826),
	primaryContainer = Color(0xFF005138),
	onPrimaryContainer = Color(0xFF89F8C7),
	secondary = Color(0xFFB3CCBE),
	tertiary = Color(0xFFA5CCDF),
)

/**
 * AMOLED: фон и поверхности — чистый чёрный, акцентные цвета (в т.ч. Monet) не трогаем.
 * Контейнеры слегка приподняты над чёрным, чтобы карточки оставались различимы.
 */
fun ColorScheme.toAmoled(): ColorScheme = copy(
	background = Color.Black,
	surface = Color.Black,
	surfaceDim = Color.Black,
	surfaceContainerLowest = Color.Black,
	surfaceContainerLow = Color(0xFF0B0B0B),
	surfaceContainer = Color(0xFF111111),
	surfaceContainerHigh = Color(0xFF191919),
	surfaceContainerHighest = Color(0xFF222222),
	surfaceBright = Color(0xFF2A2A2A),
)

/** Цвета интерфейса профиля поверх настроек приложения (см. [ProfileColorMode]). */
data class ProfileColors(val mode: ProfileColorMode, val seed: Int?)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun OpenHealthTheme(settings: AppSettings, profile: ProfileColors? = null, content: @Composable () -> Unit) {
	val dark = when (settings.themeMode) {
		ThemeMode.SYSTEM -> isSystemInDarkTheme()
		ThemeMode.LIGHT -> false
		ThemeMode.DARK -> true
	}
	val context = LocalContext.current
	val mode = profile?.mode ?: ProfileColorMode.APP
	val seed = profile?.seed
	val base = when {
		mode == ProfileColorMode.CUSTOM && seed != null -> seedColorScheme(seed, dark)
		// Monet профиля включается им самим, а у «как в приложении» — настройкой приложения
		(mode == ProfileColorMode.MONET || (mode == ProfileColorMode.APP && settings.dynamicColor)) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
			if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
		dark -> DarkFallback
		else -> LightFallback
	}
	val scheme = if (dark && settings.amoled) base.toAmoled() else base

	val view = LocalView.current
	if (!view.isInEditMode) {
		SideEffect {
			val window = (view.context as android.app.Activity).window
			val controller = WindowCompat.getInsetsController(window, view)
			controller.isAppearanceLightStatusBars = !dark
			controller.isAppearanceLightNavigationBars = !dark
		}
	}

	MaterialExpressiveTheme(
		colorScheme = scheme,
		motionScheme = MotionScheme.expressive(),
		content = content,
	)
}
