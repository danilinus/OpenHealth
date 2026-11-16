package com.example.openhealth.ui.profiles

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import com.example.openhealth.app
import com.example.openhealth.data.AppSettings
import com.example.openhealth.ui.theme.OpenHealthTheme
import com.example.openhealth.ui.theme.ProfileColors

/** Рисует [content] в цветах профиля [profileId] (Monet, схема из выбранного цвета или цвета приложения), как экран самого профиля. */
@Composable
fun ProfileTheme(profileId: String, content: @Composable () -> Unit) {
	val app = LocalContext.current.app
	val profile by app.registry.profile(profileId).collectAsState(initial = null)
	val settings by app.settings.settings.collectAsState(initial = AppSettings())
	OpenHealthTheme(settings, profile?.let { ProfileColors(it.colorMode, it.colorSeed) }, content = content)
}
