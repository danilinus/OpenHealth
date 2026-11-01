package com.example.openhealth.reminders

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/** Состояние разрешений для напоминаний и переходы к системным настройкам. Экран настроек показывает это состояние. */
object ReminderPermissions {
	/** Уведомления разрешены и не выключены в системе. */
	fun notificationsAllowed(context: Context): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled()

	/** Запрос разрешения POST_NOTIFICATIONS есть только на Android 13 и новее. */
	fun notificationPermissionNeeded(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

	/** Можно показать системный запрос разрешения уведомлений: он нужен, не выдан и ещё ни разу не показывался. */
	fun canAskForNotifications(context: Context): Boolean {
		if (!notificationPermissionNeeded()) return false
		val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
		return !granted && !askedForNotifications(context)
	}

	fun markAskedForNotifications(context: Context) {
		prefs(context).edit().putBoolean(KEY_NOTIFICATIONS_ASKED, true).apply()
	}

	private fun askedForNotifications(context: Context): Boolean = prefs(context).getBoolean(KEY_NOTIFICATIONS_ASKED, false)

	/** Точные будильники нужны с Android 12 (API 31); раньше их всегда можно ставить. */
	fun exactAlarmsNeeded(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

	/** Точные будильники разрешены. Без разрешения приложение ставит неточные, и напоминание может прийти позже. */
	fun exactAlarmsAllowed(context: Context): Boolean =
		!exactAlarmsNeeded() || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

	/** Приложение исключено из оптимизации батареи: иначе оболочка производителя может не будить его для напоминаний. */
	fun batteryUnrestricted(context: Context): Boolean =
		context.getSystemService(android.os.PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)

	/** Запрос исключения из оптимизации батареи; если система его не показывает, открываются общие настройки. */
	fun batteryRequestIntent(context: Context): Intent =
		Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))

	fun batterySettingsIntent(): Intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)

	fun appNotificationSettingsIntent(context: Context): Intent =
		Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)

	fun exactAlarmSettingsIntent(context: Context): Intent =
		Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))

	private fun prefs(context: Context) = context.getSharedPreferences(Reminders.PREFS, Context.MODE_PRIVATE)

	private const val KEY_NOTIFICATIONS_ASKED = "notifications_asked"
}
