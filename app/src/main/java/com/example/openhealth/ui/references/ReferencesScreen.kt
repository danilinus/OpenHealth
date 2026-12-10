package com.example.openhealth.ui.references

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.app
import com.example.openhealth.domain.BuiltinRecordType
import com.example.openhealth.domain.BuiltinRecordTypes
import com.example.openhealth.domain.BuiltinReferences
import com.example.openhealth.domain.FieldKind
import com.example.openhealth.domain.LabReference
import com.example.openhealth.domain.LabTrends
import com.example.openhealth.domain.ReferenceBook
import com.example.openhealth.domain.ReferenceKeys
import com.example.openhealth.domain.ReferenceRange
import com.example.openhealth.domain.ReferenceRules
import com.example.openhealth.ui.common.BackButton
import com.example.openhealth.ui.common.ContentWidth
import com.example.openhealth.ui.common.EditSheet
import com.example.openhealth.ui.common.SectionHeader
import com.example.openhealth.ui.common.formatAmount
import com.example.openhealth.ui.common.normalizeAmount
import com.example.openhealth.ui.common.rememberDirty
import com.example.openhealth.ui.common.rowColors
import com.example.openhealth.ui.profile.recordIconFor
import com.example.openhealth.ui.profiles.IconBadge
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import java.math.BigDecimal

/** Поле измерения, для которого задаётся референс: ключ ([ReferenceKeys.measurement]), подписи и вид. */
private data class MeasureField(val key: String, val typeName: String, val label: String, val unit: String?, val kind: BuiltinRecordType?) {
	/** Подпись строки: у вида из одного поля — название вида, иначе «Давление · Систолическое». */
	fun title(single: Boolean): String = if (single) typeName else label
}

/** Открытое окно правки: поле измерения или параметр анализа (`lab` = `null` у нового параметра). */
private sealed interface Editing {
	data class Measure(val field: MeasureField) : Editing
	data class Lab(val lab: LabReference?) : Editing
}

/**
 * Референсные значения: нормы и целевые диапазоны измерений и анализов. По ним на графиках сводки и в анализах рисуется
 * зелёная зона. [profileId] = `null` — уровень приложения (Настройки): правки поверх встроенных значений для всех
 * профилей. С профилем — свои границы профиля; незаданные берутся из настроек приложения.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ReferencesScreen(profileId: String?, onBack: () -> Unit) {
	val app = LocalContext.current.app
	val scope = rememberCoroutineScope()
	val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
	val repository = remember(profileId) { profileId?.let { app.registry.repository(it) } }

	val appOverrides by app.settings.references.collectAsState(initial = ReferenceBook())
	val ownFlow = remember(repository) { repository?.observeReferences() ?: flowOf(ReferenceBook()) }
	val own by ownFlow.collectAsState(initial = ReferenceBook())
	val typesFlow = remember(repository) { repository?.observeRecordTypes(activeOnly = true) ?: flowOf(emptyList()) }
	val types by typesFlow.collectAsState(initial = emptyList())
	val labValuesFlow = remember(repository) { repository?.observeLabValues() ?: flowOf(emptyList()) }
	val labValues by labValuesFlow.collectAsState(initial = emptyList())

	val appBook = remember(appOverrides) { ReferenceRules.app(BuiltinReferences.book, appOverrides) }
	val book = if (profileId == null) appBook else remember(appBook, own) { ReferenceRules.profile(appBook, own) }

	// Поля измерений: в настройках — все встроенные виды, в профиле — его включённые виды (и свои тоже)
	val groups: List<List<MeasureField>> = if (profileId == null) {
		BuiltinRecordTypes.templates.filter { it.key != BuiltinRecordType.MEDICATION_INTAKE }.map { template ->
			template.fields.filter { it.kind == FieldKind.NUMBER }.map { MeasureField(ReferenceKeys.builtin(template.key, it.key), template.name, it.label, it.unit, template.key) }
		}
	} else {
		types.filter { it.builtinKey != BuiltinRecordType.MEDICATION_INTAKE }.map { type ->
			type.fields.filter { it.kind == FieldKind.NUMBER }.map { MeasureField(ReferenceKeys.measurement(type, it.key), type.name, it.label, it.unit, type.builtinKey) }
		}
	}.filter { it.isNotEmpty() }

	// Параметры анализов: из справочника, а в профиле ещё и те, что уже встречались в его анализах
	val labs: List<LabReference> = remember(book, labValues) {
		val known = book.labs
		val seen = LabTrends.parameterNames(labValues).filter { name -> known.none { ReferenceKeys.sameLab(it.name, name) } }
			.map { name -> LabReference(name, labValues.lastOrNull { ReferenceKeys.sameLab(it.parameterName, name) }?.unit.orEmpty()) }
		(known + seen).sortedBy { it.name.lowercase() }
	}

	var editing by remember { mutableStateOf<Editing?>(null) }

	fun saveOwn(next: ReferenceBook) {
		scope.launch { if (repository != null) repository.saveReferences(next) else app.settings.setReferences(next) }
	}
	val ownBook = if (profileId == null) appOverrides else own

	Scaffold(
		modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
		topBar = {
			LargeFlexibleTopAppBar(
				title = { Text(stringResource(R.string.references_title)) },
				navigationIcon = { BackButton(onBack) },
				scrollBehavior = scrollBehavior,
			)
		},
		containerColor = MaterialTheme.colorScheme.background,
	) { padding ->
		val pager = rememberPagerState { 2 }
		Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
			PrimaryTabRow(selectedTabIndex = pager.currentPage, containerColor = MaterialTheme.colorScheme.background) {
				listOf(R.string.references_tab_measurements, R.string.references_tab_labs).forEachIndexed { index, label ->
					Tab(
						selected = pager.currentPage == index,
						onClick = { scope.launch { pager.animateScrollToPage(index) } },
						text = { Text(stringResource(label)) },
					)
				}
			}
			HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth()) { page ->
				ContentWidth(Modifier.fillMaxSize()) {
					LazyColumn(
						Modifier.fillMaxSize(),
						contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, padding.calculateBottomPadding() + 32.dp),
						verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
					) {
						item {
							Text(
								stringResource(if (profileId == null) R.string.references_hint_app else R.string.references_hint_profile),
								style = MaterialTheme.typography.bodySmall,
								color = MaterialTheme.colorScheme.onSurfaceVariant,
								modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
							)
						}
						if (page == 0) {
							measurementItems(groups, book, appBook, ownBook, profileId != null) { editing = Editing.Measure(it) }
						} else {
							labItems(labs, appBook, ownBook, profileId != null, onAdd = { editing = Editing.Lab(null) }) { editing = Editing.Lab(it) }
						}
					}
				}
			}
		}
	}

	when (val open = editing) {
		null -> Unit
		is Editing.Measure -> {
			val field = open.field
			val stored = ownBook.measurements[field.key]
			RangeSheet(
				title = if (field.label == field.typeName) field.typeName else "${field.typeName} · ${field.label}",
				unit = field.unit,
				initial = stored ?: if (profileId == null) appBook.measurements[field.key] else null,
				// Чем закончится «пусто»: в профиле — значениями приложения, в настройках — встроенными
				fallback = if (profileId == null) BuiltinReferences.book.measurement(field.key) else appBook.measurement(field.key),
				fallbackLabel = if (profileId == null) R.string.references_builtin else R.string.references_from_app,
				canReset = stored != null,
				onReset = { saveOwn(ReferenceRules.withMeasurement(ownBook, field.key, null)); editing = null },
				onDismiss = { editing = null },
				onSave = { range ->
					// В профиле пустые границы ничего не перекрывают; в настройках пустое значение стирает встроенное
					val value = if (profileId != null && range.isEmpty) null else range
					saveOwn(ReferenceRules.withMeasurement(ownBook, field.key, value))
					editing = null
				},
			)
		}
		is Editing.Lab -> {
			val lab = open.lab
			val stored = lab?.let { ownBook.lab(it.name) }
			val base = lab?.let { (if (profileId == null) BuiltinReferences.book else appBook).lab(it.name) }
			LabSheet(
				initial = if (profileId == null) lab else stored ?: lab?.copy(range = ReferenceRange()),
				fallback = base?.range,
				fallbackLabel = if (profileId == null) R.string.references_builtin else R.string.references_from_app,
				canReset = stored != null,
				resetIsDelete = stored != null && base == null,
				onReset = { saveOwn(ReferenceRules.withLab(ownBook, lab!!.name, null)); editing = null },
				onDismiss = { editing = null },
				onSave = { item ->
					val cleared = profileId != null && item.range.isEmpty && item.unit.isBlank() && base != null
					saveOwn(ReferenceRules.withLab(ownBook, lab?.name ?: item.name, item.takeUnless { cleared }))
					editing = null
				},
			)
		}
	}
}

/** Вкладка «Измерения»: секция на вид, строка на числовое поле. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun LazyListScope.measurementItems(
	groups: List<List<MeasureField>>,
	book: ReferenceBook,
	appBook: ReferenceBook,
	ownBook: ReferenceBook,
	inProfile: Boolean,
	onEdit: (MeasureField) -> Unit,
) {
	if (groups.isEmpty()) {
		item { EmptyNote(R.string.references_empty_measurements) }
		return
	}
	groups.forEach { fields ->
		val single = fields.size == 1
		item(key = "h-" + fields.first().key) { SectionHeader(fields.first().typeName) }
		fields.forEachIndexed { index, field ->
			item(key = field.key) {
				val range = book.measurement(field.key)
				// В профиле видно, откуда граница: своя или из настроек приложения
				val inherited = inProfile && ownBook.measurements[field.key] == null && appBook.measurement(field.key) != null
				SegmentedListItem(
					onClick = { onEdit(field) },
					shapes = ListItemDefaults.segmentedShapes(index, fields.size),
					colors = rowColors(),
					leadingContent = { IconBadge(recordIconFor(field.kind)) },
					supportingContent = {
						Text(
							listOfNotNull(
								rangeText(range, field.unit),
								stringResource(R.string.references_inherited).takeIf { inherited },
							).joinToString(" · "),
						)
					},
				) { Text(field.title(single), style = MaterialTheme.typography.titleMedium) }
			}
		}
	}
}

/** Вкладка «Анализы»: параметры по алфавиту и кнопка добавления своего параметра. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun LazyListScope.labItems(
	labs: List<LabReference>,
	appBook: ReferenceBook,
	ownBook: ReferenceBook,
	inProfile: Boolean,
	onAdd: () -> Unit,
	onEdit: (LabReference) -> Unit,
) {
	item(key = "add") {
		SegmentedListItem(
			onClick = onAdd,
			shapes = ListItemDefaults.segmentedShapes(0, 1),
			colors = rowColors(),
			leadingContent = { IconBadge(Icons.Default.Add) },
		) { Text(stringResource(R.string.references_add_lab), style = MaterialTheme.typography.titleMedium) }
	}
	item(key = "labs-h") { SectionHeader(stringResource(R.string.references_tab_labs)) }
	labs.forEachIndexed { index, lab ->
		item(key = "lab-" + lab.name.lowercase()) {
			val inherited = inProfile && ownBook.lab(lab.name) == null && appBook.lab(lab.name)?.range?.isEmpty == false
			SegmentedListItem(
				onClick = { onEdit(lab) },
				shapes = ListItemDefaults.segmentedShapes(index, labs.size),
				colors = rowColors(),
				leadingContent = { IconBadge(Icons.Default.Science) },
				supportingContent = {
					Text(listOfNotNull(rangeText(lab.range.takeUnless { it.isEmpty }, lab.unit.ifBlank { null }), stringResource(R.string.references_inherited).takeIf { inherited }).joinToString(" · "))
				},
			) { Text(lab.name, style = MaterialTheme.typography.titleMedium) }
		}
	}
}

@Composable
private fun EmptyNote(text: Int) {
	Text(
		stringResource(text),
		style = MaterialTheme.typography.bodyMedium,
		color = MaterialTheme.colorScheme.onSurfaceVariant,
		modifier = Modifier.padding(16.dp),
	)
}

/** «60 – 100 уд/мин», «от 8000 шагов», «до 5,2 ммоль/л» или «Не задано». */
@Composable
internal fun rangeText(range: ReferenceRange?, unit: String?): String {
	val min = range?.min
	val max = range?.max
	val text = when {
		min != null && max != null -> stringResource(R.string.labs_range_both, formatAmount(min), formatAmount(max))
		min != null -> stringResource(R.string.labs_range_min, formatAmount(min))
		max != null -> stringResource(R.string.labs_range_max, formatAmount(max))
		else -> return stringResource(R.string.references_not_set)
	}
	return listOfNotNull(text, unit).joinToString(" ")
}

/** Две границы: «от» и «до». Пустое поле — граница не задана. */
@Composable
private fun RangeFields(min: String, max: String, onMin: (String) -> Unit, onMax: (String) -> Unit, orderOk: Boolean, minOk: Boolean, maxOk: Boolean) {
	Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
		OutlinedTextField(
			value = min,
			onValueChange = onMin,
			singleLine = true,
			isError = !minOk || !orderOk,
			keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
			label = { Text(stringResource(R.string.references_min)) },
			modifier = Modifier.weight(1f),
		)
		OutlinedTextField(
			value = max,
			onValueChange = onMax,
			singleLine = true,
			isError = !maxOk || !orderOk,
			supportingText = if (!orderOk) ({ Text(stringResource(R.string.labs_ref_error)) }) else null,
			keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
			label = { Text(stringResource(R.string.references_max)) },
			modifier = Modifier.weight(1f),
		)
	}
}

private fun String.toAmount(): BigDecimal? = normalizeAmount(this).toBigDecimalOrNull()

/** Подсказка, что будет при пустых полях: значения уровня ниже. */
@Composable
private fun FallbackNote(fallback: ReferenceRange?, unit: String?, label: Int) {
	if (fallback == null || fallback.isEmpty) return
	Text(
		stringResource(label, rangeText(fallback, unit)),
		style = MaterialTheme.typography.bodySmall,
		color = MaterialTheme.colorScheme.onSurfaceVariant,
	)
}

/** Окно правки диапазона поля измерения. «Сбросить» убирает свою правку: снова действует уровень ниже. */
@Composable
private fun RangeSheet(
	title: String,
	unit: String?,
	initial: ReferenceRange?,
	fallback: ReferenceRange?,
	fallbackLabel: Int,
	canReset: Boolean,
	onReset: () -> Unit,
	onDismiss: () -> Unit,
	onSave: (ReferenceRange) -> Unit,
) {
	var min by remember { mutableStateOf(formatAmount(initial?.min)) }
	var max by remember { mutableStateOf(formatAmount(initial?.max)) }
	val parsedMin = min.toAmount()
	val parsedMax = max.toAmount()
	val minOk = min.isBlank() || parsedMin != null
	val maxOk = max.isBlank() || parsedMax != null
	val orderOk = parsedMin == null || parsedMax == null || parsedMin <= parsedMax
	EditSheet(
		title = title,
		saveLabel = stringResource(R.string.save),
		saveEnabled = minOk && maxOk && orderOk,
		onDismiss = onDismiss,
		onSave = { onSave(ReferenceRange(parsedMin, parsedMax)) },
		dirty = rememberDirty(min, max),
		extraAction = if (canReset) stringResource(R.string.references_reset) to onReset else null,
	) {
		unit?.let { Text(stringResource(R.string.references_unit, it), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
		RangeFields(min, max, { min = it }, { max = it }, orderOk, minOk, maxOk)
		FallbackNote(fallback, unit, fallbackLabel)
	}
}

/** Окно параметра анализа: название (у нового), единица и границы. Свой параметр без встроенного можно удалить. */
@Composable
private fun LabSheet(
	initial: LabReference?,
	fallback: ReferenceRange?,
	fallbackLabel: Int,
	canReset: Boolean,
	resetIsDelete: Boolean,
	onReset: () -> Unit,
	onDismiss: () -> Unit,
	onSave: (LabReference) -> Unit,
) {
	var name by remember { mutableStateOf(initial?.name.orEmpty()) }
	var unit by remember { mutableStateOf(initial?.unit.orEmpty()) }
	var min by remember { mutableStateOf(formatAmount(initial?.range?.min)) }
	var max by remember { mutableStateOf(formatAmount(initial?.range?.max)) }
	val parsedMin = min.toAmount()
	val parsedMax = max.toAmount()
	val minOk = min.isBlank() || parsedMin != null
	val maxOk = max.isBlank() || parsedMax != null
	val orderOk = parsedMin == null || parsedMax == null || parsedMin <= parsedMax
	EditSheet(
		title = initial?.name ?: stringResource(R.string.references_lab_new),
		saveLabel = stringResource(R.string.save),
		saveEnabled = name.isNotBlank() && minOk && maxOk && orderOk,
		onDismiss = onDismiss,
		onSave = { onSave(LabReference(name.trim(), unit.trim(), ReferenceRange(parsedMin, parsedMax))) },
		dirty = rememberDirty(name, unit, min, max),
		extraAction = if (canReset) stringResource(if (resetIsDelete) R.string.references_delete else R.string.references_reset) to onReset else null,
	) {
		if (initial == null) {
			OutlinedTextField(
				value = name,
				onValueChange = { name = it },
				singleLine = true,
				label = { Text(stringResource(R.string.labs_param)) },
				modifier = Modifier.fillMaxWidth(),
			)
		}
		OutlinedTextField(
			value = unit,
			onValueChange = { unit = it },
			singleLine = true,
			label = { Text(stringResource(R.string.labs_unit)) },
			modifier = Modifier.fillMaxWidth(),
		)
		RangeFields(min, max, { min = it }, { max = it }, orderOk, minOk, maxOk)
		FallbackNote(fallback, unit.ifBlank { null }, fallbackLabel)
	}
}

/** Строка «Референсные значения» в настройках и в профиле: ведёт на [ReferencesScreen]. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ReferencesRow(index: Int, count: Int, onClick: () -> Unit) {
	SegmentedListItem(
		onClick = onClick,
		shapes = ListItemDefaults.segmentedShapes(index, count),
		colors = rowColors(),
		leadingContent = { IconBadge(Icons.Default.Science) },
		supportingContent = { Text(stringResource(R.string.references_row_hint)) },
		trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
	) { Text(stringResource(R.string.references_title), style = MaterialTheme.typography.titleMedium) }
}
