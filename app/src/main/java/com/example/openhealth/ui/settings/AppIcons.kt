package com.example.openhealth.ui.settings

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.example.openhealth.R

/**
 * Значок приложения. Каждый существует в двух видах: обычные цвета (по умолчанию) и Monet (цвета обоев).
 * Каждому виду соответствует `activity-alias` в манифесте; включён ровно один — он и виден в лаунчере.
 * Слои адаптивной иконки (фон и передний план) нужны ещё и для предпросмотра в настройках.
 */
enum class AppIcon(
	val alias: String,
	val nameRes: Int,
	val foreground: Int,
	val monetForeground: Int,
) {
	Heart("IconHeart", R.string.icon_heart, R.drawable.logo_heart_fg, R.drawable.logo_heart_monet_fg),
	Capsule("IconCapsule", R.string.icon_capsule, R.drawable.logo_capsule_fg, R.drawable.logo_capsule_monet_fg),
	Plus("IconPlus", R.string.icon_plus, R.drawable.logo_plus_fg, R.drawable.logo_plus_monet_fg),
	Drop("IconDrop", R.string.icon_drop, R.drawable.logo_drop_fg, R.drawable.logo_drop_monet_fg),
}

/** Выбранный значок: логотип и признак Monet. */
data class IconChoice(val icon: AppIcon, val monet: Boolean)

object AppIcons {
	// Полное имя класса alias: пространство имён приложения, а не applicationId (у сборок .benchmark они различаются).
	private const val NAMESPACE = "com.example.openhealth"

	private fun component(context: Context, choice: IconChoice) =
		ComponentName(context.packageName, "$NAMESPACE.${choice.icon.alias}${if (choice.monet) "Monet" else ""}")

	/** Порядок важен: первый — «Сердце» обычное, он включён в манифесте по умолчанию. */
	private val all = AppIcon.entries.flatMap { listOf(IconChoice(it, false), IconChoice(it, true)) }

	/** Что включено сейчас. Пока ничего не переключали, включён первый (так задано в манифесте). */
	fun current(context: Context): IconChoice {
		val pm = context.packageManager
		return all.firstOrNull { pm.getComponentEnabledSetting(component(context, it)) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED }
			?: all.first()
	}

	/** Включает выбранный значок и выключает остальные, не завершая приложение. */
	fun apply(context: Context, selected: IconChoice) {
		val pm = context.packageManager
		// Сначала включаем нужный, потом выключаем остальные: так в лаунчере всегда есть хотя бы один вход.
		pm.setComponentEnabledSetting(component(context, selected), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
		all.filter { it != selected }.forEach {
			pm.setComponentEnabledSetting(component(context, it), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
		}
	}
}
