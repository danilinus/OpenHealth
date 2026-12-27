package com.example.openhealth.reminders

import com.example.openhealth.ui.common.localized
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.openhealth.R
import com.example.openhealth.domain.Medication
import com.example.openhealth.domain.RecordType
import com.example.openhealth.domain.ReminderAlarm
import com.example.openhealth.domain.Schedule
import com.example.openhealth.ui.profile.doseUnitRes
import com.example.openhealth.ui.theme.IconColors

/**
 * Уведомления напоминаний: каналы; приём с кнопками «Принял», «Пропустить», «Отложить»; запись с кнопкой «Подтвердить»;
 * низкий остаток. Нажатие на уведомление открывает профиль, к которому оно относится ([DeepLink]).
 */
internal class ReminderNotifications(private val context: Context) {
	fun createChannels() {
		val manager = context.getSystemService(NotificationManager::class.java)
		manager.createNotificationChannel(
			NotificationChannel(CHANNEL_DOSES, context.getString(R.string.notify_channel_doses), NotificationManager.IMPORTANCE_HIGH)
				.apply { description = context.getString(R.string.notify_channel_doses_desc) },
		)
		manager.createNotificationChannel(
			NotificationChannel(CHANNEL_RECORDS, context.getString(R.string.notify_channel_records), NotificationManager.IMPORTANCE_DEFAULT)
				.apply { description = context.getString(R.string.notify_channel_records_desc) },
		)
		manager.createNotificationChannel(
			NotificationChannel(CHANNEL_STOCK, context.getString(R.string.notify_channel_stock), NotificationManager.IMPORTANCE_DEFAULT)
				.apply { description = context.getString(R.string.notify_channel_stock_desc) },
		)
	}

	/** Уведомление о приёме. Кнопки: «Принять», «Отложить N мин» (N — [snoozeMinutes]), «Пропустить». */
	/**
	 * [alert] — показ по повтору: прежнее уведомление снимается и публикуется заново, чтобы снова прозвучать и
	 * всплыть. Без него (перепланирование, запуск приложения) уже показанное уведомление обновляется молча.
	 */
	fun showDose(alarm: ReminderAlarm, medication: Medication, schedule: Schedule, snoozeMinutes: Int, alert: Boolean = false, look: ProfileLook? = null) {
		val dosage = listOf(schedule.dosage.stripTrailingZeros().toPlainString(), context.getString(doseUnitRes(schedule.dosageUnit)))
			.joinToString(" ")
		val notification = NotificationCompat.Builder(context, CHANNEL_DOSES)
			.setSmallIcon(R.drawable.ic_notification_dose)
			.setLargeIcon(NotificationIcons.medication(context, medication, look?.icon))
			.setContentTitle(medication.name)
			.setContentText(context.getString(R.string.notify_dose_text, dosage))
			// Профиль — рядом с названием приложения в шапке уведомления (когда профилей несколько)
			.setSubText(look?.name)
			// Цвет профиля красит название приложения и значок в шапке: профиль узнаётся с первого взгляда
			.setColor(look?.color ?: Notification.COLOR_DEFAULT)
			.setGroup(groupKey(alarm.profileId))
			.setCategory(NotificationCompat.CATEGORY_REMINDER)
			.setPriority(NotificationCompat.PRIORITY_HIGH)
			// Постоянное: не смахивается, пока приём не отмечен или не пропущен автоматически (см. cancelDose)
			.setOngoing(true)
			// Повторный показ при перепланировании (например, запуск приложения) не звенит и не всплывает заново
			.setOnlyAlertOnce(true)
			.setContentIntent(openProfile(DeepLink(alarm.profileId, DeepLink.Target.DOSE), requestCode = alarm.key))
			// Смахнули — приложение узнаёт и вернёт уведомление, если приём всё ещё не отмечен
			.setDeleteIntent(actionIntent(ReminderIntents.ACTION_DISMISSED, alarm))
			// «Принять» — первым: это главное действие
			.addAction(0, context.getString(R.string.notify_action_taken), actionIntent(ReminderIntents.ACTION_TAKEN, alarm))
			.addAction(0, context.resources.getQuantityString(R.plurals.notify_action_snooze, snoozeMinutes, snoozeMinutes), actionIntent(ReminderIntents.ACTION_SNOOZE, alarm))
			.addAction(0, context.getString(R.string.notify_action_skipped), actionIntent(ReminderIntents.ACTION_SKIPPED, alarm))
			.build()
		if (alert) NotificationManagerCompat.from(context).cancel(alarm.key.hashCode())
		post(alarm.profileId, alarm.key.hashCode(), notification, look)
	}

	/**
	 * Напоминание об измерении: «Внести» открывает окно ввода этого измерения, как у приёма есть «Отложить N мин» и
	 * «Пропустить» (измерение закрывается без записи).
	 */
	fun showRecord(alarm: ReminderAlarm, type: RecordType, snoozeMinutes: Int, alert: Boolean = false, look: ProfileLook? = null) {
		val link = DeepLink(alarm.profileId, DeepLink.Target.RECORD, typeId = type.id, scheduleId = alarm.scheduleId, atMillis = alarm.atMillis)
		val notification = NotificationCompat.Builder(context, CHANNEL_RECORDS)
			.setSmallIcon(R.drawable.ic_notification_dose)
			.setLargeIcon(NotificationIcons.record(context, type, look?.icon))
			.setContentTitle(type.localized(context).name)
			.setContentText(context.getString(R.string.notify_record_text))
			.setSubText(look?.name)
			// Цвет профиля красит название приложения и значок в шапке: профиль узнаётся с первого взгляда
			.setColor(look?.color ?: Notification.COLOR_DEFAULT)
			.setGroup(groupKey(alarm.profileId))
			.setCategory(NotificationCompat.CATEGORY_REMINDER)
			// Как у приёма: не уходит, пока запись не внесена; смахнули — вернётся (повтор)
			.setOngoing(true)
			.setOnlyAlertOnce(true)
			.setDeleteIntent(actionIntent(ReminderIntents.ACTION_RECORD_DISMISSED, alarm))
			.setContentIntent(openProfile(link, requestCode = alarm.key))
			.addAction(0, context.getString(R.string.notify_action_record), openProfile(link, requestCode = "${alarm.key}|confirm"))
			.addAction(0, context.resources.getQuantityString(R.plurals.notify_action_snooze, snoozeMinutes, snoozeMinutes), actionIntent(ReminderIntents.ACTION_RECORD_SNOOZE, alarm))
			.addAction(0, context.getString(R.string.notify_action_skipped), actionIntent(ReminderIntents.ACTION_RECORD_SKIP, alarm))
			.build()
		if (alert) NotificationManagerCompat.from(context).cancel(recordId(alarm))
		post(alarm.profileId, recordId(alarm), notification, look)
	}

	fun cancelRecord(alarm: ReminderAlarm) = cancel(alarm.profileId, recordId(alarm))

	/**
	 * Одно уведомление вместо нескольких: лекарства, которые пора принять, списком. Нажатие открывает окно подтверждения
	 * сразу всех ([DeepLink.Target.DOSE_GROUP]); кнопки — «Принять все», «Отложить N мин» и «Пропустить все».
	 */
	fun showDoseGroup(profileId: String, items: List<Pair<Medication, Schedule>>, snoozeMinutes: Int, alert: Boolean = false, look: ProfileLook? = null) {
		val style = NotificationCompat.InboxStyle()
		items.forEach { (medication, schedule) ->
			val dosage = listOf(schedule.dosage.stripTrailingZeros().toPlainString(), context.getString(doseUnitRes(schedule.dosageUnit))).joinToString(" ")
			style.addLine("${medication.name} — $dosage")
		}
		val notification = NotificationCompat.Builder(context, CHANNEL_DOSES)
			.setSmallIcon(R.drawable.ic_notification_dose)
			// Значки лекарств собираются в один: по ним видно, что приёмов несколько и каких
			.setLargeIcon(NotificationIcons.group(context, items.map { it.first }, look?.icon))
			.setContentTitle(context.getString(R.string.notify_group_title, items.size))
			.setContentText(items.joinToString(", ") { it.first.name })
			.setSubText(look?.name)
			// Цвет профиля красит название приложения и значок в шапке: профиль узнаётся с первого взгляда
			.setColor(look?.color ?: Notification.COLOR_DEFAULT)
			.setGroup(groupKey(profileId))
			.setStyle(style)
			.setCategory(NotificationCompat.CATEGORY_REMINDER)
			.setPriority(NotificationCompat.PRIORITY_HIGH)
			.setOngoing(true)
			.setOnlyAlertOnce(true)
			.setContentIntent(openProfile(DeepLink(profileId, DeepLink.Target.DOSE_GROUP), requestCode = "group|$profileId"))
			.setDeleteIntent(groupIntent(ReminderIntents.ACTION_GROUP_DISMISSED, profileId))
			.addAction(0, context.getString(R.string.notify_action_taken_all), groupIntent(ReminderIntents.ACTION_GROUP_TAKEN, profileId))
			.addAction(0, context.resources.getQuantityString(R.plurals.notify_action_snooze, snoozeMinutes, snoozeMinutes), groupIntent(ReminderIntents.ACTION_GROUP_SNOOZE, profileId))
			// Как у одиночного приёма: «Пропустить» есть и в объединённом уведомлении (для всех его приёмов)
			.addAction(0, context.getString(R.string.notify_action_skipped_all), groupIntent(ReminderIntents.ACTION_GROUP_SKIPPED, profileId))
			.build()
		if (alert) NotificationManagerCompat.from(context).cancel(groupId(profileId))
		post(profileId, groupId(profileId), notification, look)
	}

	fun cancelDoseGroup(profileId: String) = cancel(profileId, groupId(profileId))

	private fun groupIntent(action: String, profileId: String): PendingIntent = PendingIntent.getBroadcast(
		context,
		"group|$profileId|$action".hashCode(),
		ReminderIntents.groupActionIntent(context, action, profileId),
		PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
	)

	fun cancelDose(alarm: ReminderAlarm) = cancel(alarm.profileId, alarm.key.hashCode())

	/** [daysLeft] — на сколько дней хватит остатка, если уведомление по дням (иначе — по количеству). */
	fun showLowStock(profileId: String, medication: Medication, look: ProfileLook? = null, daysLeft: Int? = null) {
		val stock = listOfNotNull(
			medication.stockAmount?.stripTrailingZeros()?.toPlainString(),
			context.getString(doseUnitRes(medication.stockUnit)),
		).joinToString(" ")
		val notification = NotificationCompat.Builder(context, CHANNEL_STOCK)
			.setSmallIcon(R.drawable.ic_notification_dose)
			.setLargeIcon(NotificationIcons.medication(context, medication, look?.icon))
			.setContentTitle(medication.name)
			.setContentText(
				if (daysLeft != null) context.getString(R.string.notify_low_stock_days, stock, daysLeft) else context.getString(R.string.notify_low_stock_text, stock),
			)
			.setSubText(look?.name)
			// Цвет профиля красит название приложения и значок в шапке: профиль узнаётся с первого взгляда
			.setColor(look?.color ?: Notification.COLOR_DEFAULT)
			.setGroup(groupKey(profileId))
			.setCategory(NotificationCompat.CATEGORY_STATUS)
			.setAutoCancel(true)
			.setContentIntent(openProfile(DeepLink(profileId, DeepLink.Target.TODAY), requestCode = "low|$profileId|${medication.id}"))
			.build()
		post(profileId, "low|$profileId|${medication.id}".hashCode(), notification, look)
	}

	/**
	 * Без разрешения на уведомления (Android 13+ или выключено в системе) ничего не показываем. Уведомление входит в группу
	 * своего профиля ([groupKey]), и у группы появляется сводка: без неё Android сам собирает все уведомления приложения
	 * в одну пачку, и напоминания разных профилей перемешиваются.
	 */
	@SuppressLint("MissingPermission")
	private fun post(profileId: String, id: Int, notification: Notification, look: ProfileLook?) {
		val manager = NotificationManagerCompat.from(context)
		if (!manager.areNotificationsEnabled()) return
		manager.notify(id, notification)
		remember(profileId, id, shown = true)
		manager.notify(summaryId(profileId), summary(profileId, look))
	}

	/** Снимает уведомление профиля; сводка его группы уходит вместе с последним уведомлением. */
	private fun cancel(profileId: String, id: Int) {
		NotificationManagerCompat.from(context).cancel(id)
		remember(profileId, id, shown = false)
		if (children(profileId).isEmpty()) NotificationManagerCompat.from(context).cancel(summaryId(profileId))
	}

	/**
	 * Снимает сводки групп, в которых не осталось уведомлений: например, пользователь нажал на уведомление о низком
	 * остатке (оно закрывается само), и у профиля больше ничего нет. Одинокая сводка выглядела бы пустым уведомлением.
	 */
	fun pruneSummaries() {
		val manager = context.getSystemService(NotificationManager::class.java)
		val active = runCatching { manager.activeNotifications.toList() }.getOrDefault(emptyList())
		active.filter { it.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0 }.forEach { summary ->
			val group = summary.notification.group ?: return@forEach
			if (!group.startsWith(GROUP_PREFIX)) return@forEach
			if (children(group.removePrefix(GROUP_PREFIX)).isEmpty()) manager.cancel(summary.id)
		}
	}

	/** Сводка группы профиля: сама не звучит (звучат уведомления), нажатие открывает профиль. */
	private fun summary(profileId: String, look: ProfileLook?): Notification = NotificationCompat.Builder(context, CHANNEL_DOSES)
		.setSmallIcon(R.drawable.ic_notification_dose)
		.setContentTitle(look?.name ?: context.getString(R.string.app_name))
		.setSubText(look?.name)
		.setColor(look?.color ?: Notification.COLOR_DEFAULT)
		.setGroup(groupKey(profileId))
		.setGroupSummary(true)
		.setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
		.setOnlyAlertOnce(true)
		.setCategory(NotificationCompat.CATEGORY_REMINDER)
		.setContentIntent(openProfile(DeepLink(profileId, DeepLink.Target.DOSE), requestCode = "summary|$profileId"))
		.build()

	/**
	 * id уведомлений группы профиля, кроме сводки. Система применяет notify и cancel не мгновенно, поэтому только что
	 * показанные и снятые уведомления учитываются по своей памяти ([recent]).
	 */
	private fun children(profileId: String): Set<Int> {
		val key = groupKey(profileId)
		val summary = summaryId(profileId)
		val manager = context.getSystemService(NotificationManager::class.java)
		val ids = runCatching { manager.activeNotifications.toList() }.getOrDefault(emptyList())
			.filter { it.notification.group == key && it.id != summary }
			.map { it.id }
			.toMutableSet()
		val now = System.currentTimeMillis()
		synchronized(recent) {
			recent.entries.removeAll { now - it.value.at > RECENT_MILLIS }
			for ((id, change) in recent) {
				if (!change.shown) ids -= id else if (change.profileId == profileId) ids += id
			}
		}
		return ids
	}

	private fun remember(profileId: String, id: Int, shown: Boolean) = synchronized(recent) {
		recent[id] = RecentChange(profileId, shown, System.currentTimeMillis())
	}

	/** Открывает приложение на профиле из [link]. [requestCode] делает PendingIntent уникальным для уведомления. */
	private fun openProfile(link: DeepLink, requestCode: String): PendingIntent = PendingIntent.getActivity(
		context,
		requestCode.hashCode(),
		DeepLinks.intent(context, link),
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
		const val CHANNEL_RECORDS = "records"
		const val CHANNEL_STOCK = "stock"

		/** id уведомления о записи: отдельно от приёмов, даже при совпадении строк. */
		fun recordId(alarm: ReminderAlarm): Int = "rec|${alarm.key}".hashCode()

		/** id объединённого уведомления о приёмах профиля. */
		fun groupId(profileId: String): Int = "group|$profileId".hashCode()

		private const val GROUP_PREFIX = "profile|"

		/** Группа уведомлений профиля: у каждого профиля своя, поэтому Android не смешивает их уведомления. */
		fun groupKey(profileId: String): String = GROUP_PREFIX + profileId

		/** id сводки группы профиля. */
		fun summaryId(profileId: String): Int = "summary|$profileId".hashCode()

		/** Сколько помнить свои notify и cancel, пока система их не применила. */
		private const val RECENT_MILLIS = 5_000L

		/** Недавние показы и снятия уведомлений: общие для всех экземпляров, как и сами уведомления. */
		private val recent = HashMap<Int, RecentChange>()
	}

	private class RecentChange(val profileId: String, val shown: Boolean, val at: Long)
}

/**
 * Как профиль выглядит в уведомлении: имя в шапке (если профилей несколько), цвет профиля ([Notification.COLOR_DEFAULT] — по
 * умолчанию) и цвета крупного значка ([icon]; `null` — палитра приложения, на Android 12+ это и есть Monet).
 */
internal data class ProfileLook(val name: String?, val color: Int, val icon: IconColors? = null)
