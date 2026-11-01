package com.example.openhealth.ui.common

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.openhealth.R

/** Маленький значок источника: запись пришла из Health Connect. Цвет — из темы. */
@Composable
fun HealthConnectBadge(modifier: Modifier = Modifier) {
	Icon(
		painterResource(R.drawable.ic_health_connect),
		contentDescription = "Health Connect",
		tint = MaterialTheme.colorScheme.onSurfaceVariant,
		modifier = modifier.size(14.dp),
	)
}
