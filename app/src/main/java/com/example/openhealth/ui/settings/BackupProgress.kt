@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.settings

import com.example.openhealth.data.userText
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.app
import com.example.openhealth.data.backup.BackupTask

/**
 * Ход и итог сохранения или восстановления копии. Стоит в корне навигации, поэтому итог виден на любом экране. Окно хода можно
 * свернуть: работа продолжится, а ход останется в [BackupProgressCard]. Пока работа идёт, экран не гаснет.
 */
@Composable
internal fun BackupTaskDialog() {
	val context = LocalContext.current
	val manager = context.app.backup
	val task by manager.task.collectAsState()
	val running = task is BackupTask.Running
	var collapsed by rememberSaveable(running) { mutableStateOf(false) }
	if (running) KeepScreenOn()
	when (val current = task) {
		null -> Unit
		is BackupTask.Running -> if (!collapsed) ProgressDialog(current) { collapsed = true }
		is BackupTask.Saved -> MessageDialog(
			stringResource(R.string.backup_saved),
			listOfNotNull(
				stringResource(R.string.backup_saved_text, current.profiles),
				if (current.settings) stringResource(R.string.backup_saved_settings) else null,
			).joinToString("\n"),
			manager::dismissTask,
		)
		is BackupTask.Restored -> {
			val result = current.result
			val icon = remember(current) { if (result.settings) AppIcons.toRestore(context, current.icon) else null }
			MessageDialog(
				stringResource(R.string.backup_restored),
				listOfNotNull(
					stringResource(R.string.backup_restored_text, result.profiles, result.created, result.added),
					if (result.settings) stringResource(R.string.backup_restored_settings) else null,
					if (result.secretsOmitted) stringResource(R.string.backup_restored_secrets) else null,
					if (icon != null) stringResource(R.string.backup_restored_icon) else null,
				).joinToString("\n\n"),
			) {
				manager.dismissTask()
				icon?.let { AppIcons.apply(context, it) }
			}
		}
		is BackupTask.Failed -> MessageDialog(stringResource(R.string.backup_failed), current.error.userText(androidx.compose.ui.platform.LocalContext.current), manager::dismissTask)
	}
}

/** Ход работы с копией строкой в списке (профили, настройки); пока ничего не идёт — пусто. */
@Composable
internal fun BackupProgressCard(modifier: Modifier = Modifier) {
	val task by LocalContext.current.app.backup.task.collectAsState()
	val running = task as? BackupTask.Running ?: return
	Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.secondaryContainer) {
		Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
			Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
				Icon(running.icon(), contentDescription = null)
				Column(Modifier.weight(1f)) {
					Text(running.title(), style = MaterialTheme.typography.titleMedium)
					if (running.profile > 0) {
						Text(stringResource(R.string.backup_progress, running.profile, running.profiles), style = MaterialTheme.typography.bodyMedium)
					}
				}
			}
			ProgressBar(running)
			Text(stringResource(R.string.backup_progress_card_hint), style = MaterialTheme.typography.bodySmall)
		}
	}
}

@Composable
private fun ProgressDialog(task: BackupTask.Running, onCollapse: () -> Unit) {
	AlertDialog(
		onDismissRequest = onCollapse,
		icon = { Icon(task.icon(), contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
		title = { Text(task.title(), textAlign = TextAlign.Center) },
		text = {
			Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
				ProgressBar(task)
				if (task.profile > 0) Text(stringResource(R.string.backup_progress, task.profile, task.profiles), style = MaterialTheme.typography.titleMedium)
				Text(stringResource(R.string.backup_progress_hint), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
			}
		},
		shape = MaterialTheme.shapes.extraLarge,
		confirmButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onCollapse) { Text(stringResource(R.string.backup_progress_collapse)) } },
	)
}

@Composable
private fun ProgressBar(task: BackupTask.Running) {
	val fraction by animateFloatAsState(task.fraction, label = "backup")
	LinearWavyProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
}

private fun BackupTask.Running.icon() = if (restoring) Icons.Filled.Restore else Icons.Filled.Backup

@Composable
private fun BackupTask.Running.title() = stringResource(if (restoring) R.string.backup_restoring else R.string.backup_saving)

@Composable
private fun KeepScreenOn() {
	val view = LocalView.current
	DisposableEffect(view) {
		view.keepScreenOn = true
		onDispose { view.keepScreenOn = false }
	}
}
