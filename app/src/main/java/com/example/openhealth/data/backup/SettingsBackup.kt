package com.example.openhealth.data.backup

import com.example.openhealth.data.labs.AiConfig
import kotlinx.serialization.Serializable

/** Настройки приложения как они лежат в хранилище; `null` — пользователь их не менял, действует значение по умолчанию. */
@Serializable
data class AppPreferences(
	val themeMode: String? = null,
	val dynamicColor: Boolean? = null,
	val amoled: Boolean? = null,
	val snoozeMinutes: Int? = null,
	val openLastProfile: Boolean? = null,
	val profileColorInNotifications: Boolean? = null,
	val visibleTabs: String? = null,
	val catalogRegion: String? = null,
	val labParametersAsList: Boolean? = null,
	val reportFlags: Set<String>? = null,
)

/** Связь профиля с Health Connect: включена ли, какие виды берутся и какие отправляются (имена видов). */
@Serializable
data class HealthLink(val enabled: Boolean, val import: Set<String> = emptySet(), val export: Set<String> = emptySet())

/** Подключение профиля к своему серверу. Состояние обмена не хранится: после восстановления он начинается заново. */
@Serializable
data class ServerLink(val url: String, val token: String)

/**
 * Настройки в копии. Ключи [health] и [servers] — id профилей. Настройки самих профилей (вкладки, цвета, нормы) едут в их
 * документах, а разрешения системы и папка автокопии не переносятся: их выдаёт система заново.
 */
@Serializable
data class SettingsBackup(
	val app: AppPreferences = AppPreferences(),
	/** Значок приложения; `null` — обычный. */
	val icon: String? = null,
	val health: Map<String, HealthLink> = emptyMap(),
	val ai: AiConfig? = null,
	val servers: Map<String, ServerLink> = emptyMap(),
	/** В копию не попали ключ ИИ-сервиса или токен сервера: она без пароля. */
	val secretsOmitted: Boolean = false,
) {
	/** То же без ключа и токенов — для файла без пароля, который прочитает кто угодно. */
	fun withoutSecrets(): SettingsBackup = copy(
		ai = ai?.copy(key = ""),
		servers = emptyMap(),
		secretsOmitted = secretsOmitted || !ai?.key.isNullOrEmpty() || servers.isNotEmpty(),
	)

	/**
	 * Настройка ИИ-сервиса после восстановления поверх [current]: в копии её нет — остаётся своя; ключа в копии нет, а сервис
	 * тот же — ключ устройства сохраняется.
	 */
	fun mergedAi(current: AiConfig?): AiConfig? = when {
		ai == null -> current
		ai.key.isEmpty() && current != null && current.provider == ai.provider && current.url == ai.url -> ai.copy(key = current.key)
		else -> ai
	}
}
