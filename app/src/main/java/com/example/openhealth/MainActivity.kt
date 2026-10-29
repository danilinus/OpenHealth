package com.example.openhealth

import android.view.ViewTreeObserver
import android.view.View
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.example.openhealth.reminders.DeepLinks
import com.example.openhealth.ui.AppNavigation
import com.example.openhealth.ui.theme.OpenHealthTheme

class MainActivity : ComponentActivity() {
	/** Стартовый экран выбран и нарисован: до этого окно не рисуется, и системная заставка остаётся на экране. */
	private var ready = false

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		enableEdgeToEdge()
		handleDeepLink(intent)
		holdFirstFrame()
		setContent {
			// Пока настройки не прочитаны, ничего не рисуем: иначе первый кадр мигнул бы темой по умолчанию
			val settings by app.settings.settings.collectAsState(initial = null)
			settings?.let { loaded ->
				OpenHealthTheme(loaded) {
					AppNavigation(onReady = { ready = true })
				}
			}
		}
	}

	/**
	 * Задерживает первую отрисовку, пока не прочитаны настройки и не выбран стартовый экран: иначе между заставкой
	 * и содержимым мелькали бы пустые кадры. После готовности слушатель снимается.
	 */
	private fun holdFirstFrame() {
		val content = findViewById<View>(android.R.id.content)
		content.viewTreeObserver.addOnPreDrawListener(
			object : ViewTreeObserver.OnPreDrawListener {
				override fun onPreDraw(): Boolean {
					if (!ready) return false
					content.viewTreeObserver.removeOnPreDrawListener(this)
					return true
				}
			},
		)
	}

	override fun onStart() {
		super.onStart()
		// Вернулись в приложение: уведомления и будильники сверяются с дневником (смахнутое или потерянное вернётся)
		app.reminders.rescheduleAll()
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
