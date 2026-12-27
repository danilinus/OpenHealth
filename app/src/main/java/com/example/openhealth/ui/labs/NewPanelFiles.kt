@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.labs

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.ui.common.FitText
import com.example.openhealth.domain.LabFile
import com.example.openhealth.ui.common.FormSection
import com.example.openhealth.ui.common.TooltipIconButton
import java.io.File
import kotlinx.coroutines.launch

/** Как распознать бланк нового набора после сохранения: не нужно, на телефоне (PDF с текстом) или внешним сервисом. */
internal enum class RecognizeMode(val code: String) {
	NONE(""),
	LOCAL("local"),
	AI("ai");

	companion object {
		fun of(code: String?): RecognizeMode = entries.firstOrNull { it.code == code } ?: NONE
	}
}

/** Состояние распознавания файлов нового набора: идёт, найдено N значений или сообщение, почему ничего. */
internal sealed interface NewPanelRecognition {
	data object Running : NewPanelRecognition

	data class Found(val count: Int) : NewPanelRecognition

	data class Nothing(val message: Int) : NewPanelRecognition
}

/**
 * Файлы бланка в форме нового набора: прикрепить (картинки и PDF) или снять фото. Файлы сразу копируются в приложение
 * под id набора и сохраняются вместе с ним; PDF распознаётся сразу — [onRecognized] получает отчёт (дата и лаборатория
 * подставляются в форму), а значения проверяются после сохранения на экране набора.
 */
@Composable
internal fun NewPanelFiles(
	panelId: String,
	files: List<LabFile>,
	photoName: String,
	recognition: NewPanelRecognition?,
	/** Выбранный способ распознавания и хост внешнего распознавателя (`null` — не подключён, выбора нет). */
	mode: RecognizeMode,
	aiHost: String?,
	onMode: (RecognizeMode) -> Unit,
	onAdd: (List<LabFile>) -> Unit,
	onRemove: (LabFile) -> Unit,
	/** Файлы, которые уже прикреплены к другим наборам: id файла → название набора. */
	copies: Map<String, String> = emptyMap(),
) {
	val context = LocalContext.current
	val scope = rememberCoroutineScope()
	val attach = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
		scope.launch { onAdd(uris.mapNotNull { runCatching { LabFiles.import(context, panelId, it) }.getOrNull() }) }
	}
	var photoPath by rememberSaveable { mutableStateOf<String?>(null) }
	val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
		val file = photoPath?.let(::File) ?: return@rememberLauncherForActivityResult
		photoPath = null
		if (taken && file.length() > 0) onAdd(listOf(LabFiles.fromPhoto(panelId, file, photoName))) else file.delete()
	}
	FormSection(stringResource(R.string.lab_new_files)) {
		Text(
			stringResource(R.string.lab_new_files_hint),
			style = MaterialTheme.typography.bodyMedium,
			color = MaterialTheme.colorScheme.onSurfaceVariant,
		)
		files.forEach { file ->
			// Касание открывает файл в приложении для просмотра
			Surface(
				onClick = { LabFiles.open(context, file) },
				shape = MaterialTheme.shapes.large,
				color = MaterialTheme.colorScheme.surfaceContainerHigh,
				modifier = Modifier.fillMaxWidth(),
			) {
				Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
					Icon(
						if (LabFiles.isPdf(file.mime)) Icons.Rounded.PictureAsPdf else Icons.Rounded.Image,
						contentDescription = null,
						tint = MaterialTheme.colorScheme.onSurfaceVariant,
					)
					Spacer(Modifier.width(16.dp))
					androidx.compose.foundation.layout.Column(Modifier.weight(1f).padding(vertical = 12.dp)) {
						Text(file.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
						copies[file.id]?.let {
							Text(
								stringResource(R.string.lab_file_copy_short, it),
								style = MaterialTheme.typography.bodySmall,
								color = MaterialTheme.colorScheme.error,
							)
						}
					}
					TooltipIconButton(stringResource(R.string.lab_file_remove), Icons.Rounded.Close, { onRemove(file) })
				}
			}
		}
		// Способ распознавания: выбор есть, когда подключён внешний распознаватель
		if (files.isNotEmpty() && aiHost != null) {
			com.example.openhealth.ui.common.ConnectedChoice(
				options = listOf(
					RecognizeMode.LOCAL to stringResource(R.string.lab_new_recognize_local),
					RecognizeMode.AI to stringResource(R.string.lab_new_recognize_ai),
				),
				selected = mode,
				onSelect = onMode,
				modifier = Modifier.fillMaxWidth(),
				icons = listOf(Icons.Rounded.DocumentScanner, Icons.Rounded.AutoAwesome),
			)
		}
		if (mode == RecognizeMode.AI && aiHost != null) {
			Text(
				stringResource(R.string.lab_new_recognize_ai_hint, aiHost),
				style = MaterialTheme.typography.bodyMedium,
				color = MaterialTheme.colorScheme.onSurfaceVariant,
			)
		} else when (recognition) {
			null -> Unit
			NewPanelRecognition.Running -> Row(verticalAlignment = Alignment.CenterVertically) {
				CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
				Spacer(Modifier.width(12.dp))
				Text(stringResource(R.string.lab_recognize_running), style = MaterialTheme.typography.bodyMedium)
			}
			is NewPanelRecognition.Found -> Text(
				pluralStringResource(R.plurals.lab_new_recognized, recognition.count, recognition.count),
				style = MaterialTheme.typography.bodyMedium,
				color = MaterialTheme.colorScheme.primary,
			)
			is NewPanelRecognition.Nothing -> Text(
				stringResource(recognition.message),
				style = MaterialTheme.typography.bodyMedium,
				color = MaterialTheme.colorScheme.onSurfaceVariant,
			)
		}
		Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
			FilledTonalButton(
				onClick = { attach.launch(arrayOf("image/*", "application/pdf")) },
				shapes = ButtonDefaults.shapes(),
				modifier = Modifier.weight(1f),
			) {
				Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
				Spacer(Modifier.width(8.dp))
				FitText(stringResource(R.string.lab_file_attach))
			}
			OutlinedButton(
				onClick = {
					val (file, uri) = LabFiles.newPhoto(context)
					photoPath = file.absolutePath
					camera.launch(uri)
				},
				shapes = ButtonDefaults.shapes(),
				modifier = Modifier.weight(1f),
			) {
				Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
				Spacer(Modifier.width(8.dp))
				FitText(stringResource(R.string.lab_file_photo))
			}
		}
	}
}
