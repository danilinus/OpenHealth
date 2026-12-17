@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.example.openhealth.ui.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.openhealth.R

/**
 * Выбор картинки: своя из галереи ([onGallery]) или одна из уже добавленных в приложение ([existing] — пути файлов; пусто —
 * раздела нет). Выбранный файл отдаётся в [onPick], копию с новым именем делает вызывающий: так у каждой сущности свой файл
 * и удаление картинки у одной не ломает другую.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ImageChoiceDialog(
	existing: List<String>,
	onGallery: () -> Unit,
	onPick: (String) -> Unit,
	onDismiss: () -> Unit,
	/**
	 * Названия лабораторий у картинок (путь → названия); не `null` — под каждой картинкой подпись с ними, касание
	 * подписи открывает правку списка ([onLabels]). Нужно для картинок наборов анализов.
	 */
	labels: Map<String, List<String>>? = null,
	onLabels: (path: String, names: List<String>) -> Unit = { _, _ -> },
) {
	var editingLabels by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
	AlertDialog(
		onDismissRequest = onDismiss,
		title = { Text(stringResource(R.string.image_choice_title)) },
		text = {
			Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
				Button(
					onClick = onGallery,
					shapes = ButtonDefaults.shapes(),
					modifier = Modifier.fillMaxWidth(),
				) {
					Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
					Text(stringResource(R.string.image_choice_gallery), modifier = Modifier.padding(start = ButtonDefaults.IconSpacing))
				}
				if (existing.isNotEmpty()) {
					Text(stringResource(R.string.image_choice_existing), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
					FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
						existing.forEach { path ->
							Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.then(if (labels != null) Modifier.width(88.dp) else Modifier)) {
								LocalImage(
									path,
									64.dp,
									Modifier.clip(androidx.compose.foundation.shape.CircleShape).clickable(onClickLabel = stringResource(R.string.image_choice_use)) { onPick(path) },
								) {}
								if (labels != null) {
									val names = labels[path].orEmpty()
									Text(
										names.joinToString(", ").ifEmpty { stringResource(R.string.image_labs_add) },
										style = MaterialTheme.typography.labelSmall,
										color = if (names.isEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
										textAlign = androidx.compose.ui.text.style.TextAlign.Center,
										maxLines = 2,
										overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
										modifier = Modifier.padding(top = 4.dp).clip(MaterialTheme.shapes.small)
											.clickable(onClickLabel = stringResource(R.string.image_labs_title)) { editingLabels = path }
											.padding(horizontal = 4.dp, vertical = 2.dp),
									)
								}
							}
						}
					}
				}
			}
		},
		confirmButton = {},
		dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
	)
	editingLabels?.let { path ->
		var text by androidx.compose.runtime.remember(path) { androidx.compose.runtime.mutableStateOf(labels?.get(path).orEmpty().joinToString(", ")) }
		AlertDialog(
			onDismissRequest = { editingLabels = null },
			icon = { LocalImage(path, 56.dp, Modifier.clip(androidx.compose.foundation.shape.CircleShape)) {} },
			title = { Text(stringResource(R.string.image_labs_title)) },
			text = {
				Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
					Text(stringResource(R.string.image_labs_text), style = MaterialTheme.typography.bodyMedium)
					AppTextField(
						value = text,
						onValueChange = { text = it },
						minLines = 2,
						label = { Text(stringResource(R.string.image_labs_field)) },
						modifier = Modifier.fillMaxWidth(),
					)
				}
			},
			confirmButton = {
				TextButton(onClick = {
					onLabels(path, com.example.openhealth.domain.LabImages.parseNames(text))
					editingLabels = null
				}) { Text(stringResource(R.string.save)) }
			},
			dismissButton = { TextButton(onClick = { editingLabels = null }) { Text(stringResource(R.string.cancel)) } },
		)
	}
}
