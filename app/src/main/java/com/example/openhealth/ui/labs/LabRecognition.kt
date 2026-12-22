@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.labs

import android.content.Context
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import com.example.openhealth.domain.NormContext
import com.example.openhealth.domain.ReferenceBook
import com.example.openhealth.domain.LabReference
import com.example.openhealth.domain.LabZones
import com.example.openhealth.domain.ReferenceRange
import com.example.openhealth.domain.ReferenceZones
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.data.labs.PdfTextReader
import com.example.openhealth.domain.LabFile
import com.example.openhealth.domain.LabPanel
import com.example.openhealth.domain.LabReport
import com.example.openhealth.domain.LabReportParser
import com.example.openhealth.domain.LabValue
import com.example.openhealth.domain.RecognizedValue
import com.example.openhealth.domain.Sex
import com.example.openhealth.domain.ReferenceCatalog
import com.example.openhealth.domain.LabStats
import com.example.openhealth.ui.common.FormScreen
import com.example.openhealth.ui.common.FormSection
import com.example.openhealth.ui.common.SwitchLine
import com.example.openhealth.ui.common.formatAmount
import com.example.openhealth.ui.common.formatFullDate
import java.io.File
import java.util.UUID

/** Итог распознавания файлов набора: найденные значения или причина, почему их нет (строка для сообщения). */
internal sealed interface Recognition {
	/** [service] — хост внешнего распознавателя; `null` — распознано на устройстве. */
	data class Found(val report: LabReport, val files: List<String>, val service: String? = null, val ocr: Boolean = false) : Recognition

	/** Ничего не нашлось: [message] — строка интерфейса, [detail] — подробность от внешнего сервиса, если есть. */
	data class Nothing(val message: Int, val detail: String? = null) : Recognition
}

/**
 * Распознавание файлов набора внешним сервисом, который подключил пользователь ([config]); вызывается только после
 * его подтверждения. Картинки и PDF, в том числе сканы без текста.
 */
internal suspend fun recognizeWithAi(
	context: Context,
	config: com.example.openhealth.data.labs.AiConfig,
	files: List<LabFile>,
	catalog: ReferenceCatalog?,
	sex: Sex,
): Recognition {
	val targets = files.filter { (LabFiles.isPdf(it.mime) || LabFiles.isImage(it.mime)) && it.path?.let { p -> File(p).isFile } == true }
	if (targets.isEmpty()) return Recognition.Nothing(R.string.ai_error_no_files)
	return try {
		val report = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
			com.example.openhealth.data.labs.AiRecognizer.recognize(context, config, targets, catalog, sex)
		}
		if (report.values.isEmpty()) Recognition.Nothing(R.string.lab_recognize_nothing)
		else Recognition.Found(report, targets.map { it.name }, config.host)
	} catch (e: com.example.openhealth.data.labs.AiException) {
		Recognition.Nothing(e.messageRes, e.detail)
	}
}

/** Текст сообщения «ничего не нашлось» с подробностью сервиса. */
internal fun Recognition.Nothing.text(context: Context): String =
	listOfNotNull(context.getString(message), detail?.takeIf { it.isNotBlank() }).joinToString(": ")

/**
 * Распознаёт значения в файлах набора на устройстве, без отправки куда-либо: PDF — по текстовому слою, картинки —
 * OCR ([com.example.openhealth.data.labs.OcrReader], если модели скачаны). Несколько файлов сводятся в один список;
 * дата и лаборатория — из первого файла, где нашлись.
 */
internal suspend fun recognize(context: Context, files: List<LabFile>, catalog: ReferenceCatalog?, sex: Sex = Sex.UNSPECIFIED): Recognition =
	// Разбор и подбор по справочнику — не в главном потоке: на большом бланке это секунды, интерфейс не должен вставать
	kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { recognizeHere(context, files, catalog, sex) }

private suspend fun recognizeHere(context: Context, files: List<LabFile>, catalog: ReferenceCatalog?, sex: Sex): Recognition {
	val pdfs = files.filter { LabFiles.isReadable(it.mime) && it.path?.let { p -> File(p).isFile } == true }
	if (pdfs.isEmpty()) return Recognition.Nothing(R.string.lab_recognize_only_pdf)
	if (pdfs.any { LabFiles.isImage(it.mime) } && !com.example.openhealth.data.labs.OcrReader.ready(context)) {
		return Recognition.Nothing(R.string.lab_ocr_need_models)
	}
	val reports = ArrayList<LabReport>()
	val used = ArrayList<String>()
	var problem: Int? = null
	for (file in pdfs) {
		val read = if (LabFiles.isImage(file.mime)) com.example.openhealth.data.labs.OcrReader.read(context, File(file.path!!))
		else PdfTextReader.read(context, File(file.path!!))
		when (val text = read) {
			is PdfTextReader.Result.Text -> {
				val report = LabReportParser.parse(text.lines, catalog, text.fragments, sex)
				if (report.values.isNotEmpty()) {
					reports += report
					used += file.name
				} else {
					problem = problem ?: R.string.lab_recognize_nothing
				}
			}
			PdfTextReader.Result.NoText -> problem = problem ?: R.string.lab_recognize_scan
			PdfTextReader.Result.Unreadable -> problem = problem ?: R.string.lab_recognize_unreadable
			PdfTextReader.Result.Protected -> problem = problem ?: R.string.lab_recognize_protected
			PdfTextReader.Result.Failed -> problem = problem ?: R.string.lab_recognize_failed
		}
	}
	if (reports.isEmpty()) return Recognition.Nothing(problem ?: R.string.lab_recognize_nothing)
	val values = com.example.openhealth.domain.LabValueMerge()
	reports.forEach { r -> r.values.forEach(values::add) }
	val skipped = (reports.flatMap { it.skipped } + values.repeated).distinctBy { it.text }
	return Recognition.Found(
		LabReport(reports.firstNotNullOfOrNull { it.date }, reports.firstNotNullOfOrNull { it.laboratory }, values.values, skipped),
		used,
		ocr = pdfs.any { LabFiles.isImage(it.mime) && it.name in used },
	)
}

/**
 * Проверка распознанного перед добавлением в набор: строки с галочками (уже есть в наборе — без галочки), под каждой —
 * исходная строка бланка, предупреждения «нет в справочнике» и «в бланке граница». Касание строки открывает её правку
 * (название, результат, единица, норма) — та же форма, что у значения набора. Дату и лабораторию из файла можно
 * подставить в набор. Ничего не сохраняется без нажатия «Добавить».
 */
@Composable
internal fun RecognitionForm(
	panel: LabPanel,
	existing: List<LabValue>,
	/** Все значения профиля и даты наборов: подсказки нормы из прошлых анализов в правке строки. */
	history: List<LabValue> = existing,
	panelDates: Map<String, java.time.LocalDate> = emptyMap(),
	result: Recognition.Found,
	catalog: ReferenceCatalog?,
	references: ReferenceBook = ReferenceBook(),
	norms: NormContext? = null,
	onDismiss: () -> Unit,
	/** [zones] — зоны из уровней бланка для норм профиля ([recognizedZones]). */
	onSave: (values: List<LabValue>, panel: LabPanel?, zones: List<LabReference>) -> Unit,
) {
	val report = result.report
	// Нормы для оценки строк: из бланка, профиля и справочника — как у значений набора
	val labNorms = remember(references, catalog) { LabNorms(references, catalog) }
	val present = remember(existing) { existing.map { LabStats.key(it.parameterName, catalog) }.toSet() }
	// Строки можно поправить до добавления: правки — здесь, исходный отчёт не меняется
	val rows = remember(report) { mutableStateListOf(*report.values.toTypedArray()) }
	val checked = remember(report) {
		mutableStateListOf(*report.values.map { LabStats.key(it.name, catalog) !in present }.toTypedArray())
	}
	var editing by remember(report) { mutableStateOf<Int?>(null) }
	// Нераспознанные строки бланка: без галочки; правка превращает строку в значение и переносит её в список выше
	val skipped = remember(report) { mutableStateListOf(*report.skipped.toTypedArray()) }
	var editingSkipped by remember(report) { mutableStateOf<Int?>(null) }
	val dateDiffers = report.date != null && report.date != panel.date
	val labMissing = report.laboratory != null && panel.laboratory.isBlank()
	var useDate by remember { mutableStateOf(dateDiffers) }
	var useLab by remember { mutableStateOf(labMissing) }
	val count = checked.count { it }

	FormScreen(
		title = stringResource(R.string.lab_recognize_title),
		onDismiss = onDismiss,
		onSave = {
			val now = System.currentTimeMillis()
			val values = rows.filterIndexed { i, _ -> checked[i] }.map { v ->
				LabValue(
					UUID.randomUUID().toString(), panel.id, v.name, v.value, v.unit, v.refMin, v.refMax, now, now,
					comparator = v.comparator, text = v.text, specimen = v.specimen.code, refWords = v.refWords, noNorm = v.noNorm,
				)
			}
			val updated = panel.takeIf { (useDate && dateDiffers) || (useLab && labMissing) }?.copy(
				date = if (useDate && dateDiffers) report.date!! else panel.date,
				laboratory = if (useLab && labMissing) report.laboratory!! else panel.laboratory,
				updatedAt = now,
			)
			val zones = recognizedZones(rows.filterIndexed { i, _ -> checked[i] }, references, catalog)
			onSave(values, updated, zones)
		},
		dirty = count > 0 || rows.toList() != report.values,
		saveLabel = pluralStringResource(R.plurals.lab_recognize_add, count, count),
		canSave = count > 0 || (useDate && dateDiffers) || (useLab && labMissing),
	) {
		Text(
			result.service?.let { stringResource(R.string.lab_recognize_hint_ai, result.files.joinToString(", "), it) }
				?: stringResource(if (result.ocr) R.string.lab_recognize_hint_ocr else R.string.lab_recognize_hint, result.files.joinToString(", ")),
			style = MaterialTheme.typography.bodyMedium,
			color = MaterialTheme.colorScheme.onSurfaceVariant,
		)
		if (dateDiffers || labMissing) {
			FormSection(stringResource(R.string.lab_recognize_panel)) {
				if (dateDiffers) SwitchLine(stringResource(R.string.lab_recognize_date, formatFullDate(report.date!!)), useDate, { useDate = it })
				if (labMissing) SwitchLine(stringResource(R.string.lab_recognize_lab, report.laboratory!!), useLab, { useLab = it })
			}
		}
		FormSection(pluralStringResource(R.plurals.lab_recognize_found, report.values.size, report.values.size)) {
			rows.forEachIndexed { i, v ->
				val verdict = remember(v, labNorms) {
					val value = v.toLabValue(panel.id)
					// Уровни из бланка — свои зоны значения; без них — нормы бланка, профиля и справочника
					if (v.refOuter.isEmpty()) value.verdict(labNorms)
					else LabZones.verdict(value.value, value.text, v.zones(), value.words(labNorms))
				}
				RecognizedRow(v, verdict, checked[i], LabStats.key(v.name, catalog) in present, catalog, onEdit = { editing = i }) { checked[i] = it }
			}
		}
		if (skipped.isNotEmpty()) {
			FormSection(stringResource(R.string.lab_recognize_skipped, skipped.size)) {
				Text(
					stringResource(R.string.lab_recognize_skipped_hint),
					style = MaterialTheme.typography.bodyMedium,
					color = MaterialTheme.colorScheme.onSurfaceVariant,
				)
				skipped.forEachIndexed { i, line -> SkippedRow(line) { editingSkipped = i } }
			}
		}
	}
	editingSkipped?.let { index ->
		val line = skipped[index]
		ValueEditSheet(
			panelId = panel.id,
			initial = LabValue(id = "recognized", panelId = panel.id, parameterName = line.name, value = null, unit = "", refMin = null, refMax = null),
			knownValues = history,
			panelDates = panelDates,
			references = references,
			catalog = catalog,
			norms = norms,
			onDismiss = { editingSkipped = null },
			blankLine = line.text,
			onSave = { edited, _ ->
				rows.add(
					RecognizedValue(
						name = edited.parameterName, value = edited.value, unit = edited.unit, refMin = edited.refMin, refMax = edited.refMax,
						source = line.text, catalogCode = catalog?.find(edited.parameterName)?.code, comparator = edited.comparator,
						text = edited.text, refWords = edited.refWords, noNorm = edited.noNorm,
					),
				)
				checked.add(true)
				skipped.removeAt(index)
				editingSkipped = null
			},
		)
	}
	editing?.let { index ->
		val source = rows[index]
		ValueEditSheet(
			panelId = panel.id,
			initial = source.toLabValue(panel.id),
			knownValues = history,
			panelDates = panelDates,
			references = references,
			catalog = catalog,
			norms = norms,
			onDismiss = { editing = null },
			blankLine = source.source,
			// Зоны распознанного — его собственные (из уровней бланка или добавленные здесь), в профиль — при «Добавить»
			initialOuter = source.refOuter,
			onSaveZones = { _, _, zones -> rows[index] = rows[index].copy(refOuter = zones.outer) },
			onSave = { edited, _ ->
				rows[index] = rows[index].edited(edited, catalog)
				checked[index] = true
				editing = null
			},
		)
	}
}

/** Нераспознанная строка: пустая галочка и текст бланка; касание (и галочки) открывает правку. */
@Composable
private fun SkippedRow(line: com.example.openhealth.domain.SkippedLine, onEdit: () -> Unit) {
	val colors = MaterialTheme.colorScheme
	Surface(onClick = onEdit, shape = MaterialTheme.shapes.large, color = colors.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
		Row(Modifier.padding(start = 4.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
			Checkbox(checked = false, onCheckedChange = { onEdit() })
			Text(
				line.text,
				style = MaterialTheme.typography.bodyMedium,
				color = colors.onSurfaceVariant,
				modifier = Modifier.weight(1f).padding(start = 4.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
			)
			Icon(Icons.Rounded.Edit, stringResource(R.string.edit), tint = colors.onSurfaceVariant)
		}
	}
}

/** Норма и зоны из уровней бланка. */
private fun RecognizedValue.zones() = ReferenceZones(ReferenceRange(refMin, refMax), refOuter)

/**
 * Зоны распознанных значений для норм профиля: у показателя без своих настораживающих зон (или с зонами из
 * справочника) — зоны из уровней бланка в единице значения.
 */
private fun recognizedZones(values: List<RecognizedValue>, references: ReferenceBook, catalog: ReferenceCatalog?): List<LabReference> =
	values.filter { it.refOuter.isNotEmpty() && it.zones().isValid }.mapNotNull { v ->
		val stored = references.lab(v.name)
		if (stored != null && stored.custom && stored.zones.hasOuterZones) return@mapNotNull null
		LabReference(v.name, v.unit, v.zones().compact(), stored?.code ?: v.catalogCode ?: catalog?.find(v.name)?.code, custom = true)
	}

/** Распознанное значение как значение набора — для формы правки. */
private fun RecognizedValue.toLabValue(panelId: String) = LabValue(
	id = "recognized", panelId = panelId, parameterName = name, value = value, unit = unit, refMin = refMin, refMax = refMax,
	comparator = comparator, text = text, specimen = specimen.code, refWords = refWords, noNorm = noNorm,
)

/** Правка из формы: исходная строка бланка остаётся для сверки; норма бланка словами — только если границы не трогали. */
private fun RecognizedValue.edited(v: LabValue, catalog: ReferenceCatalog?) = copy(
	name = v.parameterName,
	value = v.value,
	unit = v.unit,
	refMin = v.refMin,
	refMax = v.refMax,
	comparator = v.comparator,
	text = v.text,
	catalogCode = catalog?.find(v.parameterName)?.code,
	refText = refText.takeIf { v.refMin == refMin && v.refMax == refMax }.orEmpty(),
	refWords = v.refWords,
	noNorm = v.noNorm,
)

/** Во сколько раз можно уменьшить название и значение, чтобы они встали в одну строку. */
private val INLINE_SCALES = listOf(1f, 0.93f, 0.86f)

private fun androidx.compose.ui.text.TextStyle.scaled(scale: Float) = if (scale == 1f) this else copy(fontSize = fontSize * scale)

@Composable
private fun RecognizedRow(
	value: RecognizedValue,
	/** Оценка: зелёная — норма, цвет зоны — вне нормы, серый кружок — оценить нельзя (нет нормы, незнакомое слово). */
	verdict: com.example.openhealth.domain.LabVerdict,
	checked: Boolean,
	exists: Boolean,
	catalog: ReferenceCatalog?,
	onEdit: () -> Unit,
	onChange: (Boolean) -> Unit,
) {
	val colors = MaterialTheme.colorScheme
	val language = stringResource(R.string.catalog_language)
	// Не нашлось в справочнике — самый близкий вариант, чтобы было видно, что выбрать в правке
	val maybe = remember(value, catalog) {
		if (value.catalogCode != null || catalog == null) null
		else com.example.openhealth.domain.LabNameMatch.suggest(value.name, value.unit, value.specimen, catalog, language, limit = 1).firstOrNull()?.name(language)
	}
	// Раскрыты ли все варианты нормы из бланка (свёрнуто — два первых)
	var open by remember(value) { mutableStateOf(false) }
	val result = resultText(value.value, value.comparator, value.text, value.unit)
	val variants = remember(value.refText) { com.example.openhealth.domain.LabReferenceText.variants(value.refText) }
	val showVariants = variants.size > 1 || (variants.size == 1 && value.refMin == null && value.refMax == null && value.refWords.isEmpty())
	val foldable = showVariants && variants.size > 2
	// Касание карточки — галочка; правка — карандаш и поле вокруг него справа
	Surface(
		checked = checked,
		onCheckedChange = onChange,
		shape = MaterialTheme.shapes.large,
		color = colors.surfaceContainerHigh,
		modifier = Modifier.fillMaxWidth(),
	) {
		Column(Modifier.padding(start = 4.dp, end = 12.dp, top = 4.dp).animateContentSize()) {
				// Первая строка: галочка, название и справа значение с отметкой зоны; длинное значение — строкой ниже,
				// чтобы название не рвалось посреди слова
				val valueView: @Composable (androidx.compose.ui.text.TextStyle) -> Unit = { style ->
					Text(
						result,
						style = style,
						color = zoneColor(verdict.zone),
						textAlign = androidx.compose.ui.text.style.TextAlign.End,
					)
					Spacer(Modifier.width(8.dp))
					Box(Modifier.size(12.dp), contentAlignment = Alignment.Center) {
						if (verdict.zone != null) ZoneMark(verdict.zone, verdict.flag, 12.dp) else ZoneDot(null)
					}
				}
				// Значение рядом с названием, если обоим хватит места: по настоящей ширине текста на этом экране, а не по
				// числу букв. Не хватает немного — обе надписи чуть мельче, чтобы карточка не росла на строку. Название — не больше двух строк, длинное слово в нём («ЛПНП-холестерин») не рвём
				val measurer = rememberTextMeasurer()
				val nameStyle = MaterialTheme.typography.bodyLarge
				val resultStyle = MaterialTheme.typography.titleMediumEmphasized
				BoxWithConstraints(Modifier.fillMaxWidth()) {
					val density = LocalDensity.current
					val room = constraints.maxWidth
					val inline = remember(value.name, result, room, density, nameStyle, resultStyle) {
						INLINE_SCALES.firstOrNull { scale ->
							// Галочка 48, отступы названия 4 и 8, отметка зоны 8 + 12
							val name = nameStyle.scaled(scale)
							val taken = with(density) { 80.dp.roundToPx() } + measurer.measure(result, resultStyle.scaled(scale), maxLines = 1, softWrap = false).size.width
							val forName = room - taken
							val word = value.name.split(' ').maxOf { measurer.measure(it, name, maxLines = 1, softWrap = false).size.width }
							word <= forName && measurer.measure(value.name, name, constraints = Constraints(maxWidth = forName)).lineCount <= 2
						}
					}
					Column {
						Row(verticalAlignment = Alignment.CenterVertically) {
							Checkbox(checked = checked, onCheckedChange = onChange)
							Text(value.name, style = nameStyle.scaled(inline ?: 1f), modifier = Modifier.weight(1f).padding(start = 4.dp, end = 8.dp))
							if (inline != null) valueView(resultStyle.scaled(inline))
						}
						if (inline == null) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) { valueView(resultStyle) }
					}
				}
				// Отступ снизу — у всей строки, чтобы и карандаш не прилипал к краю карточки
				Row(Modifier.height(IntrinsicSize.Min).padding(bottom = 10.dp)) {
				// Ниже — от края галочки: норма, пометки и варианты нормы из бланка
				Column(Modifier.weight(1f).padding(start = 12.dp, end = 4.dp).align(Alignment.CenterVertically), verticalArrangement = Arrangement.spacedBy(2.dp)) {
					val reference = referenceText(value.refMin, value.refMax, value.refWords) ?: stringResource(if (value.noNorm) R.string.labs_no_norm else R.string.lab_recognize_no_norm)
					Text(
						listOfNotNull(
							reference,
							value.refOuter.size.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.lab_recognize_zones, it, it) },
							specimenLabel(value.specimen),
						).joinToString(" · "),
						style = MaterialTheme.typography.bodyMedium,
						color = colors.onSurfaceVariant,
					)
					listOfNotNull(
						stringResource(R.string.lab_recognize_exists).takeIf { exists },
						when {
							value.catalogCode != null -> null
							maybe != null -> stringResource(R.string.lab_recognize_maybe, maybe)
							else -> stringResource(R.string.lab_recognize_not_in_catalog)
						},
					).forEach { Text(it, style = MaterialTheme.typography.labelMedium, color = colors.tertiary) }
					if (showVariants) {
						Column(
							Modifier.padding(top = 4.dp).clip(MaterialTheme.shapes.small)
								.then(if (foldable) Modifier.clickable { open = !open } else Modifier),
							verticalArrangement = Arrangement.spacedBy(2.dp),
						) {
							Row(verticalAlignment = Alignment.CenterVertically) {
								Text(stringResource(R.string.lab_recognize_ref_variants), style = MaterialTheme.typography.labelSmall, color = colors.outline)
								if (foldable) Icon(
									if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
									contentDescription = null,
									tint = colors.outline,
									modifier = Modifier.size(16.dp),
								)
							}
							val shown = if (open) variants else variants.take(2)
							shown.forEach {
								Text("• $it", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, maxLines = if (open) Int.MAX_VALUE else 1, overflow = TextOverflow.Ellipsis)
							}
							if (variants.size > shown.size) {
								Text(stringResource(R.string.lab_recognize_ref_more, variants.size - shown.size), style = MaterialTheme.typography.labelMedium, color = colors.outline)
							}
						}
					}
				}
				// Правка — карандаш и поле вокруг него справа от подробностей
				Box(
					Modifier.fillMaxHeight().widthIn(min = 48.dp).clip(MaterialTheme.shapes.medium)
						.clickable(onClickLabel = stringResource(R.string.edit), onClick = onEdit),
					contentAlignment = Alignment.Center,
				) {
					Icon(Icons.Rounded.Edit, stringResource(R.string.edit), tint = colors.onSurfaceVariant)
				}
			}
		}
	}
}
