@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.labs

import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.AutoAwesome
import android.net.Uri
import android.text.format.Formatter
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.app
import com.example.openhealth.domain.LabFile
import com.example.openhealth.domain.LabStats
import com.example.openhealth.domain.ProfileKind
import com.example.openhealth.domain.ReferenceBook
import com.example.openhealth.domain.Sex
import com.example.openhealth.ui.common.ActionIcons
import com.example.openhealth.ui.common.ActionMenu
import com.example.openhealth.ui.common.BackButton
import com.example.openhealth.ui.common.ConfirmDialog
import com.example.openhealth.ui.common.ContentWidth
import com.example.openhealth.ui.common.LoadingPane
import com.example.openhealth.ui.common.MenuAction
import com.example.openhealth.ui.common.SectionHeader
import com.example.openhealth.ui.common.TooltipIconButton
import com.example.openhealth.ui.common.formatFullDate
import com.example.openhealth.ui.common.listPadding
import com.example.openhealth.ui.common.rememberHaptics
import com.example.openhealth.ui.common.rowColors
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Набор анализов целиком: картинка, дата, лаборатория, заметка, все значения и прикреплённые файлы (фото бланков, PDF).
 * Файлы копируются в память приложения и хранятся вместе с набором, пока пользователь их не удалит.
 * Кнопка графика у значения открывает окно показателя поверх набора; [onOpenPanel] — перейти из его истории в другой набор.
 */
@Composable
fun LabPanelScreen(
	profileId: String,
	panelId: String,
	onBack: () -> Unit,
	/** Другой набор из истории показателя: набор и ключ показателя (к его значению экран прокрутится). */
	onOpenPanel: (String, String) -> Unit,
	recognizeOnOpen: String = "",
	/** Ключ показателя ([LabStats.key]): список прокручивается к его значению, оно ненадолго подсвечивается. */
	focusKey: String = "",
) {
	val context = LocalContext.current
	val app = context.app
	val scope = rememberCoroutineScope()
	val repository = remember(profileId) { app.registry.repository(profileId) }
	val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

	val panelsFlow = remember(repository) { repository.observeLabPanels() }
	val valuesFlow = remember(repository) { repository.observeLabValues() }
	val filesFlow = remember(repository) { repository.observeLabFiles() }
	val referencesFlow = remember(repository) { repository.observeReferences() }
	val profileFlow = remember(profileId) { app.registry.profile(profileId) }
	val panels by panelsFlow.collectAsState(initial = null)
	val allValues by valuesFlow.collectAsState(initial = emptyList())
	val allFiles by filesFlow.collectAsState(initial = emptyList())
	val book by referencesFlow.collectAsState(initial = ReferenceBook())
	val profile by profileFlow.collectAsState(initial = null)
	val catalog by app.catalog.catalog.collectAsState()
	LaunchedEffect(Unit) { app.catalog.load() }
	val norms = remember(book, catalog) { LabNorms(book, catalog) }

	val panel = panels?.firstOrNull { it.id == panelId }
	val listState = androidx.compose.foundation.lazy.rememberLazyListState()
	var focusHandled by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
	var highlightedId by remember { mutableStateOf<String?>(null) }
	val values = remember(allValues, panelId) { allValues.filter { it.panelId == panelId }.sortedBy { it.parameterName.lowercase() } }
	val files = remember(allFiles, panelId) { allFiles.filter { it.panelId == panelId } }
	// Показатели профиля — для окна с графиком по кнопке у значения
	val parameters = remember(panels, allValues, norms) { panels?.let { labParameters(it, allValues, norms) }.orEmpty() }
	val panelsById = remember(panels) { panels.orEmpty().associateBy { it.id } }
	var trendKey by remember { mutableStateOf<String?>(null) }
	// Набор удалили (здесь или на другом устройстве) — экран закрывается
	LaunchedEffect(panels, panel) { if (panels != null && panel == null) onBack() }

	val forms = rememberLabFormsState()
	var menu by remember { mutableStateOf(false) }
	var deletePanel by remember { mutableStateOf(false) }
	var deleteValue by remember { mutableStateOf<com.example.openhealth.domain.LabValue?>(null) }
	var deleteFile by remember { mutableStateOf<LabFile?>(null) }

	// Распознавание PDF на устройстве: найденное показывается на проверку, в набор попадает только после «Добавить»
	var recognition by remember { mutableStateOf<Recognition.Found?>(null) }
	var recognizing by remember { mutableStateOf(false) }
	var aiConfirm by remember { mutableStateOf<List<LabFile>?>(null) }
	// Картинки на телефоне читает OCR: его языковые модели скачиваются один раз, после согласия
	var ocrConfirm by remember { mutableStateOf<List<LabFile>?>(null) }
	fun runRecognition(targets: List<LabFile>) {
		if (recognizing) return
		if (targets.any { LabFiles.isImage(it.mime) } && !com.example.openhealth.data.labs.OcrReader.ready(context)) {
			ocrConfirm = targets
			return
		}
		recognizing = true
		scope.launch {
			val result = recognize(context, targets, catalog, profile?.takeIf { it.kind == ProfileKind.HUMAN }?.sex ?: Sex.UNSPECIFIED)
			recognizing = false
			when (result) {
				is Recognition.Found -> recognition = result
				// На телефоне не вышло (скан, фото) — если подключён внешний распознаватель, сразу предложить его
				is Recognition.Nothing -> if (context.app.ai.config.value != null) {
					aiConfirm = targets.filter { LabFiles.isPdf(it.mime) || LabFiles.isImage(it.mime) }.ifEmpty { null }
				} else {
					android.widget.Toast.makeText(context, result.text(context), android.widget.Toast.LENGTH_LONG).show()
				}
			}
		}
	}
	// Внешний распознаватель (ИИ по ключу пользователя или свой сервер): только если подключён и только после подтверждения
	val aiConfig by context.app.ai.config.collectAsState()
	fun runAi(targets: List<LabFile>) {
		val config = aiConfig ?: return
		if (recognizing) return
		recognizing = true
		scope.launch {
			val result = recognizeWithAi(context, config, targets, catalog, profile?.takeIf { it.kind == ProfileKind.HUMAN }?.sex ?: Sex.UNSPECIFIED)
			recognizing = false
			when (result) {
				is Recognition.Found -> recognition = result
				is Recognition.Nothing -> android.widget.Toast.makeText(context, result.text(context), android.widget.Toast.LENGTH_LONG).show()
			}
		}
	}

	// Прикрепление: документы (картинки и PDF) — сразу несколько; снимок камерой — в заранее созданный файл.
	// Прикреплённые PDF сразу распознаются
	// Новый набор, созданный с бланком: как только его файлы загружены, распознаём (один раз) — PDF на телефоне или,
	// если выбран ИИ, спрашиваем подтверждение отправки
	val openMode = RecognizeMode.of(recognizeOnOpen)
	var autoRecognized by rememberSaveable { mutableStateOf(openMode == RecognizeMode.NONE) }
	LaunchedEffect(files) {
		if (autoRecognized) return@LaunchedEffect
		when (openMode) {
			RecognizeMode.AI -> files.filter { LabFiles.isPdf(it.mime) || LabFiles.isImage(it.mime) }.takeIf { it.isNotEmpty() }?.let {
				autoRecognized = true
				aiConfirm = it
			}
			else -> files.filter { LabFiles.isReadable(it.mime) }.takeIf { it.isNotEmpty() }?.let {
				autoRecognized = true
				runRecognition(it)
			}
		}
	}
	val attach = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
		scope.launch {
			val added = uris.mapNotNull { uri ->
				runCatching { LabFiles.import(context, panelId, uri) }.getOrNull()?.also { repository.saveLabFile(it) }
			}
			// Тот же бланк уже прикреплён — предупреждаем, где он (файл всё равно прикреплён: может, так и задумано)
			val copy = added.firstNotNullOfOrNull { f -> LabFiles.copiesOf(f, allFiles).firstOrNull()?.let { f to it } }
			if (copy != null) {
				val (file, other) = copy
				val label = LabFiles.panelLabel(panels?.firstOrNull { it.id == other.panelId }) { formatFullDate(it) }
				android.widget.Toast.makeText(context, context.getString(R.string.lab_file_copy, file.name, label), android.widget.Toast.LENGTH_LONG).show()
			}
			added.filter { LabFiles.isReadable(it.mime) }.takeIf { it.isNotEmpty() }?.let { runRecognition(it) }
		}
	}
	var photoPath by rememberSaveable { mutableStateOf<String?>(null) }
	val photoName = stringResource(R.string.lab_file_photo_name, panel?.let { formatFullDate(it.date) }.orEmpty())
	val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
		val file = photoPath?.let(::File)
		photoPath = null
		if (file == null) return@rememberLauncherForActivityResult
		if (taken && file.length() > 0) {
			val photo = LabFiles.fromPhoto(panelId, file, photoName)
			scope.launch { repository.saveLabFile(photo) }
			runRecognition(listOf(photo))
		} else {
			file.delete()
		}
	}

	Scaffold(
		modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
		topBar = {
			LargeFlexibleTopAppBar(
				title = {
					Text(panel?.let { it.name.ifBlank { formatFullDate(it.date) } }.orEmpty(), maxLines = 2, overflow = TextOverflow.Ellipsis)
				},
				subtitle = {
					// У безымянного набора дата уже в заголовке
					val parts = listOfNotNull(
						panel?.takeIf { it.name.isNotBlank() }?.let { formatFullDate(it.date) },
						panel?.laboratory?.takeIf { it.isNotBlank() },
					)
					if (parts.isNotEmpty()) Text(parts.joinToString(" · "), maxLines = 1, overflow = TextOverflow.Ellipsis)
				},
				navigationIcon = { BackButton(onBack) },
				actions = {
					if (panel != null) {
						TooltipIconButton(stringResource(R.string.labs_edit_panel), ActionIcons.edit, { forms.panel = PanelEdit(panel) })
						Box {
							TooltipIconButton(stringResource(R.string.actions), ActionIcons.more, { menu = true })
							ActionMenu(
								expanded = menu,
								onDismiss = { menu = false },
								groups = listOf(
									listOf(MenuAction(stringResource(R.string.labs_add_value), ActionIcons.add) { forms.value = ValueEdit(panelId, null) }),
									listOf(MenuAction(stringResource(R.string.labs_delete_panel), ActionIcons.delete, destructive = true) { deletePanel = true }),
								),
							)
						}
					}
				},
				scrollBehavior = scrollBehavior,
			)
		},
		containerColor = MaterialTheme.colorScheme.background,
	) { padding ->
		if (panel == null) {
			LoadingPane(padding)
			return@Scaffold
		}
		val outside = values.count { it.outside(norms) }
		// Переход из истории показателя: прокрутка к его значению и подсветка на пару секунд, один раз
		LaunchedEffect(focusKey, values.isNotEmpty(), catalog != null) {
			if (focusKey.isEmpty() || focusHandled || values.isEmpty()) return@LaunchedEffect
			val at = values.indexOfFirst { LabStats.key(it.parameterName, catalog) == focusKey }
			if (at < 0) {
				// Справочник ещё грузится — ключ мог не совпасть; дождёмся его
				if (catalog == null) return@LaunchedEffect
				focusHandled = true
				return@LaunchedEffect
			}
			focusHandled = true
			// Перед значениями — шапка и заголовок раздела; значение ставим не к самому краю, а чуть ниже
			listState.animateScrollToItem(2 + at, scrollOffset = -listState.layoutInfo.viewportSize.height / 4)
			highlightedId = values[at].id
			kotlinx.coroutines.delay(1800)
			highlightedId = null
		}
		ContentWidth {
			LazyColumn(
				Modifier.fillMaxSize(),
				state = listState,
				contentPadding = listPadding(padding, bottomExtra = 24.dp),
				verticalArrangement = Arrangement.spacedBy(6.dp),
			) {
				item(key = "header") {
					PanelHeader(panel.imagePath, values.size, outside, files.size, panel.note)
				}
				item(key = "values-title") { SectionHeader(stringResource(R.string.lab_panel_values)) }
				if (values.isEmpty()) {
					item(key = "values-empty") {
						Text(
							stringResource(R.string.labs_no_values),
							style = MaterialTheme.typography.bodyMedium,
							color = MaterialTheme.colorScheme.onSurfaceVariant,
							modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
						)
					}
				}
				itemsIndexed(values, key = { _, v -> "v-" + v.id }) { _, value ->
					ValueRow(
						value = value,
						zones = value.zones(norms),
						words = value.words(norms),
						onEdit = { forms.value = ValueEdit(panelId, value) },
						onDelete = { deleteValue = value },
						onTrend = { trendKey = LabStats.key(value.parameterName, catalog) }.takeIf {
							parameters.any { it.key == LabStats.key(value.parameterName, catalog) }
						},
						modifier = Modifier.animateItem(),
						highlighted = value.id == highlightedId,
					)
				}
				item(key = "values-add") {
					TextButton(onClick = { forms.value = ValueEdit(panelId, null) }, shapes = ButtonDefaults.shapes()) {
						Icon(ActionIcons.add, contentDescription = null, modifier = Modifier.size(18.dp))
						Spacer(Modifier.width(8.dp))
						Text(stringResource(R.string.labs_add_value), maxLines = 1, softWrap = false)
					}
				}
				item(key = "files-title") { SectionHeader(stringResource(R.string.lab_panel_files)) }
				if (files.isEmpty()) {
					item(key = "files-empty") {
						Text(
							stringResource(R.string.lab_files_empty),
							style = MaterialTheme.typography.bodyMedium,
							color = MaterialTheme.colorScheme.onSurfaceVariant,
							modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
						)
					}
				}
				itemsIndexed(files, key = { _, f -> "f-" + f.id }) { index, file ->
					FileRow(
						file = file,
						index = index,
						count = files.size,
						onOpen = { LabFiles.open(context, file) },
						onShare = { LabFiles.share(context, file) },
						onDelete = { deleteFile = file },
						onRecognize = if (LabFiles.isReadable(file.mime)) { { runRecognition(listOf(file)) } } else null,
						onRecognizeAi = if (aiConfig != null && (LabFiles.isPdf(file.mime) || LabFiles.isImage(file.mime))) { { aiConfirm = listOf(file) } } else null,
						modifier = Modifier.animateItem(),
					)
				}
				val hasPdf = files.any { LabFiles.isReadable(it.mime) }
				val aiTargets = files.filter { LabFiles.isPdf(it.mime) || LabFiles.isImage(it.mime) }
				if (recognizing || hasPdf || (aiConfig != null && aiTargets.isNotEmpty())) {
					item(key = "files-recognize") {
						Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
							if (hasPdf || recognizing) TextButton(onClick = { runRecognition(files) }, enabled = !recognizing, shapes = ButtonDefaults.shapes()) {
								Icon(Icons.Rounded.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
								Spacer(Modifier.width(8.dp))
								Text(stringResource(if (recognizing) R.string.lab_recognize_running else R.string.lab_recognize_action))
							}
							if (aiConfig != null && aiTargets.isNotEmpty() && !recognizing) TextButton(onClick = { aiConfirm = aiTargets }, shapes = ButtonDefaults.shapes()) {
								Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
								Spacer(Modifier.width(8.dp))
								Text(stringResource(R.string.ai_action))
							}
							if (recognizing) androidx.compose.material3.CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
						}
					}
				}
				item(key = "files-add") {
					FlowRow(
						Modifier.fillMaxWidth().padding(top = 8.dp),
						horizontalArrangement = Arrangement.spacedBy(8.dp),
						verticalArrangement = Arrangement.spacedBy(8.dp),
					) {
						FilledTonalButton(onClick = { attach.launch(arrayOf("image/*", "application/pdf")) }, shapes = ButtonDefaults.shapes()) {
							Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
							Spacer(Modifier.width(ButtonDefaults.IconSpacing))
							Text(stringResource(R.string.lab_file_attach))
						}
						OutlinedButton(
							onClick = {
								val (file, uri) = LabFiles.newPhoto(context)
								photoPath = file.absolutePath
								runCatching { camera.launch(uri) }.onFailure { file.delete(); photoPath = null }
							},
							shapes = ButtonDefaults.shapes(),
						) {
							Icon(ActionIcons.photo, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
							Spacer(Modifier.width(ButtonDefaults.IconSpacing))
							Text(stringResource(R.string.lab_file_photo))
						}
					}
				}
			}
		}
	}

	if (deletePanel && panel != null) {
		ConfirmDialog(
			title = stringResource(R.string.labs_delete_panel_title),
			text = stringResource(R.string.labs_delete_panel_text),
			confirmLabel = stringResource(R.string.delete),
			onConfirm = {
				deletePanel = false
				scope.launch {
					files.forEach { LabFiles.remove(it.path) }
					repository.deleteLabPanel(panel.id)
				}
			},
			onDismiss = { deletePanel = false },
		)
	}
	parameters.firstOrNull { it.key == trendKey }?.let { p ->
		ParameterSheet(
			p,
			panels = panelsById,
			onOpenPanel = { id -> trendKey = null; if (id != panelId) onOpenPanel(id, p.key) },
			onDismiss = { trendKey = null },
		)
	}
	deleteValue?.let { value ->
		ConfirmDialog(
			title = stringResource(R.string.labs_delete_value_title),
			text = stringResource(R.string.labs_delete_value_text, value.parameterName),
			confirmLabel = stringResource(R.string.delete),
			onConfirm = {
				scope.launch { repository.deleteLabValue(value.id) }
				deleteValue = null
			},
			onDismiss = { deleteValue = null },
		)
	}
	ocrConfirm?.let { targets ->
		ConfirmDialog(
			title = stringResource(R.string.lab_ocr_download_title),
			text = stringResource(R.string.lab_ocr_download_text, com.example.openhealth.data.labs.OcrReader.MODELS_SIZE_MB),
			confirmLabel = stringResource(R.string.lab_ocr_download),
			onConfirm = {
				ocrConfirm = null
				recognizing = true
				scope.launch {
					val ok = com.example.openhealth.data.labs.OcrReader.download(context)
					recognizing = false
					if (ok) runRecognition(targets)
					else android.widget.Toast.makeText(context, R.string.lab_ocr_download_failed, android.widget.Toast.LENGTH_LONG).show()
				}
			},
			onDismiss = { ocrConfirm = null },
			destructive = false,
			icon = Icons.Rounded.DocumentScanner,
		)
	}
	aiConfirm?.let { targets ->
		ConfirmDialog(
			title = stringResource(R.string.ai_confirm_title),
			text = stringResource(R.string.ai_confirm_text, targets.size, aiConfig?.host.orEmpty()),
			confirmLabel = stringResource(R.string.ai_confirm_send),
			onConfirm = { aiConfirm = null; runAi(targets) },
			onDismiss = { aiConfirm = null },
			destructive = false,
			icon = Icons.Rounded.AutoAwesome,
		)
	}
	deleteFile?.let { file ->
		ConfirmDialog(
			title = stringResource(R.string.lab_file_delete_title),
			text = stringResource(R.string.lab_file_delete_text, file.name),
			confirmLabel = stringResource(R.string.delete),
			onConfirm = {
				scope.launch {
					repository.deleteLabFile(file.id)
					LabFiles.remove(file.path)
				}
				deleteFile = null
			},
			onDismiss = { deleteFile = null },
		)
	}
	// Формы набора и значения — полноэкранные, поверх этого экрана
	LabForms(
		forms,
		repository,
		catalogNorms = rememberNormContext(profile),
	)
	val found = recognition
	if (found != null && panel != null) {
		RecognitionForm(
			panel = panel,
			existing = values,
			history = allValues,
			panelDates = panelsById.mapValues { it.value.date },
			result = found,
			catalog = catalog,
			references = book,
			norms = rememberNormContext(profile),
			onDismiss = { recognition = null },
			onSave = { added, updated, zones ->
				recognition = null
				scope.launch {
					added.forEach { repository.saveLabValue(it) }
					// Лаборатория из бланка у набора без картинки — картинка этой лаборатории, если уже есть
					updated?.let { panel ->
						val image = panel.imagePath ?: com.example.openhealth.domain.LabImages.forLaboratory(
							panel.laboratory, panels.orEmpty().filter { it.id != panel.id }, repository.observeLabImageNames().first(),
						) { java.io.File(it).isFile }
						repository.saveLabPanel(panel.copy(imagePath = image))
					}
					// Шкалы уровней из бланка — в нормы профиля, одной записью
					if (zones.isNotEmpty()) {
						repository.saveReferences(zones.fold(book) { b, z -> com.example.openhealth.domain.ReferenceRules.withLab(b, z.name, z) })
					}
				}
				if (added.isNotEmpty()) android.widget.Toast.makeText(
					context,
					context.resources.getQuantityString(R.plurals.lab_recognize_added, added.size, added.size),
					android.widget.Toast.LENGTH_SHORT,
				).show()
			},
		)
	}
}

/** Шапка набора: картинка, сколько значений и файлов, сколько вне нормы, заметка. */
@Composable
private fun PanelHeader(imagePath: String?, values: Int, outside: Int, files: Int, note: String) {
	Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
		Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
			Row(verticalAlignment = Alignment.CenterVertically) {
				LabPanelIcon(imagePath, size = 64.dp)
				Spacer(Modifier.width(16.dp))
				Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
					Text(
						listOf(
							pluralStringResource(R.plurals.labs_values_count, values, values),
							pluralStringResource(R.plurals.labs_files_count, files, files),
						).joinToString(" · "),
						style = MaterialTheme.typography.titleMedium,
					)
					if (outside > 0) {
						Text(
							pluralStringResource(R.plurals.labs_outside_count, outside, outside),
							style = MaterialTheme.typography.labelLarge,
							color = MaterialTheme.colorScheme.error,
						)
					} else if (values > 0) {
						Text(
							stringResource(R.string.lab_panel_all_normal),
							style = MaterialTheme.typography.labelLarge,
							color = MaterialTheme.colorScheme.onSurfaceVariant,
						)
					}
				}
			}
			if (note.isNotBlank()) {
				Text(note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
			}
		}
	}
}

/** Строка файла: превью, имя, тип и размер; касание — открыть, ⋮ или удержание — поделиться или удалить. */
@Composable
private fun FileRow(
	file: LabFile,
	index: Int,
	count: Int,
	onOpen: () -> Unit,
	onShare: () -> Unit,
	onDelete: () -> Unit,
	onRecognize: (() -> Unit)?,
	onRecognizeAi: (() -> Unit)? = null,
	modifier: Modifier = Modifier,
) {
	val context = LocalContext.current
	val haptics = rememberHaptics()
	var menu by remember { mutableStateOf(false) }
	val present = file.path?.let { File(it).isFile } == true
	Box(modifier) {
		SegmentedListItem(
			onClick = onOpen,
			onLongClick = { haptics.longPress(); menu = true },
			onLongClickLabel = stringResource(R.string.actions),
			shapes = ListItemDefaults.segmentedShapes(index, count),
			colors = rowColors(),
			leadingContent = { FilePreview(file, 56.dp) },
			supportingContent = {
				val kind = when {
					LabFiles.isPdf(file.mime) -> stringResource(R.string.lab_file_kind_pdf)
					LabFiles.isImage(file.mime) -> stringResource(R.string.lab_file_kind_image)
					else -> stringResource(R.string.lab_file_kind_other)
				}
				Text(
					if (present) "$kind · ${Formatter.formatShortFileSize(context, file.size)}" else stringResource(R.string.lab_file_missing),
					style = MaterialTheme.typography.bodySmall,
					color = if (present) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
				)
			},
			trailingContent = { TooltipIconButton(stringResource(R.string.actions), ActionIcons.more, { menu = true }) },
		) {
			Text(file.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
		}
		ActionMenu(
			expanded = menu,
			onDismiss = { menu = false },
			groups = listOf(
				listOf(
					MenuAction(stringResource(R.string.lab_file_open), ActionIcons.show) { onOpen() },
					MenuAction(stringResource(R.string.lab_file_share), Icons.Rounded.Share) { onShare() },
				) + listOfNotNull(
					onRecognize?.let { MenuAction(stringResource(R.string.lab_recognize_action), Icons.Rounded.DocumentScanner) { it() } },
					onRecognizeAi?.let { MenuAction(stringResource(R.string.ai_action_file), Icons.Rounded.AutoAwesome) { it() } },
				),
				listOf(MenuAction(stringResource(R.string.lab_file_delete), ActionIcons.delete, destructive = true) { onDelete() }),
			),
		)
	}
}

/** Превью файла в скруглённом квадрате: фото или первая страница PDF; без превью — значок типа. */
@Composable
private fun FilePreview(file: LabFile, size: Dp) {
	val px = with(LocalDensity.current) { size.roundToPx() }
	val bitmap by produceState(initialValue = null as androidx.compose.ui.graphics.ImageBitmap?, file.path, file.mime) {
		value = file.path?.takeIf { File(it).isFile }?.let { LabFiles.preview(it, file.mime, px) }
	}
	Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.size(size)) {
		val image = bitmap
		if (image != null) {
			// Верх страницы: у бланка там шапка лаборатории и название
			Image(image, contentDescription = null, contentScale = ContentScale.Crop, alignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize().clip(MaterialTheme.shapes.medium))
		} else {
			Box(contentAlignment = Alignment.Center) {
				Icon(
					when {
						LabFiles.isPdf(file.mime) -> Icons.Rounded.PictureAsPdf
						LabFiles.isImage(file.mime) -> ActionIcons.image
						else -> Icons.AutoMirrored.Rounded.InsertDriveFile
					},
					contentDescription = null,
					tint = MaterialTheme.colorScheme.onSecondaryContainer,
				)
			}
		}
	}
}
