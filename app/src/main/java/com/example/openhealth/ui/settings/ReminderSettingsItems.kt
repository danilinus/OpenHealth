@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.example.openhealth.ui.settings

import androidx.compose.material3.rememberModalBottomSheetState
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Snooze
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.openhealth.R
import com.example.openhealth.app
import com.example.openhealth.data.AppSettings
import com.example.openhealth.domain.SnoozePolicy
import com.example.openhealth.reminders.ReminderPermissions
import com.example.openhealth.ui.common.SectionHeader
import com.example.openhealth.ui.common.rowColors
import kotlinx.coroutines.launch

/** Раздел «Напоминания» в настройках: разрешения и длительность отсрочки. */
internal fun LazyListScope.reminderSettingsItems() {
	item { SectionHeader(stringResource(R.string.reminders_section)) }
	item { NotificationsRow(index = 0, count = 5) }
	item { ExactAlarmRow(index = 1, count = 5) }
	item { BatteryRow(index = 2, count = 5) }
	item { SnoozeRow(index = 3, count = 5) }
	item { ProfileColorRow(index = 4, count = 5) }
}

/** Переключатель: красить шапку уведомлений в цвет профиля (выбранный им или системный). */
@Composable
private fun ProfileColorRow(index: Int, count: Int) {
	val app = LocalContext.current.app
	val settings by app.settings.settings.collectAsState(initial = AppSettings())
	val scope = rememberCoroutineScope()
	fun toggle(on: Boolean) {
		scope.launch {
			app.settings.setProfileColorInNotifications(on)
			// Уже показанные уведомления перерисовываются при перепланировании
			app.reminders.rescheduleAll()
		}
	}
	SegmentedListItem(
		onClick = { toggle(!settings.profileColorInNotifications) },
		shapes = ListItemDefaults.segmentedShapes(index, count),
		colors = rowColors(),
		leadingContent = { Icon(Icons.Filled.Palette, null) },
		supportingContent = { Text(stringResource(R.string.reminders_profile_color_hint)) },
		trailingContent = { com.example.openhealth.ui.common.HapticSwitch(checked = settings.profileColorInNotifications, onCheckedChange = { toggle(it) }) },
	) { Text(stringResource(R.string.reminders_profile_color), style = MaterialTheme.typography.titleMedium) }
}

@Composable
private fun NotificationsRow(index: Int, count: Int) {
	val context = LocalContext.current
	var allowed by remember { mutableStateOf(ReminderPermissions.notificationsAllowed(context)) }
	LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { allowed = ReminderPermissions.notificationsAllowed(context) }
	val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
		allowed = ReminderPermissions.notificationsAllowed(context)
	}
	SegmentedListItem(
		onClick = {
			if (ReminderPermissions.canAskForNotifications(context)) {
				ReminderPermissions.markAskedForNotifications(context)
				launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
			} else {
				// Запрос уже показывали или разрешение не в системном диалоге: меняем в системных настройках приложения
				context.startActivity(ReminderPermissions.appNotificationSettingsIntent(context))
			}
		},
		shapes = ListItemDefaults.segmentedShapes(index, count),
		colors = rowColors(),
		leadingContent = { Icon(Icons.Filled.Notifications, null) },
		supportingContent = {
			Text(stringResource(if (allowed) R.string.reminders_notifications_on else R.string.reminders_notifications_off))
		},
	) { Text(stringResource(R.string.reminders_notifications), style = MaterialTheme.typography.titleMedium) }
}

@Composable
private fun ExactAlarmRow(index: Int, count: Int) {
	val context = LocalContext.current
	var allowed by remember { mutableStateOf(ReminderPermissions.exactAlarmsAllowed(context)) }
	LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { allowed = ReminderPermissions.exactAlarmsAllowed(context) }
	val needed = ReminderPermissions.exactAlarmsNeeded()
	SegmentedListItem(
		onClick = { context.startActivity(ReminderPermissions.exactAlarmSettingsIntent(context)) },
		enabled = needed,
		shapes = ListItemDefaults.segmentedShapes(index, count),
		colors = rowColors(),
		leadingContent = { Icon(Icons.Filled.Alarm, null) },
		supportingContent = {
			Text(
				stringResource(
					when {
						!needed -> R.string.reminders_exact_not_needed
						allowed -> R.string.reminders_exact_on
						else -> R.string.reminders_exact_off
					},
				),
			)
		},
	) { Text(stringResource(R.string.reminders_exact), style = MaterialTheme.typography.titleMedium) }
}

/** Работа без ограничений батареи: на некоторых оболочках (ColorOS и др.) без неё напоминание может опоздать или не прийти. */
@Composable
private fun BatteryRow(index: Int, count: Int) {
	val context = LocalContext.current
	var allowed by remember { mutableStateOf(ReminderPermissions.batteryUnrestricted(context)) }
	LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { allowed = ReminderPermissions.batteryUnrestricted(context) }
	SegmentedListItem(
		onClick = {
			// Системный запрос есть не везде: тогда открываются общие настройки оптимизации
			runCatching { context.startActivity(ReminderPermissions.batteryRequestIntent(context)) }
				.onFailure { context.startActivity(ReminderPermissions.batterySettingsIntent()) }
		},
		shapes = ListItemDefaults.segmentedShapes(index, count),
		colors = rowColors(),
		leadingContent = { Icon(Icons.Filled.BatteryChargingFull, null) },
		supportingContent = { Text(stringResource(if (allowed) R.string.reminders_battery_on else R.string.reminders_battery_off)) },
	) { Text(stringResource(R.string.reminders_battery), style = MaterialTheme.typography.titleMedium) }
}

/** Длительность отсрочки из уведомления. Значение хранится в DataStore; выбирается в листе. */
@Composable
private fun SnoozeRow(index: Int, count: Int) {
	val app = LocalContext.current.app
	val repo = app.settings
	val settings by repo.settings.collectAsState(initial = AppSettings())
	val scope = rememberCoroutineScope()
	var choosing by remember { mutableStateOf(false) }
	SegmentedListItem(
		onClick = { choosing = true },
		shapes = ListItemDefaults.segmentedShapes(index, count),
		colors = rowColors(),
		leadingContent = { Icon(Icons.Filled.Snooze, null) },
		supportingContent = { Text(stringResource(R.string.reminders_snooze_value, settings.snoozeMinutes)) },
	) { Text(stringResource(R.string.reminders_snooze), style = MaterialTheme.typography.titleMedium) }

	if (choosing) {
		ModalBottomSheet(onDismissRequest = { choosing = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
			Text(
				stringResource(R.string.reminders_snooze),
				style = MaterialTheme.typography.titleMedium,
				modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
			)
			Column {
				SnoozePolicy.MINUTES.forEach { minutes ->
					val selected = minutes == settings.snoozeMinutes
					ListItem(
						trailingContent = { RadioButton(selected = selected, onClick = null) },
						modifier = Modifier.selectable(selected = selected, role = Role.RadioButton) {
							scope.launch {
								repo.setSnoozeMinutes(minutes)
								// Подпись «Отложить N мин» в уже показанных уведомлениях обновится при перепланировании
								app.reminders.rescheduleAll()
							}
							choosing = false
						},
					) { Text(stringResource(R.string.reminders_snooze_value, minutes)) }
				}
			}
		}
	}
}
