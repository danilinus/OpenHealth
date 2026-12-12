@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.example.openhealth.ui.settings

import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.Icons
import com.example.openhealth.ui.common.AppTextField
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Restore
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import com.example.openhealth.domain.Profile
import com.example.openhealth.ui.common.EditSheet
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.app
import com.example.openhealth.data.backup.BackupException
import com.example.openhealth.data.backup.BackupManager
import com.example.openhealth.ui.common.HapticSwitch
import com.example.openhealth.ui.common.SectionHeader
import com.example.openhealth.ui.common.rowColors
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Раздел «Резервные копии» в настройках: файл с паролем или без, восстановление и автокопия в папку. */
internal fun LazyListScope.backupSettingsItems() {
	item { SectionHeader(stringResource(R.string.backup_section)) }
	item { SaveRow(index = 0, count = 3) }
	item { RestoreRow(index = 1, count = 3) }
	item { AutoRow(index = 2, count = 3) }
}

/** Итог операции в диалоге: сообщение и значок успеха или ошибки определяет текст. */
@Composable
private fun MessageDialog(title: String, text: String, onDismiss: () -> Unit) {
	AlertDialog(
		onDismissRequest = onDismiss,
		icon = { Icon(Icons.Filled.Backup, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
		title = { Text(title, textAlign = TextAlign.Center) },
		text = { Text(text, textAlign = TextAlign.Center) },
		shape = MaterialTheme.shapes.extraLarge,
		confirmButton = { Button(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(stringResource(R.string.ok)) } },
	)
}

/** Ввод пароля: для новой копии он необязателен ([optional]), для открытия зашифрованной — обязателен. */
@Composable
private fun PasswordDialog(title: String, hint: String, optional: Boolean, confirmLabel: String, onConfirm: (String?) -> Unit, onDismiss: () -> Unit) {
	var password by remember { mutableStateOf("") }
	AlertDialog(
		onDismissRequest = onDismiss,
		icon = { Icon(Icons.Filled.Backup, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
		title = { Text(title, textAlign = TextAlign.Center) },
		text = {
			Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
				Text(hint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
				AppTextField(
					value = password,
					onValueChange = { password = it },
					icon = Icons.Rounded.Password,
					label = { Text(stringResource(R.string.backup_password)) },
					singleLine = true,
					visualTransformation = PasswordVisualTransformation(),
				)
			}
		},
		shape = MaterialTheme.shapes.extraLarge,
		confirmButton = {
			Button(
				shapes = ButtonDefaults.shapes(),
				enabled = optional || password.isNotEmpty(),
				onClick = { onConfirm(password.ifEmpty { null }) },
			) { Text(confirmLabel) }
		},
		dismissButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
	)
}

/** Лист выбора профилей для копии: по умолчанию отмечены все; без отметок дальше не пройти. */
@Composable
private fun ProfilePickSheet(profiles: List<Profile>, onDismiss: () -> Unit, onNext: (Set<String>) -> Unit) {
	var selected by remember { mutableStateOf(profiles.map { it.id }.toSet()) }
	EditSheet(
		title = stringResource(R.string.backup_pick_title),
		saveLabel = stringResource(R.string.backup_pick_next),
		saveEnabled = selected.isNotEmpty(),
		onDismiss = onDismiss,
		onSave = { onNext(selected) },
	) {
		Text(stringResource(R.string.backup_pick_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
		Column {
			profiles.forEach { profile ->
				val checked = profile.id in selected
				val toggle = { on: Boolean -> selected = if (on) selected + profile.id else selected - profile.id }
				Row(
					Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).clickable { toggle(!checked) }.padding(horizontal = 4.dp, vertical = 4.dp),
					verticalAlignment = Alignment.CenterVertically,
				) {
					Checkbox(checked = checked, onCheckedChange = toggle)
					Text(profile.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
				}
			}
		}
	}
}

/** «Сохранить копию»: выбор профилей, необязательный пароль, потом выбор места файла. */
@Composable
private fun SaveRow(index: Int, count: Int) {
	val context = LocalContext.current
	val scope = rememberCoroutineScope()
	var picking by remember { mutableStateOf<List<Profile>?>(null) }
	var chosen by remember { mutableStateOf<Set<String>?>(null) }
	var asking by remember { mutableStateOf(false) }
	var password by remember { mutableStateOf<String?>(null) }
	var message by remember { mutableStateOf<Pair<String, String>?>(null) }
	val okTitle = stringResource(R.string.backup_saved)
	val failTitle = stringResource(R.string.backup_failed)
	val saved = { n: Int -> context.getString(R.string.backup_saved_text, n) }
	val picker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri: Uri? ->
		if (uri == null) return@rememberLauncherForActivityResult
		scope.launch {
			message = try {
				okTitle to saved(context.app.backup.export(uri, password, chosen))
			} catch (e: BackupException) {
				failTitle to (e.message ?: "")
			} catch (e: Exception) {
				failTitle to (e.message ?: "")
			}
			password = null
			chosen = null
		}
	}
	SegmentedListItem(
		onClick = { scope.launch { picking = context.app.registry.profiles.first() } },
		shapes = ListItemDefaults.segmentedShapes(index, count),
		colors = rowColors(),
		leadingContent = { Icon(Icons.Filled.Backup, null) },
		supportingContent = { Text(stringResource(R.string.backup_save_hint)) },
	) { Text(stringResource(R.string.backup_save), style = MaterialTheme.typography.titleMedium) }
	picking?.let { profiles ->
		ProfilePickSheet(
			profiles = profiles,
			onDismiss = { picking = null },
			onNext = { ids -> picking = null; chosen = ids; asking = true },
		)
	}
	if (asking) {
		PasswordDialog(
			title = stringResource(R.string.backup_save),
			hint = stringResource(R.string.backup_password_hint),
			optional = true,
			confirmLabel = stringResource(R.string.backup_choose_file),
			onConfirm = { value ->
				asking = false
				password = value
				picker.launch("openhealth-${LocalDate.now()}${BackupManager.EXTENSION}")
			},
			onDismiss = { asking = false; chosen = null },
		)
	}
	message?.let { (title, text) -> MessageDialog(title, text) { message = null } }
}

/** «Восстановить из копии»: выбор файла, пароль при необходимости, итог. */
@Composable
private fun RestoreRow(index: Int, count: Int) {
	val context = LocalContext.current
	val scope = rememberCoroutineScope()
	var file by remember { mutableStateOf<Uri?>(null) }
	var needPassword by remember { mutableStateOf(false) }
	var message by remember { mutableStateOf<Pair<String, String>?>(null) }
	val okTitle = stringResource(R.string.backup_restored)
	val failTitle = stringResource(R.string.backup_failed)

	fun restore(uri: Uri, password: String?) {
		scope.launch {
			message = try {
				val result = context.app.backup.restore(uri, password)
				okTitle to context.getString(R.string.backup_restored_text, result.profiles, result.created, result.added)
			} catch (e: BackupException) {
				failTitle to (e.message ?: "")
			} catch (e: Exception) {
				failTitle to (e.message ?: "")
			}
		}
	}

	val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
		if (uri == null) return@rememberLauncherForActivityResult
		scope.launch {
			try {
				if (context.app.backup.needsPassword(uri)) {
					file = uri
					needPassword = true
				} else {
					restore(uri, null)
				}
			} catch (e: Exception) {
				message = failTitle to (e.message ?: "")
			}
		}
	}
	SegmentedListItem(
		onClick = { picker.launch(arrayOf("*/*")) },
		shapes = ListItemDefaults.segmentedShapes(index, count),
		colors = rowColors(),
		leadingContent = { Icon(Icons.Filled.Restore, null) },
		supportingContent = { Text(stringResource(R.string.backup_restore_hint)) },
	) { Text(stringResource(R.string.backup_restore), style = MaterialTheme.typography.titleMedium) }
	if (needPassword) {
		PasswordDialog(
			title = stringResource(R.string.backup_restore),
			hint = stringResource(R.string.backup_password_ask),
			optional = false,
			confirmLabel = stringResource(R.string.backup_restore_action),
			onConfirm = { value -> needPassword = false; file?.let { restore(it, value) } },
			onDismiss = { needPassword = false },
		)
	}
	message?.let { (title, text) -> MessageDialog(title, text) { message = null } }
}

/** «Автокопия в папку»: переключатель; при включении сначала выбирается папка. */
@Composable
private fun AutoRow(index: Int, count: Int) {
	val context = LocalContext.current
	val manager = context.app.backup
	val scope = rememberCoroutineScope()
	var enabled by remember { mutableStateOf(manager.autoEnabled) }
	var last by remember { mutableStateOf(manager.lastAuto) }
	val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
		if (uri == null) return@rememberLauncherForActivityResult
		manager.setAutoFolder(uri)
		enabled = true
		// Первая копия сразу: незачем ждать сверки
		scope.launch {
			manager.runAutoIfDue()
			last = manager.lastAuto
		}
	}
	val status = when {
		!enabled -> stringResource(R.string.backup_auto_hint)
		last == 0L -> stringResource(R.string.backup_auto_never)
		else -> stringResource(
			R.string.backup_auto_last,
			DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).format(Instant.ofEpochMilli(last).atZone(ZoneId.systemDefault())),
		)
	}
	SegmentedListItem(
		onClick = { if (enabled) { manager.disableAuto(); enabled = false } else picker.launch(null) },
		shapes = ListItemDefaults.segmentedShapes(index, count),
		colors = rowColors(),
		leadingContent = { Icon(Icons.Filled.FolderOpen, null) },
		supportingContent = { Text(status) },
		trailingContent = {
			HapticSwitch(checked = enabled, onCheckedChange = { on -> if (on) picker.launch(null) else { manager.disableAuto(); enabled = false } })
		},
	) { Text(stringResource(R.string.backup_auto), style = MaterialTheme.typography.titleMedium) }
}
