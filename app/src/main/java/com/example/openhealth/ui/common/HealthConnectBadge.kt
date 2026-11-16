package com.example.openhealth.ui.common

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.openhealth.R

/**
 * Официальный логотип Health Connect (developer.android.com, раздел UI guidelines). Обычный — для светлого фона, белый — для
 * тёмного; какой нужен, решает яркость [background], а не системная ночная тема: тему приложения выбирает пользователь.
 */
@Composable
fun HealthConnectLogo(modifier: Modifier = Modifier, size: Dp = 18.dp, background: Color = MaterialTheme.colorScheme.surface) {
	Image(
		painterResource(if (background.luminance() < 0.5f) R.drawable.ic_health_connect_white else R.drawable.ic_health_connect),
		contentDescription = "Health Connect",
		modifier = modifier.size(size),
	)
}

/** Значок у записи: пришла из Health Connect. */
@Composable
fun HealthConnectBadge(modifier: Modifier = Modifier) = HealthConnectLogo(modifier)
