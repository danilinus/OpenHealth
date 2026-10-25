package com.example.openhealth

import android.app.Application
import android.content.Context
import com.example.openhealth.data.SettingsRepository
import com.example.openhealth.data.registry.ProfileRegistry
import com.example.openhealth.reminders.Reminders

/** Ручной DI: хватает, пока граф зависимостей маленький. */
class App : Application() {
	lateinit var settings: SettingsRepository
		private set

	/** Реестр профилей (registry.db). */
	val registry: ProfileRegistry by lazy { ProfileRegistry(this) }

	/** Напоминания о приёме: будильники, уведомления, низкий остаток. */
	val reminders: Reminders by lazy { Reminders(this) }

	override fun onCreate() {
		super.onCreate()
		settings = SettingsRepository(this)
		reminders.start()
	}
}

val Context.app: App get() = applicationContext as App
