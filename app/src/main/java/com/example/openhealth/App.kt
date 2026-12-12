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

	/** Синхронизация профилей с сервером. */
	val sync: com.example.openhealth.data.sync.SyncManager by lazy { com.example.openhealth.data.sync.SyncManager(this, registry) }

	/** Напоминания о приёме: будильники, уведомления, низкий остаток. */
	val reminders: Reminders by lazy { Reminders(this) }

	/** Справочник референсов: встроенный и обновления с сервера. */
	val catalog: com.example.openhealth.data.CatalogStore by lazy { com.example.openhealth.data.CatalogStore(this) }
	/** Внешний распознаватель бланков (ИИ по ключу пользователя или свой сервер); по умолчанию не задан. */
	val ai: com.example.openhealth.data.labs.AiSettingsStore by lazy { com.example.openhealth.data.labs.AiSettingsStore(this) }

	val backup: com.example.openhealth.data.backup.BackupManager by lazy { com.example.openhealth.data.backup.BackupManager(this) }

	/** Чтение данных здоровья из Health Connect (умные весы, часы) в записи профилей. */
	val healthConnect: com.example.openhealth.data.health.HealthConnectSync by lazy { com.example.openhealth.data.health.HealthConnectSync(this) }

	/**
	 * Переход из уведомления, ещё не обработанный навигацией. Навигация читает его и сбрасывает в `null`.
	 * Ставит [MainActivity] при открытии из уведомления.
	 */
	val pendingDeepLink = MutableStateFlow<DeepLink?>(null)

	override fun onCreate() {
		super.onCreate()
		settings = SettingsRepository(this)
		reminders.start()
		sync.start(kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Default))
	}
}

val Context.app: App get() = applicationContext as App
