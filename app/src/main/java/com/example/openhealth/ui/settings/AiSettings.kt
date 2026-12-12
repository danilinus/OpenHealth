package com.example.openhealth.ui.settings

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.runtime.rememberCoroutineScope
import com.example.openhealth.data.labs.AiException
import com.example.openhealth.data.labs.AiRecognizer
import kotlinx.coroutines.launch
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

/** Готовый адрес OpenAI-совместимого сервиса; у домашних серверов адрес компьютера вписывает пользователь. */
private data class OpenAiPreset(val name: String, val url: String, val model: String = "")

private val OPENAI_PRESETS = listOf(
	OpenAiPreset("Groq", "https://api.groq.com/openai/v1", "meta-llama/llama-4-scout-17b-16e-instruct"),
	OpenAiPreset("OpenRouter", "https://openrouter.ai/api/v1"),
	OpenAiPreset("Ollama", "http://:11434/v1"),
	OpenAiPreset("LM Studio", "http://:1234/v1"),
)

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
	val context = LocalContext.current
	val scope = rememberCoroutineScope()
	var loadingModels by remember { mutableStateOf(false) }
	var models by remember { mutableStateOf(emptyList<String>()) }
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
				if (provider == AiProvider.OPENAI) {
					// Готовые адреса: облачные сервисы и домашние серверы (адрес компьютера вписывает пользователь)
					Row(
						Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 4.dp),
						horizontalArrangement = Arrangement.spacedBy(8.dp),
					) {
						OPENAI_PRESETS.forEach { preset ->
							FilterChip(
								selected = url == preset.url,
								onClick = { url = preset.url; model = preset.model },
								label = { Text(preset.name) },
							)
						}
					}
				}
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
				Box(Modifier.fillMaxWidth().padding(top = 8.dp)) {
					AppTextField(
						value = model,
						onValueChange = { model = it },
						modifier = Modifier.fillMaxWidth(),
						icon = Icons.Rounded.Memory,
						label = { Text(stringResource(R.string.ai_model)) },
						singleLine = true,
						trailingIcon = {
							if (loadingModels) {
								CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
							} else {
								IconButton(
									enabled = url.isNotBlank() && (provider == AiProvider.OPENAI || key.isNotBlank()),
									onClick = {
										val config = AiConfig(provider!!.code, AiProtocol.normalizeUrl(url), key.trim(), model.trim())
										loadingModels = true
										scope.launch {
											try {
												models = AiRecognizer.models(config)
											} catch (e: AiException) {
												Toast.makeText(context, listOfNotNull(context.getString(e.messageRes), e.detail).joinToString(": "), Toast.LENGTH_LONG).show()
											} finally {
												loadingModels = false
											}
										}
									},
								) { Icon(Icons.Rounded.ExpandMore, stringResource(R.string.ai_models_load)) }
							}
						},
					)
					DropdownMenu(expanded = models.isNotEmpty(), onDismissRequest = { models = emptyList() }, modifier = Modifier.heightIn(max = 360.dp)) {
						models.forEach { id ->
							DropdownMenuItem(text = { Text(id) }, onClick = { model = id; models = emptyList() })
						}
					}
				}
				// Проверка подключения: список моделей сервиса — бесплатно и без данных анализов; видно, принят ли ключ
				// и есть ли у сервиса выбранная модель. Результат сбрасывается при любой правке полей
				var checking by remember { mutableStateOf(false) }
				var check by remember(provider, url, key, model) { mutableStateOf<Pair<Boolean, String>?>(null) }
				Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
					OutlinedButton(
						enabled = valid && !checking,
						onClick = {
							val config = AiConfig(provider!!.code, AiProtocol.normalizeUrl(url), key.trim(), model.trim())
							checking = true
							scope.launch {
								check = try {
									val found = AiRecognizer.models(config)
									if (found.any { it.equals(config.model, ignoreCase = true) }) {
										true to context.getString(R.string.ai_check_ok, config.model)
									} else {
										false to context.getString(R.string.ai_check_no_model, config.model)
									}
								} catch (e: AiException) {
									false to listOfNotNull(context.getString(e.messageRes), e.detail).joinToString(": ")
								} finally {
									checking = false
								}
							}
						},
					) {
						if (checking) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
						else Icon(Icons.Rounded.NetworkCheck, null, Modifier.size(18.dp))
						Spacer(Modifier.width(8.dp))
						Text(stringResource(R.string.ai_check))
					}
				}
				check?.let { (ok, message) ->
					Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.Top) {
						Icon(
							if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
							null,
							tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
							modifier = Modifier.size(20.dp),
						)
						Spacer(Modifier.width(8.dp))
						Text(message, style = MaterialTheme.typography.bodyMedium, color = if (ok) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error)
					}
				}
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
