package com.example.openhealth.reminders

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.openhealth.MainActivity
import com.example.openhealth.R
import com.example.openhealth.domain.Medication
import com.example.openhealth.domain.ReminderAlarm
import com.example.openhealth.domain.Schedule

/** Уведомления напоминаний: каналы, уведомление о приёме с кнопками и уведомление о низком остатке. */
internal class ReminderNotifications(private val context: Context) {
	fun createChannels() {
		val manager = context.getSystemService(NotificationManager::class.java)
		manager.createNotificationChannel(
			NotificationChannel(CHANNEL_DOSES, context.getString(R.string.notify_channel_doses), NotificationManager.IMPORTANCE_HIGH)
				.apply { description = context.getString(R.string.notify_channel_doses_desc) },
		)
		manager.createNotificationChannel(
			NotificationChannel(CHANNEL_STOCK, context.getString(R.string.notify_channel_stock), NotificationManager.IMPORTANCE_DEFAULT)
				.apply { description = context.getString(R.string.notify_channel_stock_desc) },
		)
	}

	fun showDose(alarm: ReminderAlarm, medication: Medication, schedule: Schedule) {
		val dosage = listOf(schedule.dosage.stripTrailingZeros().toPlainString(), schedule.dosageUnit)
			.filter { it.isNotBlank() }
			.joinToString(" ")
		val notification = NotificationCompat.Builder(context, CHANNEL_DOSES)
			.setSmallIcon(R.drawable.ic_notification_dose)
			.setContentTitle(medication.name)
			.setContentText(context.getString(R.string.notify_dose_text, dosage))
			.setCategory(NotificationCompat.CATEGORY_REMINDER)
			.setPriority(NotificationCompat.PRIORITY_HIGH)
			.setAutoCancel(true)
			.setContentIntent(openApp())
			.addAction(0, context.getString(R.string.notify_action_taken), actionIntent(ReminderIntents.ACTION_TAKEN, alarm))
			.addAction(0, context.getString(R.string.notify_action_skipped), actionIntent(ReminderIntents.ACTION_SKIPPED, alarm))
			.addAction(0, context.getString(R.string.notify_action_snooze), actionIntent(ReminderIntents.ACTION_SNOOZE, alarm))
			.build()
		post(alarm.key.hashCode(), notification)
	}

	fun cancelDose(alarm: ReminderAlarm) {
		NotificationManagerCompat.from(context).cancel(alarm.key.hashCode())
	}

	fun showLowStock(profileId: String, medication: Medication) {
		val stock = listOfNotNull(
			medication.stockAmount?.stripTrailingZeros()?.toPlainString(),
			medication.stockUnit.takeIf { it.isNotBlank() },
		).joinToString(" ")
		val notification = NotificationCompat.Builder(context, CHANNEL_STOCK)
			.setSmallIcon(R.drawable.ic_notification_dose)
			.setContentTitle(medication.name)
			.setContentText(context.getString(R.string.notify_low_stock_text, stock))
			.setCategory(NotificationCompat.CATEGORY_STATUS)
			.setAutoCancel(true)
			.setContentIntent(openApp())
			.build()
		post("low|$profileId|${medication.id}".hashCode(), notification)
	}

	/** Без разрешения на уведомления (Android 13+ или выключено в системе) ничего не показываем. */
	@SuppressLint("MissingPermission")
	private fun post(id: Int, notification: Notification) {
		val manager = NotificationManagerCompat.from(context)
		if (manager.areNotificationsEnabled()) manager.notify(id, notification)
	}

	private fun openApp(): PendingIntent = PendingIntent.getActivity(
		context,
		0,
		Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
		PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
	)

	private fun actionIntent(action: String, alarm: ReminderAlarm): PendingIntent = PendingIntent.getBroadcast(
		context,
		"${alarm.key}|$action".hashCode(),
		ReminderIntents.actionIntent(context, action, alarm),
		PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
	)

	companion object {
		const val CHANNEL_DOSES = "doses"
		const val CHANNEL_STOCK = "stock"
	}
}
