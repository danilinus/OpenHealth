package com.example.openhealth.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

/** Постановка и снятие будильников AlarmManager. Общее для приёмов, отложенных приёмов и записей. */
internal object SystemAlarms {
	/**
	 * Ставит [intent] на [atMillis]: точно, если разрешено, иначе неточно. Повторная постановка заменяет прежний будильник.
	 * [exact] = false — всегда неточно: для фоновых проверок, где минута-другая не важна, а батарея важна.
	 */
	fun set(context: Context, intent: Intent, requestCode: Int, atMillis: Long, exact: Boolean = true) {
		val pending = PendingIntent.getBroadcast(
			context, requestCode, intent,
			PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
		)
		val alarmManager = context.getSystemService(AlarmManager::class.java)
		val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
		try {
			if (exact && canExact) {
				alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pending)
			} else {
				// Точные будильники не разрешены: напоминание придёт с небольшой задержкой, но придёт
				alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pending)
			}
		} catch (e: SecurityException) {
			// Разрешение отозвано между проверкой и постановкой: ставим неточный будильник, чтобы напоминание не пропало
			alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pending)
		}
	}

	/** Стоит ли будильник с тем же [intent] и [requestCode]. */
	fun exists(context: Context, intent: Intent, requestCode: Int): Boolean = PendingIntent.getBroadcast(
		context, requestCode, intent,
		PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
	) != null

	/** Снимает будильник с тем же [intent] и [requestCode], если он стоит. */
	fun cancel(context: Context, intent: Intent, requestCode: Int) {
		val pending = PendingIntent.getBroadcast(
			context, requestCode, intent,
			PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
		) ?: return
		context.getSystemService(AlarmManager::class.java).cancel(pending)
		pending.cancel()
	}
}
