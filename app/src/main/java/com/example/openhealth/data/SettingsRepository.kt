package com.example.openhealth.data

import android.content.Context
import com.example.openhealth.data.backup.AppPreferences
import com.example.openhealth.domain.ProfileTab
import com.example.openhealth.domain.ProfileTabs
import com.example.openhealth.domain.SnoozePolicy
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class AppSettings(
	val themeMode: ThemeMode = ThemeMode.SYSTEM,
	/** Monet: цвета из обоев (Android 12+). */
	val dynamicColor: Boolean = true,
	/** Чисто чёрный фон в тёмной теме. */
	val amoled: Boolean = false,
	/** На сколько минут откладывается приём из уведомления (см. [SnoozePolicy.MINUTES]). */
	val snoozeMinutes: Int = SnoozePolicy.DEFAULT_MINUTES,
	/** При запуске открывать последний открытый профиль. */
	val openLastProfile: Boolean = true,
	/** Окрашивать шапку уведомлений в цвет профиля (его цвета интерфейса). */
	val profileColorInNotifications: Boolean = true,
	/** Вкладки профиля по умолчанию: видимые и порядок. Профиль может переопределить их у себя. */
	val visibleTabs: List<ProfileTab> = ProfileTabs.DEFAULT,
	/** Регион справочника норм (код из справочника); `null` — общие нормы. */
	val catalogRegion: String? = null,
	/** «Показатели» анализов списком строк вместо плиток. */
	val labParametersAsList: Boolean = false,
	/** Вид отчёта для врача: включённые настройки (имена в [com.example.openhealth.ui.summary]); `null` — по умолчанию. */
	val reportFlags: Set<String>? = null,
)

private val Context.dataStore by preferencesDataStore("settings")

class SettingsRepository(private val context: Context) {
	private val themeKey = stringPreferencesKey("theme_mode")
	private val dynamicKey = booleanPreferencesKey("dynamic_color")
	private val amoledKey = booleanPreferencesKey("amoled")
	private val snoozeKey = intPreferencesKey("snooze_minutes")
	private val lastProfileKey = booleanPreferencesKey("open_last_profile")
	private val tabsKey = stringPreferencesKey("visible_tabs")
	private val notificationColorKey = booleanPreferencesKey("notification_profile_color")
	private val regionKey = stringPreferencesKey("catalog_region")
	private val reportKey = androidx.datastore.preferences.core.stringSetPreferencesKey("report_flags")
	private val paramsListKey = booleanPreferencesKey("lab_parameters_list")

	val settings: Flow<AppSettings> = context.dataStore.data.map { p ->
		AppSettings(
			themeMode = p[themeKey]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
			dynamicColor = p[dynamicKey] ?: true,
			amoled = p[amoledKey] ?: false,
			snoozeMinutes = SnoozePolicy.normalize(p[snoozeKey]),
			openLastProfile = p[lastProfileKey] ?: true,
			profileColorInNotifications = p[notificationColorKey] ?: true,
			visibleTabs = ProfileTabs.decode(p[tabsKey]),
			catalogRegion = p[regionKey]?.takeIf { it.isNotBlank() },
			labParametersAsList = p[paramsListKey] ?: false,
			reportFlags = p[reportKey],
		)
	}

	/** Настройки для резервной копии: как сохранены, без подстановки значений по умолчанию. */
	suspend fun export(): AppPreferences = context.dataStore.data.first().let { p ->
		AppPreferences(
			themeMode = p[themeKey], dynamicColor = p[dynamicKey], amoled = p[amoledKey], snoozeMinutes = p[snoozeKey],
			openLastProfile = p[lastProfileKey], profileColorInNotifications = p[notificationColorKey], visibleTabs = p[tabsKey],
			catalogRegion = p[regionKey], labParametersAsList = p[paramsListKey], reportFlags = p[reportKey],
		)
	}

	/** Заменяет настройки сохранёнными в копии; чего в ней нет, возвращается к значению по умолчанию. */
	suspend fun restore(from: AppPreferences) {
		context.dataStore.edit { p ->
			fun <T> put(key: androidx.datastore.preferences.core.Preferences.Key<T>, value: T?) {
				if (value == null) p.remove(key) else p[key] = value
			}
			put(themeKey, from.themeMode)
			put(dynamicKey, from.dynamicColor)
			put(amoledKey, from.amoled)
			put(snoozeKey, from.snoozeMinutes)
			put(lastProfileKey, from.openLastProfile)
			put(notificationColorKey, from.profileColorInNotifications)
			put(tabsKey, from.visibleTabs)
			put(regionKey, from.catalogRegion)
			put(paramsListKey, from.labParametersAsList)
			put(reportKey, from.reportFlags)
		}
	}

	suspend fun setReportFlags(flags: Set<String>) = context.dataStore.edit { it[reportKey] = flags }.let { }

	suspend fun setLabParametersAsList(on: Boolean) = context.dataStore.edit { it[paramsListKey] = on }.let { }

	suspend fun setProfileColorInNotifications(on: Boolean) = context.dataStore.edit { it[notificationColorKey] = on }.let { }

	suspend fun setCatalogRegion(region: String?) = context.dataStore.edit { if (region.isNullOrBlank()) it.remove(regionKey) else it[regionKey] = region }.let { }

	suspend fun setOpenLastProfile(on: Boolean) = context.dataStore.edit { it[lastProfileKey] = on }.let { }

	suspend fun setVisibleTabs(tabs: List<ProfileTab>) = context.dataStore.edit { it[tabsKey] = ProfileTabs.encode(tabs) }.let { }

	suspend fun setThemeMode(mode: ThemeMode) = context.dataStore.edit { it[themeKey] = mode.name }.let { }
	suspend fun setDynamicColor(on: Boolean) = context.dataStore.edit { it[dynamicKey] = on }.let { }
	suspend fun setAmoled(on: Boolean) = context.dataStore.edit { it[amoledKey] = on }.let { }
	suspend fun setSnoozeMinutes(minutes: Int) = context.dataStore.edit { it[snoozeKey] = SnoozePolicy.normalize(minutes) }.let { }
}
