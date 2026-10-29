package com.example.openhealth.reminders

import android.content.Context
import android.content.Intent
import com.example.openhealth.MainActivity

/**
 * Переход из уведомления: профиль, к которому относится уведомление, и что в нём открыть.
 * [typeId] нужен для [Target.RECORD] — вид записи, который нужно внести.
 */
data class DeepLink(val profileId: String, val target: Target, val typeId: String? = null) {
	/** [DOSE_GROUP] — объединённое уведомление о нескольких приёмах: открывает окно подтверждения сразу всех. */
	enum class Target { DOSE, RECORD, DOSE_GROUP }
}

/** Намерение перехода из уведомления в [MainActivity] и разбор этого намерения. */
object DeepLinks {
	const val ACTION_OPEN = "com.example.openhealth.reminders.OPEN"

	private const val EXTRA_PROFILE = "deepLinkProfileId"
	private const val EXTRA_TARGET = "deepLinkTarget"
	private const val EXTRA_TYPE = "deepLinkTypeId"

	fun intent(context: Context, link: DeepLink): Intent = Intent(context, MainActivity::class.java)
		.setAction(ACTION_OPEN)
		.putExtra(EXTRA_PROFILE, link.profileId)
		.putExtra(EXTRA_TARGET, link.target.name)
		.putExtra(EXTRA_TYPE, link.typeId)

	/** Ссылка из намерения, или `null`, если это обычный запуск приложения. */
	fun parse(intent: Intent?): DeepLink? {
		if (intent?.action != ACTION_OPEN) return null
		val profileId = intent.getStringExtra(EXTRA_PROFILE) ?: return null
		val target = intent.getStringExtra(EXTRA_TARGET)?.let { runCatching { DeepLink.Target.valueOf(it) }.getOrNull() } ?: return null
		return DeepLink(profileId, target, intent.getStringExtra(EXTRA_TYPE))
	}
}
