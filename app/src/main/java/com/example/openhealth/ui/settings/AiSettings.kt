package com.example.openhealth.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.app
import com.example.openhealth.data.labs.AiConfig
import com.example.openhealth.data.labs.AiProtocol
import com.example.openhealth.data.labs.AiProvider
import com.example.openhealth.ui.common.AppTextField
import com.example.openhealth.ui.common.EditSheet
import com.example.openhealth.ui.common.SectionHeader
import com.example.openhealth.ui.common.rememberDirty
import com.example.openhealth.ui.common.rowColors

/** Раздел настроек «Распознавание бланков»: строка внешнего распознавателя, касание открывает его настройку. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal fun LazyListScope.aiSettingsItems() {
	item { SectionHeader(stringResource(R.string.ai_section)) }
	item {
		val store = LocalContext.current.app.ai
		val config by store.config.collectAsState()
		var editing by remember { mutableStateOf(false) }
		SegmentedListItem(
			onClick = { editing = true },
			shapes = ListItemDefaults.segmentedShapes(0, 1),
			colors = rowColors(),
			leadingContent = { Icon(Icons.Rounded.AutoAwesome, null) },
			supportingContent = {
				Text(config?.let { stringResource(R.string.ai_on, it.host, it.model) } ?: stringResource(R.string.ai_off))
			},
		) { Text(stringResource(R.string.ai_row), style = MaterialTheme.typography.titleMedium) }
		if (editing) AiSheet(config, onDismiss = { editing = false }) { store.save(it); editing = false }
	}
}

/**
 * Настройка распознавателя: вид сервиса (выключено, Anthropic, Gemini, OpenAI-совместимый сервер), адрес, ключ и модель. У Anthropic
 * и Gemini адрес и модель подставляются, у своего сервера — вводятся. Пустой выбор «Выключено» удаляет настройку вместе с ключом.
 */
@Composable
private fun AiSheet(initial: AiConfig?, onDismiss: () -> Unit, onSave: (AiConfig?) -> Unit) {
	var provider by rememberSaveable { mutableStateOf(initial?.kind) }
	var url by rememberSaveable { mutableStateOf(initial?.url.orEmpty()) }
	var key by rememberSaveable { mutableStateOf(initial?.key.orEmpty()) }
	var model by rememberSaveable { mutableStateOf(initial?.model.orEmpty()) }
	fun choose(next: AiProvider?) {
		if (next == provider) return
		provider = next
		// Для Anthropic и Gemini — официальный адрес и модель по умолчанию; для своего сервера поля пустые
		url = when (next) {
			AiProvider.ANTHROPIC -> AiProtocol.ANTHROPIC_URL
			AiProvider.GEMINI -> AiProtocol.GEMINI_URL
			else -> ""
		}
		model = when (next) {
			AiProvider.ANTHROPIC -> AiProtocol.ANTHROPIC_MODEL
			AiProvider.GEMINI -> AiProtocol.GEMINI_MODEL
			else -> ""
		}
		key = ""
	}
	val valid = provider == null || (url.isNotBlank() && model.isNotBlank() && (provider == AiProvider.OPENAI || key.isNotBlank()))
	EditSheet(
		title = stringResource(R.string.ai_sheet_title),
		saveLabel = stringResource(R.string.save),
		saveEnabled = valid,
		dirty = rememberDirty(provider, url, key, model),
		onDismiss = onDismiss,
		onSave = {
			onSave(provider?.let { AiConfig(it.code, AiProtocol.normalizeUrl(url), key.trim(), model.trim()) })
		},
	) {
		Column(Modifier.fillMaxWidth()) {
			Text(stringResource(R.string.ai_sheet_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
			listOf(null, AiProvider.ANTHROPIC, AiProvider.GEMINI, AiProvider.OPENAI).forEach { option ->
				Row(
					Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).clickable { choose(option) }.padding(vertical = 2.dp),
					verticalAlignment = Alignment.CenterVertically,
				) {
					RadioButton(selected = provider == option, onClick = { choose(option) })
					Text(
						stringResource(
							when (option) {
								null -> R.string.ai_provider_off
								AiProvider.ANTHROPIC -> R.string.ai_provider_anthropic
								AiProvider.GEMINI -> R.string.ai_provider_gemini
								AiProvider.OPENAI -> R.string.ai_provider_openai
							},
						),
						style = MaterialTheme.typography.bodyLarge,
					)
				}
			}
			if (provider != null) {
				if (provider != AiProvider.ANTHROPIC) {
				Text(
				stringResource(if (provider == AiProvider.GEMINI) R.string.ai_provider_gemini_hint else R.string.ai_provider_openai_hint),
						style = MaterialTheme.typography.bodySmall,
						color = MaterialTheme.colorScheme.onSurfaceVariant,
						modifier = Modifier.padding(bottom = 8.dp),
					)
				}
				AppTextField(
					value = url,
					onValueChange = { url = it },
					modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
					icon = Icons.Rounded.Link,
					label = { Text(stringResource(R.string.ai_url)) },
					singleLine = true,
					keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
				)
				AppTextField(
					value = key,
					onValueChange = { key = it },
					modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
					icon = Icons.Rounded.Key,
					label = { Text(stringResource(if (provider == AiProvider.OPENAI) R.string.ai_key_optional else R.string.ai_key)) },
					singleLine = true,
					visualTransformation = PasswordVisualTransformation(),
					keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
				)
				AppTextField(
					value = model,
					onValueChange = { model = it },
					modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
					icon = Icons.Rounded.Memory,
					label = { Text(stringResource(R.string.ai_model)) },
					singleLine = true,
				)
				Text(
					stringResource(R.string.ai_privacy),
					style = MaterialTheme.typography.bodySmall,
					color = MaterialTheme.colorScheme.onSurfaceVariant,
					modifier = Modifier.padding(top = 12.dp),
				)
			}
		}
	}
}
