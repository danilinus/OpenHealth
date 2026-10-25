package com.example.openhealth

import android.app.Application
import android.content.Context
import com.example.openhealth.data.SettingsRepository
import com.example.openhealth.data.registry.ProfileRegistry
import com.example.openhealth.reminders.DeepLink
import com.example.openhealth.reminders.Reminders
import kotlinx.coroutines.flow.MutableStateFlow

/** Ручной DI: хватает, пока граф зависимостей маленький. */
class App : Application() {
	lateinit var settings: SettingsRepository
		private set

	/** Реестр профилей (registry.db). */
	val registry: ProfileRegistry by lazy { ProfileRegistry(this) }

	/** Напоминания о приёме: будильники, уведомления, низкий остаток. */
	val reminders: Reminders by lazy { Reminders(this) }

	/**
	 * Переход из уведомления, ещё не обработанный навигацией. Навигация читает его и сбрасывает в `null`.
	 * Ставит [MainActivity] при открытии из уведомления.
	 */
	val pendingDeepLink = MutableStateFlow<DeepLink?>(null)

	override fun onCreate() {
		super.onCreate()
		settings = SettingsRepository(this)
		reminders.start()
	}
}

val Context.app: App get() = applicationContext as App
