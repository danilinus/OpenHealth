package com.example.openhealth

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.example.openhealth.data.AppSettings
import com.example.openhealth.ui.AppNavigation
import com.example.openhealth.ui.theme.OpenHealthTheme

class MainActivity : ComponentActivity() {
	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		enableEdgeToEdge()
		setContent {
			val settings by app.settings.settings.collectAsState(initial = AppSettings())
			OpenHealthTheme(settings) {
				AppNavigation()
			}
		}
	}
}
