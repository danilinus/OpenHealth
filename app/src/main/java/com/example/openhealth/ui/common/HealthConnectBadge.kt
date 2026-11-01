package com.example.openhealth.ui.common

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.openhealth.R

/** Официальный логотип Health Connect (developer.android.com, раздел UI guidelines): запись пришла оттуда. Цвета свои, не тонируется. */
@Composable
fun HealthConnectBadge(modifier: Modifier = Modifier) {
	Image(
		painterResource(R.drawable.ic_health_connect),
		contentDescription = "Health Connect",
		modifier = modifier.size(18.dp),
	)
}
