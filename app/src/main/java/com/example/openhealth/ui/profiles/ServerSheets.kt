@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.profiles

import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Link
import com.example.openhealth.ui.common.AppTextField
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.RadioButton
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.openhealth.ui.common.DiscardGuardSheet
import com.example.openhealth.ui.common.LocalSheetClose
import com.example.openhealth.R
import com.example.openhealth.app
import com.example.openhealth.data.sync.RemoteProfile
import com.example.openhealth.data.sync.SyncException
import com.example.openhealth.domain.Profile
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

private fun message(e: Exception) = (e as? SyncException)?.message ?: e.message ?: "Ошибка"

/** Подключение профиля к серверу (адрес и токен), обмен «сейчас» и отключение. */
@Composable
fun ServerSheet(profile: Profile, onDismiss: () -> Unit) {
	val sync = LocalContext.current.app.sync
	val scope = rememberCoroutineScope()
	val config = sync.configs.collectAsState().value[profile.id]
	val status = sync.status.collectAsState().value[profile.id]
	var url by rememberSaveable { mutableStateOf("") }
	var token by rememberSaveable { mutableStateOf("") }
	var busy by remember { mutableStateOf(false) }
	var error by remember { mutableStateOf<String?>(null) }

	DiscardGuardSheet(dirty = (url.isNotBlank() || token.isNotBlank()) && !busy, onDismiss = onDismiss) {
		Column(
			Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 24.dp),
			verticalArrangement = Arrangement.spacedBy(12.dp),
		) {
			Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
				Icon(Icons.Default.Cloud, null, tint = MaterialTheme.colorScheme.primary)
				Text(stringResource(R.string.server_title), style = MaterialTheme.typography.headlineSmall)
			}
			if (config != null) {
				Text(config.url, style = MaterialTheme.typography.bodyLarge)
				Text(
					syncStatusText(status?.running == true, status?.lastOk),
					style = MaterialTheme.typography.bodyMedium,
					color = MaterialTheme.colorScheme.onSurfaceVariant,
				)
				status?.error?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) }
				Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
					val close = LocalSheetClose.current
					OutlinedButton(
						shapes = ButtonDefaults.shapes(),
						onClick = { close { sync.unlink(profile.id); onDismiss() } },
						modifier = Modifier.weight(1f),
					) { Text(stringResource(R.string.server_disconnect), maxLines = 1, softWrap = false) }
					Button(
						shapes = ButtonDefaults.shapes(),
						onClick = { scope.launch { sync.syncNow(profile.id) } },
						enabled = status?.running != true,
						modifier = Modifier.weight(1f),
					) {
						Icon(Icons.Default.Sync, null, Modifier.padding(end = 8.dp).size(18.dp))
						Text(stringResource(R.string.server_sync_now), maxLines = 1, softWrap = false)
					}
				}
			} else {
				ServerFields(url, token, { url = it }, { token = it })
				error?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) }
				Button(
					shapes = ButtonDefaults.shapes(),
					enabled = url.isNotBlank() && !busy,
					onClick = {
						busy = true; error = null
						scope.launch {
							try {
								sync.link(profile.id, url, token)
							} catch (e: Exception) {
								error = message(e)
							}
							busy = false
						}
					},
					modifier = Modifier.fillMaxWidth(),
				) { Text(stringResource(R.string.server_connect)) }
			}
			CatalogRegionChoice()
		}
	}
}

/**
 * Регион справочника норм (общая настройка приложения): у лабораторий разных стран нормы и наборы анализов отличаются.
 * Справочник обновляется с сервера, поэтому выбор — рядом с подключением; без регионов в справочнике не показывается.
 */
@Composable
private fun CatalogRegionChoice() {
	val app = LocalContext.current.app
	val scope = rememberCoroutineScope()
	val catalog by app.catalog.catalog.collectAsState()
	LaunchedEffect(Unit) { app.catalog.load() }
	val settings by app.settings.settings.collectAsState(initial = com.example.openhealth.data.AppSettings())
	if (catalog.regions.isEmpty()) return
	val language = stringResource(R.string.catalog_language)
	Text(stringResource(R.string.catalog_region), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp))
	Text(stringResource(R.string.catalog_region_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
	val options = listOf<String?>(null) + catalog.regions.keys
	options.forEach { code ->
		Row(
			Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).clickable { scope.launch { app.settings.setCatalogRegion(code) } }.padding(vertical = 4.dp),
			verticalAlignment = Alignment.CenterVertically,
		) {
			RadioButton(selected = settings.catalogRegion == code, onClick = { scope.launch { app.settings.setCatalogRegion(code) } })
			Text(code?.let { catalog.regionName(it, language) } ?: stringResource(R.string.catalog_region_common), style = MaterialTheme.typography.bodyLarge)
		}
	}
}

/** Добавление на устройство профиля, который уже есть на сервере. */
@Composable
fun AttachSheet(existingIds: Set<String>, onDismiss: () -> Unit, onAttached: (String) -> Unit) {
	val sync = LocalContext.current.app.sync
	val scope = rememberCoroutineScope()
	var url by rememberSaveable { mutableStateOf("") }
	var token by rememberSaveable { mutableStateOf("") }
	var busy by remember { mutableStateOf(false) }
	var error by remember { mutableStateOf<String?>(null) }
	var found by remember { mutableStateOf<List<RemoteProfile>?>(null) }

	DiscardGuardSheet(dirty = (url.isNotBlank() || token.isNotBlank()) && !busy, onDismiss = onDismiss) {
		Column(
			Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 24.dp),
			verticalArrangement = Arrangement.spacedBy(12.dp),
		) {
			Text(stringResource(R.string.server_attach), style = MaterialTheme.typography.headlineSmall)
			ServerFields(url, token, { url = it; found = null }, { token = it; found = null })
			error?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) }
			val list = found
			if (list == null) {
				Button(
					shapes = ButtonDefaults.shapes(),
					enabled = url.isNotBlank() && !busy,
					onClick = {
						busy = true; error = null
						scope.launch {
							try {
								found = sync.remoteProfiles(url, token).filter { it.id !in existingIds }
							} catch (e: Exception) {
								error = message(e)
							}
							busy = false
						}
					},
					modifier = Modifier.fillMaxWidth(),
				) { Text(stringResource(R.string.server_attach_find)) }
			} else if (list.isEmpty()) {
				Text(stringResource(R.string.server_attach_none), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
			} else {
				list.forEach { remote ->
					FilledTonalButton(
						shapes = ButtonDefaults.shapes(),
						enabled = !busy,
						onClick = {
							busy = true; error = null
							scope.launch {
								try {
									onAttached(sync.attach(remote, url, token))
								} catch (e: Exception) {
									error = message(e)
									busy = false
								}
							}
						},
						modifier = Modifier.fillMaxWidth(),
					) { Text(remote.name) }
				}
			}
		}
	}
}

@Composable
private fun ServerFields(url: String, token: String, onUrl: (String) -> Unit, onToken: (String) -> Unit) {
	AppTextField(
		url, onUrl, singleLine = true, icon = Icons.Rounded.Link, label = { Text(stringResource(R.string.server_url)) },
		placeholder = { Text("https://example.com") }, modifier = Modifier.fillMaxWidth(),
	)
	if (url.isNotBlank() && url.trim().startsWith("http://")) {
		Text(stringResource(R.string.server_http_warning), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
	}
	AppTextField(
		token, onToken, singleLine = true, icon = Icons.Rounded.Key, label = { Text(stringResource(R.string.server_token)) },
		visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(),
	)
}

/** «Синхронизировано 12:03» / «Идёт обмен…» / «Ещё не синхронизировано». */
@Composable
fun syncStatusText(running: Boolean, lastOk: Long?): String = when {
	running -> stringResource(R.string.server_status_running)
	lastOk != null -> stringResource(R.string.server_status_ok, DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(lastOk)))
	else -> stringResource(R.string.server_status_never)
}
