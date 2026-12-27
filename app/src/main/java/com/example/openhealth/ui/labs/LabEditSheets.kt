@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.labs

import com.example.openhealth.domain.UnitText
import com.example.openhealth.domain.LabComparator
import com.example.openhealth.domain.LabFile
import com.example.openhealth.app
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.Title
import com.example.openhealth.ui.common.AppTextField
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import com.example.openhealth.ui.theme.Motion
import androidx.compose.runtime.key
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.example.openhealth.ui.common.formatFullDate
import com.example.openhealth.ui.common.FormScreen
import androidx.compose.material3.DropdownMenu
import androidx.compose.material.icons.filled.ArrowDropUp
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.IconButton
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.TextButton
import androidx.compose.foundation.background
import com.example.openhealth.domain.Sex
import com.example.openhealth.domain.ReferenceRange
import com.example.openhealth.domain.ReferenceZones
import com.example.openhealth.domain.ReferenceCatalog
import com.example.openhealth.domain.ReferenceBook
import com.example.openhealth.domain.LabUnits
import com.example.openhealth.domain.LabReference
import com.example.openhealth.domain.LabQualitative
import com.example.openhealth.domain.CatalogRules
import com.example.openhealth.domain.CatalogLab
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material.icons.filled.Search
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.clickable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Checkbox
import androidx.compose.material3.SuggestionChip
import com.example.openhealth.domain.LabHints
import com.example.openhealth.ui.common.HintTransformation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.domain.LabPanel
import com.example.openhealth.domain.LabValue
import com.example.openhealth.ui.common.DateField
import com.example.openhealth.ui.common.formatAmount
import com.example.openhealth.ui.common.rememberDirty
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material3.FilledTonalButton
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import com.example.openhealth.ui.common.CornerTrash
import com.example.openhealth.ui.common.ImageChoiceDialog
import com.example.openhealth.ui.common.releaseImage
import com.example.openhealth.ui.common.storeImage
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.UUID

/**
 * Форма набора анализов: создание ([initial] = `null`) или правка. Значения добавляются отдельно. Название
 * необязательно: без него набор называется полной датой.
 */
@Composable
internal fun PanelEditSheet(
	initial: LabPanel?,
	/**
	 * Картинки других препаратов и наборов профиля: их можно взять для этого набора (тот же файл, без копии), и их файлы
	 * не удаляются, когда набор от них отказывается.
	 */
	existingImages: List<String>,
	onDismiss: () -> Unit,
	/** Файлы бланков других наборов с названием набора: прикреплённый повторно бланк отмечается. */
	otherFiles: List<Pair<LabFile, String>> = emptyList(),
	/** Другие наборы профиля: по их лаборатории подбирается картинка ([LabImages]). */
	otherPanels: List<LabPanel> = emptyList(),
	/** Картинки и названия лабораторий, к которым они относятся; правка — [onImageNames]. */
	imageNames: Map<String, List<String>> = emptyMap(),
	onImageNames: (Map<String, List<String>>) -> Unit = {},
	/** Набор, файлы бланка, прикреплённые в форме нового набора (у правки — пусто), и как их распознать. */
	onSave: (LabPanel, List<LabFile>, RecognizeMode) -> Unit,
) {
	val context = LocalContext.current
	val scope = rememberCoroutineScope()
	val id = remember { initial?.id ?: UUID.randomUUID().toString() }
	var imagePath by remember { mutableStateOf(initial?.imagePath) }
	// Картинка по лаборатории: у набора без картинки подставляется сама и меняется вместе с лабораторией, пока её не
	// выбрали или не убрали руками
	var autoImage by remember { mutableStateOf<String?>(null) }
	var imageTouched by remember { mutableStateOf(false) }
	var choosingImage by remember { mutableStateOf(false) }
	// Новый файл становится картинкой набора; прежний удаляется, если он не сохранён в самом наборе
	fun replaceImage(newPath: String) {
		imageTouched = true
		val old = imagePath
		imagePath = newPath
		if (old != initial?.imagePath) scope.launch { releaseImage(old, existingImages) }
	}
	val gallery = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
		if (uri != null) scope.launch { replaceImage(storeImage(context, "labs", id, uri)) }
	}
	var name by remember { mutableStateOf(initial?.name.orEmpty()) }
	var date by remember { mutableStateOf(initial?.date ?: LocalDate.now()) }
	var laboratory by remember { mutableStateOf(initial?.laboratory.orEmpty()) }
	var laboratoryFocused by remember { mutableStateOf(false) }
	val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
	LaunchedEffect(laboratory, imageNames, otherPanels) {
		// У открытого на правку набора — только когда лабораторию поменяли
		if (initial != null && laboratory == initial.laboratory) return@LaunchedEffect
		if (imageTouched || (imagePath != null && imagePath != autoImage)) return@LaunchedEffect
		val found = com.example.openhealth.domain.LabImages.forLaboratory(laboratory, otherPanels.filter { it.id != id }, imageNames) { java.io.File(it).isFile }
		autoImage = found
		imagePath = found
	}
	var note by remember { mutableStateOf(initial?.note.orEmpty()) }
	// Файлы бланка нового набора: PDF распознаётся сразу, дата и лаборатория из бланка подставляются, если не заданы
	// Файлы, которые уже есть в других наборах: id файла → название набора
	val copies = remember { androidx.compose.runtime.mutableStateMapOf<String, String>() }
	val pendingFiles = remember { mutableStateListOf<LabFile>() }
	var dateEdited by remember { mutableStateOf(false) }
	var recognition by remember { mutableStateOf<NewPanelRecognition?>(null) }
	val catalog by context.app.catalog.catalog.collectAsState()
	val aiConfig by context.app.ai.config.collectAsState()
	// Способ распознавания: выбирает пользователь; пока не выбрал — на телефоне, а если там не вышло (скан, фото) — ИИ
	var chosenMode by remember { mutableStateOf<RecognizeMode?>(null) }
	val localWorks = pendingFiles.any { LabFiles.isReadable(it.mime) } && recognition !is NewPanelRecognition.Nothing
	val mode = when {
		pendingFiles.isEmpty() -> RecognizeMode.NONE
		aiConfig == null -> if (pendingFiles.any { LabFiles.isReadable(it.mime) }) RecognizeMode.LOCAL else RecognizeMode.NONE
		else -> chosenMode ?: if (localWorks) RecognizeMode.LOCAL else RecognizeMode.AI
	}
	fun addFiles(added: List<LabFile>) {
		pendingFiles += added
		scope.launch {
			added.forEach { f ->
				LabFiles.copiesOf(f, otherFiles.map { it.first }).firstOrNull()?.let { other ->
					copies[f.id] = otherFiles.first { it.first.id == other.id }.second
				}
			}
		}
		// Картинки — только когда модели OCR уже скачаны: спрашивать о скачивании будет экран набора после сохранения
		val ocr = com.example.openhealth.data.labs.OcrReader.ready(context)
		fun readable(f: LabFile) = LabFiles.isPdf(f.mime) || (ocr && LabFiles.isImage(f.mime))
		val pdfs = pendingFiles.filter(::readable)
		if (added.none(::readable) || pdfs.isEmpty()) return
		// Бланк на телефоне читается сразу, без отправки: дата и лаборатория из бланка подставляются в форму
		recognition = NewPanelRecognition.Running
		scope.launch {
			recognition = when (val result = recognize(context, pdfs, catalog)) {
				is Recognition.Found -> {
					result.report.date?.let { if (!dateEdited) date = it }
					result.report.laboratory?.let { if (laboratory.isBlank()) laboratory = it }
					NewPanelRecognition.Found(result.report.values.size)
				}
				is Recognition.Nothing -> NewPanelRecognition.Nothing(result.message)
			}
		}
	}
	FormScreen(
		title = stringResource(if (initial == null) R.string.labs_panel_new else R.string.labs_panel_edit),
		onDismiss = {
			// несохранённая новая картинка не нужна
			if (imagePath != initial?.imagePath) scope.launch { releaseImage(imagePath, existingImages) }
			// копии файлов несохранённого набора не нужны
			pendingFiles.forEach { file -> scope.launch { LabFiles.remove(file.path) } }
			onDismiss()
		},
		onSave = {
			val now = System.currentTimeMillis()
			if (initial?.imagePath != null && initial.imagePath != imagePath) scope.launch { releaseImage(initial.imagePath, existingImages) }
			onSave(
				LabPanel(
					id = id,
					date = date,
					name = name.trim(),
					laboratory = laboratory.trim(),
					note = note.trim(),
					createdAt = initial?.createdAt ?: now,
					updatedAt = now,
					imagePath = imagePath,
				),
				pendingFiles.toList(),
				mode,
			)
		},
		dirty = rememberDirty(name, date, laboratory, note, imagePath) || pendingFiles.isNotEmpty(),
	) {
		// Картинка набора по центру: касание картинки выбирает изображение, корзина убирает его
		Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
			Box {
				LabPanelIcon(
					imagePath,
					Modifier.clip(CircleShape).clickable(onClickLabel = stringResource(R.string.labs_panel_image_pick)) { choosingImage = true },
					size = 112.dp,
				)
				if (imagePath != null) {
					CornerTrash(
						description = stringResource(R.string.labs_panel_image_remove),
						onClick = {
							imageTouched = true
							val old = imagePath
							imagePath = null
							if (old != initial?.imagePath) scope.launch { releaseImage(old, existingImages) }
						},
						modifier = Modifier.align(Alignment.TopEnd),
					)
				}
			}

		}
		AppTextField(
			value = name,
			onValueChange = { name = it },
			singleLine = true,
			icon = Icons.Rounded.Title,
			label = { Text(stringResource(R.string.labs_panel_name)) },
			// без названия в списке будет дата
			placeholder = { Text(formatFullDate(date)) },
			keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
			modifier = Modifier.fillMaxWidth(),
		)
		DateField(
			label = stringResource(R.string.labs_date),
			value = date,
			onChange = { date = it; dateEdited = true },
			modifier = Modifier.fillMaxWidth(),
		)
		// Лаборатории других наборов, подходящие под введённое: касание подставляет название целиком
		val laboratories = remember(laboratory, otherPanels) { LabHints.laboratories(laboratory, otherPanels.filter { it.id != id }) }
		// Поле с подсказками прокручивается над клавиатурой целиком
		val laboratoryView = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
		LaunchedEffect(laboratoryFocused, laboratories.isNotEmpty()) {
			if (!laboratoryFocused || laboratories.isEmpty()) return@LaunchedEffect
			// После выезда подсказок и клавиатуры
			kotlinx.coroutines.delay(350)
			laboratoryView.bringIntoView()
		}
		Column(Modifier.bringIntoViewRequester(laboratoryView)) {
			AppTextField(
				value = laboratory,
				onValueChange = { laboratory = it },
				singleLine = true,
				icon = Icons.Rounded.Apartment,
				label = { Text(stringResource(R.string.labs_laboratory)) },
				keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
				modifier = Modifier.fillMaxWidth().onFocusChanged { laboratoryFocused = it.isFocused },
			)
			AnimatedVisibility(laboratoryFocused && laboratories.isNotEmpty()) {
				FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
					laboratories.forEach { item ->
						SuggestionChip(onClick = { laboratory = item; focusManager.clearFocus() }, label = { Text(item, maxLines = 1, overflow = TextOverflow.Ellipsis) })
					}
				}
			}
		}
		AppTextField(
			value = note,
			onValueChange = { note = it },
			minLines = 2,
			icon = Icons.Rounded.EditNote,
			label = { Text(stringResource(R.string.note)) },
			keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
			modifier = Modifier.fillMaxWidth(),
		)
		if (initial == null) {
			NewPanelFiles(
				panelId = id,
				files = pendingFiles,
				photoName = stringResource(R.string.lab_file_photo_name, formatFullDate(date)),
				recognition = recognition,
				mode = mode,
				aiHost = aiConfig?.host,
				onMode = { chosenMode = it },
				onAdd = ::addFiles,
				copies = copies,
				onRemove = { file ->
					pendingFiles.remove(file)
					scope.launch { LabFiles.remove(file.path) }
					if (pendingFiles.none { LabFiles.isReadable(it.mime) }) recognition = null
				},
			)
		}
	}
	if (choosingImage) {
		ImageChoiceDialog(
			existing = existingImages.filter { it != imagePath },
			onGallery = { choosingImage = false; gallery.launch("image/*") },
			// Тот же файл, без копии: одна картинка во всех местах, где её выбрали
			onPick = { path ->
				choosingImage = false
				replaceImage(path)
			},
			onDismiss = { choosingImage = false },
			labels = imageNames,
			onLabels = { path, names -> onImageNames(imageNames + (path to names)) },
		)
	}
}

/**
 * Значок в начале поля результата: «=» (точное число), «<», «≤», «>», «≥» или «Аа» (результат текстом). Касание —
 * меню выбора.
 */
@Composable
private fun ResultKindButton(comparator: LabComparator, textMode: Boolean, onComparator: (LabComparator) -> Unit, onText: () -> Unit) {
	var open by remember { mutableStateOf(false) }
	Box {
		androidx.compose.material3.TextButton(onClick = { open = true }, shapes = ButtonDefaults.shapes(), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp)) {
			Text(
				if (textMode) stringResource(R.string.labs_result_text_short) else comparator.symbol.ifEmpty { "=" },
				style = MaterialTheme.typography.titleMedium,
			)
		}
		DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
			LabComparator.entries.forEach { c ->
				DropdownMenuItem(
					text = { Text(stringResource(comparatorLabel(c))) },
					leadingIcon = { Text(c.symbol.ifEmpty { "=" }, style = MaterialTheme.typography.titleMedium) },
					onClick = { onComparator(c); open = false },
				)
			}
			DropdownMenuItem(
				text = { Text(stringResource(R.string.labs_result_text)) },
				leadingIcon = { Text(stringResource(R.string.labs_result_text_short), style = MaterialTheme.typography.titleMedium) },
				onClick = { onText(); open = false },
			)
		}
	}
}

private fun comparatorLabel(c: LabComparator): Int = when (c) {
	LabComparator.EXACT -> R.string.labs_result_exact
	LabComparator.LESS -> R.string.labs_result_less
	LabComparator.LESS_OR_EQUAL -> R.string.labs_result_less_eq
	LabComparator.GREATER -> R.string.labs_result_greater
	LabComparator.GREATER_OR_EQUAL -> R.string.labs_result_greater_eq
	LabComparator.TRACE -> R.string.labs_result_trace
}

/** Вариант в списке под полем параметра: название, пояснение и откуда взяты единица и норма. */
private data class ParamSuggestion(val name: String, val detail: String, val lab: CatalogLab?, val reference: LabReference?, val last: LabValue?)

/**
 * Лист значения параметра: название, результат, единица и границы референса (необязательные).
 * Название — строка поиска: по мере ввода ниже — подходящие параметры из уже введённых, референсов профиля и справочника
 * (по названию, сокращению, переводу, с опечаткой). Выбор подставляет единицу и норму. Единица выбирается из списка или
 * вводится своя; при выборе другой единицы из списка норма переводится в неё. «Ещё» сохраняет значение и сразу открывает
 * следующее для того же набора.
 */
@Composable
internal fun ValueEditSheet(
	panelId: String,
	initial: LabValue?,
	knownValues: List<LabValue>,
	/** Даты наборов: из прошлых анализов берутся подсказки нормы. */
	panelDates: Map<String, LocalDate> = emptyMap(),
	/** Референсы профиля: из них — единица и норма выбранного параметра. */
	references: ReferenceBook = ReferenceBook(),
	catalog: ReferenceCatalog? = null,
	/** Для кого нормы справочника; `null` — нормы справочника не подставляются (профиль животного). */
	norms: com.example.openhealth.domain.NormContext? = null,
	onDismiss: () -> Unit,
	/** Сохранить значение; `more` — сразу открыть ввод следующего значения этого набора. */
	onSave: (LabValue, more: Boolean) -> Unit,
	/**
	 * Сохранить жёлтую и оранжевую зоны показателя в нормы профиля (название, единица, зоны); `null` — зоны в форме не
	 * показываются.
	 */
	onSaveZones: ((String, String, ReferenceZones) -> Unit)? = null,
	/** Строка бланка, из которой распознано значение, — для сверки над полями; `null` — значение введено руками. */
	blankLine: String? = null,
	/** Настораживающие зоны из бланка (уровни нормы распознанного значения); `null` — из норм профиля. */
	initialOuter: List<ReferenceRange>? = null,
) {
	val language = stringResource(R.string.catalog_language)
	// Последнее значение каждого параметра: из него подставляются единица и границы нормы
	val lastByName = remember(knownValues) { knownValues.sortedBy { it.updatedAt }.associateBy { it.parameterName.trim().lowercase() } }
	val usedNames = remember(knownValues) { knownValues.sortedByDescending { it.updatedAt }.map { it.parameterName.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() } }

	var name by remember { mutableStateOf(initial?.parameterName.orEmpty()) }
	var picked by remember { mutableStateOf(initial != null && initial.parameterName.isNotBlank()) }
	val nameFocus = remember { FocusRequester() }
	val valueFocus = remember { FocusRequester() }
	LaunchedEffect(Unit) { if (initial == null) nameFocus.requestFocus() }
	var value by remember { mutableStateOf(initial?.value?.let { formatAmount(it) } ?: initial?.text.orEmpty()) }
	// Знак результата («< 0,5») и результат текстом («отрицательно») — выбираются значком в начале поля
	var comparator by remember { mutableStateOf(initial?.comparator ?: LabComparator.EXACT) }
	// «0,03/+-», введённое раньше текстом, открывается числом со знаком «±»
	var textMode by remember { mutableStateOf(initial != null && initial.value == null && initial.text.isNotBlank() && LabQualitative.traceNumber(initial.text) == null) }
	var unit by remember { mutableStateOf(initial?.unit.orEmpty()) }
	var refMin by remember { mutableStateOf(formatAmount(initial?.refMin)) }
	var refMax by remember { mutableStateOf(formatAmount(initial?.refMax)) }
	// Норма словами у результата текстом: допустимые слова через запятую
	var refWords by remember { mutableStateOf(initial?.refWords.orEmpty().joinToString(", ")) }
	var noNorm by remember { mutableStateOf(initial?.noNorm == true) }
	val parsedWords = refWords.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }

	val catalogLab = remember(name, catalog) { catalog?.find(name) }
	val reference = remember(name, references, catalog) { CatalogRules.findLab(references, name, catalog) }
	val lab = catalogLab ?: reference?.code?.let { catalog?.lab(it) }
	// Название не нашлось в справочнике (например, распознанное с бланка) — близкие варианты, которые алгоритм не решился
	// выбрать сам
	val specimen = remember(initial) { com.example.openhealth.domain.LabSpecimen.of(initial?.specimen) }
	val similar = remember(name, unit, catalog, lab) {
		if (catalog == null || lab != null || name.isBlank()) emptyList()
		else com.example.openhealth.domain.LabNameMatch.suggest(name, unit, specimen, catalog, language)
			.map { ParamSuggestion(it.name(language), "", it, CatalogRules.findLab(references, it.name(language), catalog), null) }
	}

	// Знак можно и вписать: «<0,5» из буфера обмена, «0,03/+-» и «10 ±» — сомнительный результат
	val typedSign = Regex("^\\s*(<=|>=|[<>≤≥±])").find(value)
	val typedTrace = Regex("\\s*/?\\s*\\(?\\s*(\\+\\s*/?\\s*-|±)\\s*\\)?\\s*$").find(value)?.takeIf { typedSign == null }
	val parsedValue = if (textMode) null else (typedSign?.let { value.substring(it.range.last + 1) } ?: typedTrace?.let { value.substring(0, it.range.first) } ?: value).toLabAmount()
	val effectiveComparator = typedSign?.let { LabComparator.of(it.groupValues[1]) } ?: typedTrace?.let { LabComparator.TRACE } ?: comparator
	val resultOk = if (textMode) value.isNotBlank() else parsedValue != null
	val parsedMin = refMin.toLabAmount()
	val parsedMax = refMax.toLabAmount()
	val minOk = refMin.isBlank() || parsedMin != null
	val maxOk = refMax.isBlank() || parsedMax != null
	val orderOk = parsedMin == null || parsedMax == null || parsedMin <= parsedMax

	// Параметр справочника для каждого введённого раньше названия — один раз, а не на каждую букву
	val usedLabs = remember(usedNames, catalog) { usedNames.associateWith { catalog?.find(it) } }
	val suggestions = remember(name, usedLabs, references, catalog) {
		val typed = name.trim()
		val found = catalog?.search(typed, language).orEmpty()
		val foundCodes = found.mapTo(HashSet()) { it.code }
		// Кандидаты: название и параметр справочника; норма профиля ищется только для показанных шести
		val used = usedLabs.entries.filter { (n, lab) -> typed.isEmpty() || n.contains(typed, ignoreCase = true) || lab?.code in foundCodes }
			.map { (n, lab) -> Triple(n, lab, null as LabReference?) }
		val own = if (typed.isEmpty()) emptyList() else references.labs.filter { it.name.contains(typed, ignoreCase = true) }
			.map { Triple(it.name, catalog?.find(it.name) ?: it.code?.let { c -> catalog?.lab(c) }, it) }
		val fromCatalog = found.map { lab ->
			// Если профиль уже вводил этот параметр под другим написанием — то же написание, чтобы тренд не делился
			val existing = usedLabs.entries.firstOrNull { it.value?.code == lab.code }?.key
			Triple(existing ?: lab.name(language), lab, null as LabReference?)
		}
		(used + own + fromCatalog)
			.distinctBy { (n, lab, _) -> lab?.code ?: n.trim().lowercase() }
			.filterNot { picked && it.first.equals(typed, ignoreCase = true) }
			.take(6)
			.map { (n, lab, ref) -> ParamSuggestion(n, "", lab, ref ?: CatalogRules.findLab(references, n, catalog), lastByName[n.lowercase()]) }
	}

	fun build(): LabValue? {
		if (!resultOk) return null
		val now = System.currentTimeMillis()
		return LabValue(
			id = initial?.id ?: UUID.randomUUID().toString(),
			panelId = panelId,
			parameterName = name.trim(),
			value = parsedValue,
			comparator = if (textMode) LabComparator.EXACT else effectiveComparator,
			text = if (textMode) value.trim() else "",
			specimen = initial?.specimen.orEmpty(),
			refWords = if (textMode && !noNorm) parsedWords else emptyList(),
			unit = unit.trim(),
			refMin = parsedMin.takeUnless { noNorm },
			refMax = parsedMax.takeUnless { noNorm },
			noNorm = noNorm,
			createdAt = initial?.createdAt ?: now,
			updatedAt = now,
		)
	}

	// Выбор параметра: единица — как в прошлый раз, иначе из референса профиля или справочника; норма — из референса
	// профиля (в выбранной единице), иначе из прошлого значения, иначе из справочника по полу
	fun pick(s: ParamSuggestion) {
		name = s.name
		picked = true
		val last = s.last ?: lastByName[s.name.lowercase()]
		if (unit.isBlank()) unit = last?.unit ?: s.reference?.unit?.takeIf { it.isNotBlank() } ?: s.lab?.unit.orEmpty()
		// В прошлый раз у показателя отметили «Без нормы» — так и остаётся
		if (last?.noNorm == true) {
			noNorm = true
			valueFocus.requestFocus()
			return
		}
		val norm = s.reference?.zones?.takeUnless { it.isEmpty }?.let { LabUnits.convert(it, s.reference.unit, unit, s.lab) }?.green
			?: last?.takeIf { it.refMin != null || it.refMax != null }?.let { ReferenceRange(it.refMin, it.refMax) }
			?: s.lab?.let { l -> norms?.let { l.zonesFor(it) }?.let { LabUnits.convert(it, l.unit, unit, l) } }?.green
		if (norm != null && refMin.isBlank() && refMax.isBlank()) {
			refMin = formatAmount(norm.min)
			refMax = formatAmount(norm.max)
		}
		if (refWords.isBlank()) s.lab?.words(language)?.takeIf { it.isNotEmpty() }?.let { refWords = it.joinToString(", ") }
		// Параметр выбран — дальше вводится результат
		valueFocus.requestFocus()
	}

	// Другая единица из списка: норма переводится в неё (значение — как в бланке, его не трогаем)
	fun chooseUnit(next: String) {
		val previous = unit
		unit = next
		if (previous.isBlank() || !LabUnits.convertible(previous, next, lab)) return
		parsedMin?.let { LabUnits.convert(it, previous, next, lab) }?.let { refMin = formatAmount(it) }
		parsedMax?.let { LabUnits.convert(it, previous, next, lab) }?.let { refMax = formatAmount(it) }
	}

	// Ошибки показываются после попытки сохранить, а не пока поле ещё заполняется
	var attempted by remember { mutableStateOf(false) }
	val valid = name.isNotBlank() && resultOk && (noNorm || (minOk && maxOk && orderOk))
	// Настораживающие зоны — из норм профиля для этого показателя, общие для всех его значений; у распознанного —
	// из уровней нормы бланка ([initialOuter]). Добавляются по одной кнопкой, сколько угодно
	val storedZones = reference?.zones?.let { z -> if (reference.unit.isBlank() || unit.isBlank() || LabUnits.same(reference.unit, unit)) z else LabUnits.convert(z, reference.unit, unit, lab) }
	val outerZones = remember { mutableStateListOf<com.example.openhealth.ui.references.RangeInput>() }
	var zonesLoaded by remember { mutableStateOf(false) }
	val baseOuter = initialOuter ?: storedZones?.outer.orEmpty()
	// Зоны подставляются, когда показатель стал известен (один раз)
	LaunchedEffect(baseOuter) {
		if (zonesLoaded || baseOuter.isEmpty()) return@LaunchedEffect
		outerZones += baseOuter.map { com.example.openhealth.ui.references.RangeInput(it) }
		zonesLoaded = true
	}
	val outerRanges = outerZones.map { it.range }
	val zonesTouched = !noNorm && onSaveZones != null && outerRanges != baseOuter
	// Норма для проверки вложенности: из формы, а без неё — из норм профиля
	val zonesGreen = ReferenceRange(parsedMin, parsedMax).takeUnless { it.isEmpty } ?: storedZones?.green ?: ReferenceRange()
	val newZones = ReferenceZones(zonesGreen, outerRanges)
	val zonesOk = (!zonesTouched || newZones.isValid) && outerZones.all { it.ok }

	fun save(more: Boolean) {
		if (!valid || !zonesOk) {
			attempted = true
			return
		}
		val value = build() ?: return
		if (zonesTouched) {
			// В норму профиля — в её единице; новая норма профиля — в единице значения
			val target = reference?.unit?.takeIf { it.isNotBlank() } ?: unit.trim()
			// У распознанного ([initialOuter]) зоны остаются в единице значения
			val zones = (if (initialOuter != null || LabUnits.same(target, unit) || unit.isBlank()) newZones else LabUnits.convert(newZones, unit, target, lab) ?: newZones).compact()
			onSaveZones?.invoke(reference?.name ?: value.parameterName, target, zones)
		}
		onSave(value, more)
	}

	FormScreen(
		title = stringResource(if (initial == null) R.string.labs_value_new else R.string.labs_value_edit),
		onDismiss = onDismiss,
		onSave = { save(more = false) },
		dirty = rememberDirty(name, value, unit, refMin, refMax, refWords, noNorm),
	) {
		Column {
			if (!blankLine.isNullOrBlank()) {
				Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
					Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
						Text(stringResource(R.string.lab_recognize_blank), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
						Text(blankLine, style = MaterialTheme.typography.bodyMedium)
					}
				}
			}
			AppTextField(
				value = name,
				onValueChange = { name = it; picked = false },
				singleLine = true,
				leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
				label = { Text(stringResource(R.string.name)) },
				isError = attempted && name.isBlank(),
				supportingText = if (attempted && name.isBlank()) ({ Text(stringResource(R.string.error_name_empty)) }) else null,
				keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
				modifier = Modifier.fillMaxWidth().focusRequester(nameFocus),
			)
			// Подсказки выезжают под полем и меняются плавно; при закрытии остаются последние, пока список сворачивается
			val open = suggestions.isNotEmpty() && !picked
			var shown by remember { mutableStateOf(suggestions) }
			if (suggestions.isNotEmpty()) shown = suggestions
			AnimatedVisibility(
				visible = open,
				enter = expandVertically(Motion.spatial()) + fadeIn(Motion.effects()),
				exit = shrinkVertically(Motion.spatialFast()) + fadeOut(Motion.exit()),
			) {
				Surface(
					shape = MaterialTheme.shapes.large,
					color = MaterialTheme.colorScheme.surfaceContainerHigh,
					modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
				) {
					Column(Modifier.animateContentSize(Motion.spatial()).padding(vertical = 4.dp)) {
						shown.forEach { s -> key(s.name) { SuggestionRow(s, catalog, language) { pick(s) } } }
					}
				}
			}
			if (picked && similar.isNotEmpty()) {
				Text(
					stringResource(R.string.labs_value_similar),
					style = MaterialTheme.typography.labelLarge,
					color = MaterialTheme.colorScheme.primary,
					modifier = Modifier.padding(top = 12.dp, start = 4.dp),
				)
				Surface(
					shape = MaterialTheme.shapes.large,
					color = MaterialTheme.colorScheme.surfaceContainerHigh,
					modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
				) {
					Column(Modifier.padding(vertical = 4.dp)) {
						similar.forEach { s -> key(s.name) { SuggestionRow(s, catalog, language) { pick(s) } } }
					}
				}
			}
		}
		Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
			AppTextField(
				value = value,
				onValueChange = { value = it },
				singleLine = true,
				isError = (value.isNotBlank() || attempted) && !resultOk,
				supportingText = if ((value.isNotBlank() || attempted) && !resultOk) ({ Text(stringResource(if (textMode) R.string.error_name_empty else R.string.error_number)) }) else null,
				keyboardOptions = if (textMode) KeyboardOptions(capitalization = KeyboardCapitalization.None) else KeyboardOptions(keyboardType = KeyboardType.Decimal),
				label = { Text(stringResource(R.string.labs_value)) },
				leadingIcon = {
					ResultKindButton(
						comparator = effectiveComparator,
						textMode = textMode,
						onComparator = { comparator = it; textMode = false },
						onText = { textMode = true },
					)
				},
				modifier = Modifier.weight(1f).focusRequester(valueFocus),
			)
			UnitField(unit, LabUnits.choices(lab), onType = { unit = it }, onChoose = ::chooseUnit, modifier = Modifier.weight(1f))
		}
		// Значение в единице нормы профиля, если вводится в другой: видно, где оно относительно нормы
		val refUnit = reference?.unit?.takeIf { it.isNotBlank() && unit.isNotBlank() && !LabUnits.same(it, unit) }
		val equivalent = refUnit?.let { u -> parsedValue?.let { LabUnits.convert(it, unit, u, lab) } }
		if (refUnit != null && equivalent != null) {
			Text(
				stringResource(R.string.labs_value_equivalent, formatAmount(equivalent), UnitText.display(refUnit)),
				style = MaterialTheme.typography.bodySmall,
				color = MaterialTheme.colorScheme.onSurfaceVariant,
			)
		} else if (unit.isNotBlank() && LabUnits.find(unit) == null) {
			Text(stringResource(R.string.labs_unit_custom), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
		}
		Row(
			Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).toggleable(noNorm, role = androidx.compose.ui.semantics.Role.Checkbox) { noNorm = it },
			verticalAlignment = Alignment.CenterVertically,
		) {
			Checkbox(checked = noNorm, onCheckedChange = null, modifier = Modifier.padding(12.dp))
			Text(stringResource(R.string.labs_no_norm), style = MaterialTheme.typography.bodyLarge)
		}
		// Пустые поля нормы показывают серым норму прошлого анализа, а без него — профиля или справочника
		val hint = remember(name, unit, specimen, knownValues, panelDates, reference, lab, norms) {
			LabHints.norm(name, unit, specimen, panelId, knownValues, panelDates, catalog, reference, lab, norms)
		}
		val hintColor = MaterialTheme.colorScheme.outline
		val rangeEmpty = refMin.isBlank() && refMax.isBlank()
		AnimatedVisibility(!noNorm) { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
		// Результат словами: норма — перечень допустимых слов («соломенно-жёлтый, жёлтый»)
		if (textMode) {
			AppTextField(
				value = refWords,
				onValueChange = { refWords = it },
				visualTransformation = HintTransformation(hint?.words.orEmpty().joinToString(", "), hintColor),
				singleLine = true,
				label = { Text(stringResource(R.string.labs_ref_words)) },
				supportingText = { Text(stringResource(R.string.labs_ref_words_hint)) },
				keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None),
				modifier = Modifier.fillMaxWidth(),
			)
		}
		Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
			AppTextField(
				value = refMin,
				onValueChange = { refMin = it },
				visualTransformation = HintTransformation(if (rangeEmpty) formatAmount(hint?.range?.min) else "", hintColor),
				singleLine = true,
				isError = !minOk || !orderOk,
				keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
				label = { Text(stringResource(R.string.labs_ref_min)) },
				modifier = Modifier.weight(1f),
			)
			AppTextField(
				value = refMax,
				onValueChange = { refMax = it },
				visualTransformation = HintTransformation(if (rangeEmpty) formatAmount(hint?.range?.max) else "", hintColor),
				singleLine = true,
				isError = !maxOk || !orderOk,
				supportingText = if (!orderOk) ({ Text(stringResource(R.string.labs_ref_error)) }) else null,
				keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
				label = { Text(stringResource(R.string.labs_ref_max)) },
				modifier = Modifier.weight(1f),
			)
		}
		if (hint != null && ((rangeEmpty && !hint.range.isEmpty) || (textMode && refWords.isBlank() && hint.words.isNotEmpty()))) {
			Text(
				hint.date?.let { stringResource(R.string.labs_norm_hint_previous, formatFullDate(it)) } ?: stringResource(R.string.labs_norm_hint_catalog),
				style = MaterialTheme.typography.bodySmall,
				color = MaterialTheme.colorScheme.onSurfaceVariant,
			)
		}
		if (onSaveZones != null) {
			com.example.openhealth.ui.references.OuterZonesEditor(outerZones, zonesOk, stringResource(R.string.labs_zones_hint))
		}
		} }
		// Как «Сохранить с графиком» у препарата: следующее значение того же набора сразу
		if (initial == null) {
			OutlinedButton(shapes = ButtonDefaults.shapes(), onClick = { save(more = true) }, modifier = Modifier.fillMaxWidth()) {
				Text(stringResource(R.string.labs_save_more))
			}
		}
	}
}

/** Строка варианта: название и пояснение — сокращения справочника, группа, единица или «вводили раньше». */
@Composable
private fun SuggestionRow(s: ParamSuggestion, catalog: ReferenceCatalog?, language: String, onClick: () -> Unit) {
	val detail = listOfNotNull(
		stringResource(R.string.labs_param_used).takeIf { s.last != null },
		s.lab?.aliases?.distinctBy { it.lowercase() }?.take(3)?.joinToString(", ")?.takeIf { it.isNotEmpty() },
		catalog?.groupName(s.lab?.group, language),
		(s.last?.unit ?: s.reference?.unit ?: s.lab?.unit)?.takeIf { it.isNotBlank() }?.let { UnitText.display(it) },
	).joinToString(" · ")
	Column(
		Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
	) {
		// Название и пояснение целиком, в несколько строк: длинные названия («Средняя концентрация гемоглобина…») не обрезаются
		Text(s.name, style = MaterialTheme.typography.bodyLarge)
		if (detail.isNotEmpty()) {
			Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
		}
	}
}

/** Единица: список известных (сначала подходящие параметру) и ввод своей. */
@Composable
private fun UnitField(unit: String, choices: List<String>, onType: (String) -> Unit, onChoose: (String) -> Unit, modifier: Modifier) {
	var expanded by remember { mutableStateOf(false) }
	AppTextField(
		// В данных единица хранится в исходном написании, в поле — на языке интерфейса
		value = UnitText.display(unit),
		onValueChange = { onType(UnitText.stored(it, choices)) },
		singleLine = true,
		label = { Text(stringResource(R.string.labs_unit)) },
		trailingIcon = {
			Box {
				IconButton(onClick = { expanded = true }) {
					Icon(if (expanded) Icons.Default.ArrowDropUp else Icons.Default.ArrowDropDown, contentDescription = stringResource(R.string.labs_unit_pick))
				}
				DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, modifier = Modifier.heightIn(max = 320.dp)) {
					choices.forEach { choice ->
						DropdownMenuItem(text = { Text(UnitText.display(choice)) }, onClick = { onChoose(choice); expanded = false })
					}
				}
			}
		},
		modifier = modifier,
	)
}
