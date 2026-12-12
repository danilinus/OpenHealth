package com.example.openhealth.reminders

import android.content.Context
import android.content.Intent
import com.example.openhealth.MainActivity

/**
 * Переход из уведомления: профиль, к которому относится уведомление, и что в нём открыть.
 * [typeId] нужен для [Target.RECORD] — вид записи, который нужно внести; [scheduleId] и [atMillis] — плановое измерение,
 * о котором напоминание (если оно известно, открывается именно оно).
 */
data class DeepLink(val profileId: String, val target: Target, val typeId: String? = null, val scheduleId: String? = null, val atMillis: Long? = null) {
	/**
	 * [DOSE] — напоминание о приёме: «Дневник» на сегодня и окно приёма (одного или всех текущих сразу).
	 * [DOSE_GROUP] — объединённое уведомление о нескольких приёмах: то же. [TODAY] — только «Дневник» на сегодня
	 * (низкий остаток). [RECORD] — ввод значения записи.
	 */
	enum class Target { DOSE, RECORD, DOSE_GROUP, TODAY }
}

/** Намерение перехода из уведомления в [MainActivity] и разбор этого намерения. */
object DeepLinks {
	const val ACTION_OPEN = "com.example.openhealth.reminders.OPEN"

	private const val EXTRA_PROFILE = "deepLinkProfileId"
	private const val EXTRA_TARGET = "deepLinkTarget"
	private const val EXTRA_TYPE = "deepLinkTypeId"
	private const val EXTRA_SCHEDULE = "deepLinkScheduleId"
	private const val EXTRA_AT = "deepLinkAtMillis"

	fun intent(context: Context, link: DeepLink): Intent = Intent(context, MainActivity::class.java)
		.setAction(ACTION_OPEN)
		// В уже открытое окно (onNewIntent), а не второе окно поверх: иначе ссылку перехватило бы старое окно
		.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
		.putExtra(EXTRA_PROFILE, link.profileId)
		.putExtra(EXTRA_TARGET, link.target.name)
		.putExtra(EXTRA_TYPE, link.typeId)
		.putExtra(EXTRA_SCHEDULE, link.scheduleId)
		.apply { link.atMillis?.let { putExtra(EXTRA_AT, it) } }

	/** Ссылка из намерения, или `null`, если это обычный запуск приложения. */
	fun parse(intent: Intent?): DeepLink? {
		if (intent?.action != ACTION_OPEN) return null
		val profileId = intent.getStringExtra(EXTRA_PROFILE) ?: return null
		val target = intent.getStringExtra(EXTRA_TARGET)?.let { runCatching { DeepLink.Target.valueOf(it) }.getOrNull() } ?: return null
		val at = if (intent.hasExtra(EXTRA_AT)) intent.getLongExtra(EXTRA_AT, 0) else null
		return DeepLink(profileId, target, intent.getStringExtra(EXTRA_TYPE), intent.getStringExtra(EXTRA_SCHEDULE), at)
	}
}
