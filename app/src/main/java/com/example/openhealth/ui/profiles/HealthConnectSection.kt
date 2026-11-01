package com.example.openhealth.ui.profiles

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import com.example.openhealth.R
import com.example.openhealth.app
import com.example.openhealth.data.health.HealthConnectState
import com.example.openhealth.ui.common.SwitchLine
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private const val HEALTH_CONNECT_PACKAGE = "com.google.android.apps.healthdata"

/**
 * Связь профиля с Health Connect: переключатель, выдача разрешений, ручная сверка и время последней. Включение относится
 * к этому устройству и этому профилю; данные вносятся в записи профиля сами при каждом открытии.
 */
@Composable
fun HealthConnectSection(profileId: String, context: Context) {
	val hc = context.app.healthConnect
	val scope = rememberCoroutineScope()
	val state = remember { hc.state() }
	var enabled by remember { mutableStateOf(hc.enabled(profileId)) }
	var granted by remember { mutableStateOf(false) }
	var background by remember { mutableStateOf(false) }
	var last by remember { mutableLongStateOf(hc.lastSync(profileId)) }
	var result by remember { mutableStateOf<Int?>(null) }
	var busy by remember { mutableStateOf(false) }
	var history by remember { mutableStateOf(false) }
	var removed by remember { mutableStateOf<Int?>(null) }
	var askDisable by remember { mutableStateOf(false) }

	fun syncNow() {
		scope.launch {
			busy = true
			result = hc.sync(profileId)
			last = hc.lastSync(profileId)
			busy = false
		}
	}

	val request = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) {
		scope.launch {
			granted = hc.permissionsGranted()
			background = hc.backgroundGranted()
			history = hc.historyGranted()
			if (granted && enabled) syncNow()
		}
	}
	LaunchedEffect(Unit) {
		granted = hc.permissionsGranted()
		background = hc.backgroundGranted()
		history = hc.historyGranted()
	}

	if (askDisable) {
		fun disable(remove: Boolean) {
			askDisable = false
			enabled = false
			hc.setEnabled(profileId, false)
			if (remove) scope.launch { result = null; removed = hc.removeImported(profileId) }
		}
		AlertDialog(
			onDismissRequest = { askDisable = false },
			title = { Text(stringResource(R.string.hc_disable_title)) },
			text = { Text(stringResource(R.string.hc_disable_text)) },
			confirmButton = { TextButton(onClick = { disable(true) }) { Text(stringResource(R.string.hc_disable_remove)) } },
			dismissButton = { TextButton(onClick = { disable(false) }) { Text(stringResource(R.string.hc_disable_keep)) } },
		)
	}

	Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
		Text(stringResource(R.string.hc_title), style = MaterialTheme.typography.labelLarge)
		when (state) {
			HealthConnectState.AVAILABLE -> {
				SwitchLine(
					title = stringResource(R.string.hc_enable),
					checked = enabled,
					onCheckedChange = { on ->
						if (on) {
							enabled = true
							hc.setEnabled(profileId, true)
							if (granted) syncNow() else request.launch(hc.permissions)
						} else {
							askDisable = true
						}
					},
				)
				removed?.let { Text(stringResource(R.string.hc_removed, it), style = MaterialTheme.typography.bodySmall) }
				Text(stringResource(R.string.hc_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
				if (enabled && !granted) {
					Text(stringResource(R.string.hc_need_permission), style = MaterialTheme.typography.bodyMedium)
					OutlinedButton(onClick = { request.launch(hc.permissions) }) { Text(stringResource(R.string.hc_grant)) }
				}
				if (enabled && granted) {
					Text(
						if (last == 0L) stringResource(R.string.hc_never)
						else stringResource(
							R.string.hc_last_sync,
							DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).format(Instant.ofEpochMilli(last).atZone(ZoneId.systemDefault())),
						),
						style = MaterialTheme.typography.bodySmall,
					)
					result?.let { Text(stringResource(R.string.hc_imported, it), style = MaterialTheme.typography.bodySmall) }
					hc.lastReport(profileId).takeIf { it.isNotBlank() }?.let { report ->
						Text(stringResource(R.string.hc_report, report), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
					}
					if (!background) {
						Text(stringResource(R.string.hc_background_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
						OutlinedButton(onClick = { request.launch(setOf(hc.backgroundPermission)) }) { Text(stringResource(R.string.hc_background_grant)) }
					} else {
						Text(stringResource(R.string.hc_background_on), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
					}
						if (!history) {
							Text(stringResource(R.string.hc_history_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
							OutlinedButton(onClick = { request.launch(setOf(hc.historyPermission)) }) { Text(stringResource(R.string.hc_history_grant)) }
						}
					OutlinedButton(onClick = ::syncNow, enabled = !busy) { Text(stringResource(R.string.hc_sync_now)) }
				}
			}
			HealthConnectState.NEEDS_UPDATE, HealthConnectState.UNAVAILABLE -> {
				Text(
					stringResource(if (state == HealthConnectState.NEEDS_UPDATE) R.string.hc_needs_update else R.string.hc_unavailable),
					style = MaterialTheme.typography.bodyMedium,
				)
				OutlinedButton(onClick = {
					context.startActivity(
						Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$HEALTH_CONNECT_PACKAGE")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
					)
				}) { Text(stringResource(R.string.hc_install)) }
			}
		}
	}
}
