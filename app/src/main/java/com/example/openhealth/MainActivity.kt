package com.example.openhealth

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.example.openhealth.data.AppSettings
import com.example.openhealth.reminders.DeepLinks
import com.example.openhealth.ui.AppNavigation
import com.example.openhealth.ui.theme.OpenHealthTheme

class MainActivity : ComponentActivity() {
	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		enableEdgeToEdge()
		handleDeepLink(intent)
		setContent {
			val settings by app.settings.settings.collectAsState(initial = AppSettings())
			OpenHealthTheme(settings) {
				AppNavigation()
			}
		}
	}

	override fun onNewIntent(intent: Intent) {
		super.onNewIntent(intent)
		handleDeepLink(intent)
	}

	/** Переход из уведомления: ссылка уходит в [App.pendingDeepLink], навигация забирает её оттуда. */
	private fun handleDeepLink(intent: Intent?) {
		DeepLinks.parse(intent)?.let { app.pendingDeepLink.value = it }
	}
}
