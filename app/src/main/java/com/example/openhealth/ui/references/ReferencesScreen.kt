package com.example.openhealth.ui.references

import com.example.openhealth.domain.LabUnits
import com.example.openhealth.domain.UnitText
import com.example.openhealth.ui.common.localized
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.Icons
import com.example.openhealth.ui.common.AppTextField
import com.example.openhealth.domain.Sex
import com.example.openhealth.domain.ProfileKind
import com.example.openhealth.domain.CatalogRules
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import androidx.compose.material3.IconButton
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.app
import com.example.openhealth.domain.BuiltinRecordType
import com.example.openhealth.domain.FieldKind
import com.example.openhealth.domain.LabReference
import com.example.openhealth.domain.LabTrends
import com.example.openhealth.domain.MeasurementReference
import com.example.openhealth.domain.ReferenceBook
import com.example.openhealth.domain.ReferenceKeys
import com.example.openhealth.domain.ReferenceRange
import com.example.openhealth.domain.ReferenceRules
import com.example.openhealth.domain.ReferenceZones
import com.example.openhealth.domain.Zone
import com.example.openhealth.ui.common.BackButton
import com.example.openhealth.ui.common.ContentWidth
import com.example.openhealth.ui.common.EditSheet
import com.example.openhealth.ui.common.SectionHeader
import com.example.openhealth.ui.common.formatAmount
import com.example.openhealth.ui.common.normalizeAmount
import com.example.openhealth.ui.common.rememberDirty
import com.example.openhealth.ui.common.rowColors
import com.example.openhealth.ui.common.zonePalette
import com.example.openhealth.ui.profile.recordIconFor
import com.example.openhealth.ui.profiles.IconBadge
import kotlinx.coroutines.launch
import java.math.BigDecimal

/** Поле измерения, для которого задаётся референс: ключ ([ReferenceKeys.measurement]), подписи и вид. */
private data class MeasureField(val key: String, val typeName: String, val label: String, val unit: String?, val kind: BuiltinRecordType?) {
	/** Подпись строки: у вида из одного поля — название вида, иначе название поля. */
	fun title(single: Boolean): String = if (single) typeName else label
}

/** Открытое окно правки: поле измерения или параметр анализа (`lab` = `null` у нового параметра). */
private sealed interface Editing {
	data class Measure(val field: MeasureField) : Editing
	data class Lab(val lab: LabReference?) : Editing
}

/**
 * Референсные значения профиля: нормы и цели измерений и анализов с необязательными жёлтой и оранжевой зонами.
 * По ним окрашиваются значения, а на графиках сводки и в анализах рисуются зоны. По умолчанию пусто.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ReferencesScreen(profileId: String, onBack: () -> Unit, onCatalog: () -> Unit) {
	val app = LocalContext.current.app
	val scope = rememberCoroutineScope()
	val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
	val repository = remember(profileId) { app.registry.repository(profileId) }

	val bookFlow = remember(repository) { repository.observeReferences() }
	val book by bookFlow.collectAsState(initial = ReferenceBook())
	val typesFlow = remember(repository) { repository.observeRecordTypes(activeOnly = true) }
	val storedTypes by typesFlow.collectAsState(initial = emptyList())
	val types = storedTypes.localized(LocalContext.current)
	val labValuesFlow = remember(repository) { repository.observeLabValues() }
	val labValues by labValuesFlow.collectAsState(initial = emptyList())
	val profileFlow = remember(profileId) { app.registry.profile(profileId) }
	val profile by profileFlow.collectAsState(initial = null)
	val catalog by app.catalog.catalog.collectAsState()
	LaunchedEffect(Unit) { app.catalog.load() }
	var syncState by remember { mutableStateOf<CatalogSync>(CatalogSync.Idle) }

	// Загрузка норм: сначала спросить сервер о новом справочнике (если профиль или другой профиль связан с сервером),
	// затем разложить нормы по полу профиля. Без связи — из того справочника, что уже есть
	val language = stringResource(R.string.catalog_language)
	val normContext = com.example.openhealth.ui.labs.rememberNormContext(profile)
	fun syncCatalog() {
		val context = normContext ?: return
		syncState = CatalogSync.Running
		scope.launch {
			val config = app.sync.configs.value.let { it[profileId] ?: it.values.firstOrNull() }
			val online = config == null || runCatching { app.catalog.update(config.url, config.token) }.isSuccess
			val current = app.catalog.load()
			val next = CatalogRules.apply(book, current, context, language)
			repository.saveReferences(next)
			syncState = CatalogSync.Done(current.version, online)
		}
	}

	// Поля измерений — включённые виды профиля (и свои тоже)
	val groups: List<List<MeasureField>> = types.filter { it.builtinKey != BuiltinRecordType.MEDICATION_INTAKE }.map { type ->
		type.fields.filter { it.kind == FieldKind.NUMBER }.map { MeasureField(ReferenceKeys.measurement(type, it.key), type.name, it.label, it.unit, type.builtinKey) }
	}.filter { it.isNotEmpty() }

	// Параметры анализов: заданные в референсах и те, что уже встречались в анализах профиля
	val labs: List<LabReference> = remember(book, labValues, catalog) {
		val seen = LabTrends.parameterNames(labValues).filter { CatalogRules.findLab(book, it, catalog) == null }
			.map { name -> LabReference(name, labValues.lastOrNull { ReferenceKeys.sameLab(it.parameterName, name) }?.unit.orEmpty()) }
		(book.labs + seen).sortedBy { it.name.lowercase() }
	}

	var editing by remember { mutableStateOf<Editing?>(null) }
	fun save(next: ReferenceBook) {
		scope.launch { repository.saveReferences(next) }
		editing = null
	}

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
			PrimaryTabRow(selectedTabIndex = pager.currentPage, containerColor = com.example.openhealth.ui.common.topBarTabsColor(scrollBehavior)) {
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
								stringResource(R.string.references_hint),
								style = MaterialTheme.typography.bodySmall,
								color = MaterialTheme.colorScheme.onSurfaceVariant,
								modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
							)
						}
						item(key = "sync") {
							CatalogSyncRow(profile?.kind ?: ProfileKind.HUMAN, profile?.sex ?: Sex.UNSPECIFIED, syncState, catalog.version) { syncCatalog() }
						}
						item(key = "catalog") {
							SegmentedListItem(
								onClick = onCatalog,
								modifier = Modifier.padding(bottom = 8.dp),
								shapes = ListItemDefaults.segmentedShapes(0, 1),
								colors = rowColors(),
								leadingContent = { IconBadge(Icons.AutoMirrored.Filled.MenuBook) },
								trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
								supportingContent = { Text(stringResource(R.string.catalog_row_hint)) },
							) { Text(stringResource(R.string.catalog_title), style = MaterialTheme.typography.titleMedium) }
						}
						if (page == 0) {
							measurementItems(groups, book) { editing = Editing.Measure(it) }
						} else {
							labItems(labs, onAdd = { editing = Editing.Lab(null) }) { editing = Editing.Lab(it) }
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
			val stored = book.measurements[field.key]
			ZonesSheet(
				title = if (field.label == field.typeName) field.typeName else "${field.typeName} · ${field.label}",
				name = null,
				unit = field.unit,
				unitEditable = false,
				initial = stored?.zones,
				canDelete = stored != null,
				onDelete = { save(ReferenceRules.withMeasurement(book, field.key, null)) },
				onDismiss = { editing = null },
				onSave = { _, _, zones ->
					// Пустая норма — убрать запись: поле снова «Не задано»
					save(ReferenceRules.withMeasurement(book, field.key, zones.takeUnless { it.isEmpty }?.let { MeasurementReference(it, custom = true) }))
				},
			)
		}
		is Editing.Lab -> {
			val lab = open.lab
			val stored = lab?.let { book.lab(it.name) }
			ZonesSheet(
				title = lab?.name ?: stringResource(R.string.references_lab_new),
				name = if (lab == null) "" else null,
				unit = lab?.unit.orEmpty(),
				unitEditable = true,
				initial = stored?.zones,
				canDelete = stored != null,
				onDelete = { save(ReferenceRules.withLab(book, lab!!.name, null)) },
				onDismiss = { editing = null },
				onSave = { name, unit, zones ->
					val itemName = name ?: lab!!.name
					save(ReferenceRules.withLab(book, itemName, LabReference(itemName, unit.orEmpty(), zones, stored?.code, custom = true)))
				},
			)
		}
	}
}

/** Состояние загрузки норм из справочника. */
private sealed interface CatalogSync {
	data object Idle : CatalogSync
	data object Running : CatalogSync
	/** Готово: версия справочника и удалось ли спросить сервер. */
	data class Done(val version: Int, val online: Boolean) : CatalogSync
}

/**
 * Загрузка норм из справочника: подпись и кнопка синхронизации. Без пола или у животного кнопка серая, а подпись
 * объясняет почему.
 */
@Composable
private fun CatalogSyncRow(kind: ProfileKind, sex: Sex, state: CatalogSync, version: Int, onSync: () -> Unit) {
	val enabled = kind == ProfileKind.HUMAN && sex != Sex.UNSPECIFIED && state != CatalogSync.Running
	Surface(Modifier.fillMaxWidth().padding(bottom = 8.dp), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
		Row(Modifier.padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
			Column(Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
				Text(stringResource(R.string.references_sync), style = MaterialTheme.typography.titleMedium)
				val note = when {
					kind == ProfileKind.ANIMAL -> stringResource(R.string.references_sync_animal)
					sex == Sex.UNSPECIFIED -> stringResource(R.string.references_sync_need_sex)
					state is CatalogSync.Done && state.online -> stringResource(R.string.references_sync_done, state.version)
					state is CatalogSync.Done -> stringResource(R.string.references_sync_offline, state.version)
					else -> stringResource(R.string.references_sync_hint)
				}
				Text(
					note,
					style = MaterialTheme.typography.bodySmall,
					color = if (kind == ProfileKind.HUMAN && sex == Sex.UNSPECIFIED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
				)
			}
			Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
				if (state == CatalogSync.Running) {
					CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.5.dp)
				} else {
					FilledTonalIconButton(onClick = onSync, enabled = enabled) {
						Icon(Icons.Default.Sync, contentDescription = stringResource(R.string.references_sync))
					}
				}
			}
		}
	}
}

/** Вкладка «Измерения»: секция на вид, строка на числовое поле. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun LazyListScope.measurementItems(groups: List<List<MeasureField>>, book: ReferenceBook, onEdit: (MeasureField) -> Unit) {
	if (groups.isEmpty()) {
		item {
			Text(
				stringResource(R.string.references_empty_measurements),
				style = MaterialTheme.typography.bodyMedium,
				color = MaterialTheme.colorScheme.onSurfaceVariant,
				modifier = Modifier.padding(16.dp),
			)
		}
		return
	}
	groups.forEach { fields ->
		val single = fields.size == 1
		item(key = "h-" + fields.first().key) { SectionHeader(fields.first().typeName) }
		fields.forEachIndexed { index, field ->
			item(key = field.key) {
				SegmentedListItem(
					onClick = { onEdit(field) },
					shapes = ListItemDefaults.segmentedShapes(index, fields.size),
					colors = rowColors(),
					leadingContent = { IconBadge(recordIconFor(field.kind)) },
					supportingContent = { ZonesSummary(book.measurement(field.key), field.unit) },
				) { Text(field.title(single), style = MaterialTheme.typography.titleMedium) }
			}
		}
	}
}

/** Вкладка «Анализы»: кнопка добавления и параметры по алфавиту. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun LazyListScope.labItems(labs: List<LabReference>, onAdd: () -> Unit, onEdit: (LabReference) -> Unit) {
	item(key = "add") {
		SegmentedListItem(
			onClick = onAdd,
			shapes = ListItemDefaults.segmentedShapes(0, 1),
			colors = rowColors(),
			leadingContent = { IconBadge(Icons.Default.Add) },
		) { Text(stringResource(R.string.references_add_lab), style = MaterialTheme.typography.titleMedium) }
	}
	if (labs.isEmpty()) return
	item(key = "labs-h") { SectionHeader(stringResource(R.string.references_tab_labs)) }
	labs.forEachIndexed { index, lab ->
		item(key = "lab-" + lab.name.lowercase()) {
			SegmentedListItem(
				onClick = { onEdit(lab) },
				shapes = ListItemDefaults.segmentedShapes(index, labs.size),
				colors = rowColors(),
				leadingContent = { IconBadge(Icons.Default.Science) },
				supportingContent = { ZonesSummary(lab.zones.takeUnless { it.isEmpty }, lab.unit.ifBlank { null }) },
			) { Text(lab.name, style = MaterialTheme.typography.titleMedium) }
		}
	}
}

/** Подпись строки: норма с единицей, ниже — настораживающие зоны, если заданы. */
/** Настораживающие зоны одной строкой: «зона 1: 90 – 129 · зона 2: …». */
@Composable
internal fun outerZonesText(zones: ReferenceZones): String {
	val parts = zones.effective.withIndex().filter { !zones.outer[it.index].isEmpty }.map { (i, r) -> i + 1 to rangeText(r, null) }
	val context = androidx.compose.ui.platform.LocalContext.current
	return parts.joinToString(" · ") { (n, text) -> context.getString(R.string.references_zone_short, n, text) }
}

@Composable
private fun ZonesSummary(zones: ReferenceZones?, unit: String?) {
	Column {
		Text(rangeText(zones?.green, unit))
		if (zones != null && zones.hasOuterZones) {
			Text(
				outerZonesText(zones),
				style = MaterialTheme.typography.bodySmall,
				color = MaterialTheme.colorScheme.onSurfaceVariant,
			)
		}
	}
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
	return listOfNotNull(text, unit?.let { UnitText.display(it) }).joinToString(" ")
}

private fun String.toAmount(): BigDecimal? = normalizeAmount(this).toBigDecimalOrNull()

/** Поля одной зоны: «от» и «до». */
internal class RangeInput(range: ReferenceRange?) {
	var min by mutableStateOf(formatAmount(range?.min))
	var max by mutableStateOf(formatAmount(range?.max))
	val minOk get() = min.isBlank() || min.toAmount() != null
	val maxOk get() = max.isBlank() || max.toAmount() != null
	val range get() = ReferenceRange(min.toAmount(), max.toAmount())
	val ok get() = minOk && maxOk && range.isValid
}

/**
 * Окно референса: у нового параметра анализа — название ([name] не `null`), у анализа — единица ([unit] не `null` и
 * правится, у измерения — только подпись), норма и по желанию жёлтая и оранжевая зоны.
 */
@Composable
private fun ZonesSheet(
	title: String,
	name: String?,
	unit: String?,
	/** Единицу анализа можно править; у измерения она задана видом записи и только показывается. */
	unitEditable: Boolean,
	initial: ReferenceZones?,
	canDelete: Boolean,
	onDelete: () -> Unit,
	onDismiss: () -> Unit,
	onSave: (name: String?, unit: String?, zones: ReferenceZones) -> Unit,
) {
	var nameText by remember { mutableStateOf(name.orEmpty()) }
	// Хранится единица в исходном написании, в поле — на языке интерфейса
	var unitText by remember { mutableStateOf(UnitText.display(unit.orEmpty())) }
	val green = remember { RangeInput(initial?.green) }
	// Настораживающие зоны изнутри наружу; добавляются по одной, сколько угодно
	val outer = remember { (initial?.outer.orEmpty()).map { RangeInput(it) }.toMutableStateList() }
	val zones = ReferenceZones(green.range, outer.map { it.range })
	val fieldsOk = green.ok && outer.all { it.ok }
	val nested = !fieldsOk || zones.isValid
	EditSheet(
		title = title,
		saveLabel = stringResource(R.string.save),
		saveEnabled = fieldsOk && nested && (name == null || nameText.isNotBlank()),
		onDismiss = onDismiss,
		onSave = { onSave(name?.let { nameText.trim() }, UnitText.stored(unitText.trim(), listOfNotNull(unit) + LabUnits.choices(null)), zones.compact()) },
		dirty = rememberDirty(nameText, unitText, green.min, green.max, outer.map { it.min to it.max }),
		extraAction = if (canDelete) stringResource(R.string.references_delete) to onDelete else null,
	) {
		if (name != null) {
			AppTextField(
				value = nameText,
				onValueChange = { nameText = it },
				singleLine = true,
				icon = Icons.Rounded.Science,
				label = { Text(stringResource(R.string.labs_param)) },
				modifier = Modifier.fillMaxWidth(),
			)
		}
		if (!unitEditable) {
			unit?.let { Text(stringResource(R.string.references_unit, UnitText.display(it)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
		} else {
			AppTextField(
				value = unitText,
				onValueChange = { unitText = it },
				singleLine = true,
				label = { Text(stringResource(R.string.labs_unit)) },
				modifier = Modifier.fillMaxWidth(),
			)
		}
		ZoneFields(stringResource(R.string.references_green), zonePalette().green, green)
		OuterZonesEditor(outer, nested, stringResource(R.string.references_zones_hint))
	}
}

/**
 * Настораживающие зоны вокруг нормы: «Зона 1», «Зона 2»… с цветной точкой (от жёлтого к красному по номеру) и кнопкой
 * удаления; «Добавить зону» — следующую снаружи. [nested] — зоны вложены правильно; [hint] — подсказка под зонами.
 */
@Composable
internal fun OuterZonesEditor(outer: SnapshotStateList<RangeInput>, nested: Boolean, hint: String) {
	val palette = zonePalette()
	val haptics = com.example.openhealth.ui.common.rememberHaptics()
	// Перестановка зон (если распозналось не в том порядке): ручка слева, когда зон две и больше. Шаг — расстояние
	// между верхами соседних зон: зоны меняются местами, когда перетаскиваемая сдвинулась больше чем на полшага
	var dragging by remember { mutableStateOf<RangeInput?>(null) }
	var dragOffset by remember { mutableFloatStateOf(0f) }
	val tops = remember { mutableStateMapOf<RangeInput, Float>() }
	outer.forEachIndexed { i, input ->
		key(input) {
			val isDragged = dragging === input
			Box(
				Modifier
					.onGloballyPositioned { tops[input] = it.positionInParent().y }
					.zIndex(if (isDragged) 1f else 0f)
					.offset { IntOffset(0, if (isDragged) dragOffset.roundToInt() else 0) }
					.graphicsLayer { alpha = if (isDragged) 0.9f else 1f },
			) {
				ZoneFields(
					stringResource(R.string.references_zone_n, i + 1),
					palette.outer(i + 1, outer.size),
					input,
					onRemove = { outer.removeAt(i) },
					dragHandle = if (outer.size < 2) null else Modifier.pointerInput(input) {
						detectDragGestures(
							onDragStart = { haptics.longPress(); dragging = input; dragOffset = 0f },
							onDragEnd = { dragging = null; dragOffset = 0f },
							onDragCancel = { dragging = null; dragOffset = 0f },
							onDrag = { change, amount ->
								change.consume()
								dragOffset += amount.y
								val at = outer.indexOf(input)
								val here = tops[input] ?: return@detectDragGestures
								val below = outer.getOrNull(at + 1)?.let { tops[it] }
								val above = outer.getOrNull(at - 1)?.let { tops[it] }
								if (below != null && dragOffset > (below - here) / 2) {
									outer.add(at + 1, outer.removeAt(at))
									dragOffset -= below - here
									haptics.tick()
								} else if (above != null && dragOffset < -(here - above) / 2) {
									outer.add(at - 1, outer.removeAt(at))
									dragOffset += here - above
									haptics.tick()
								}
							},
						)
					},
				)
			}
		}
	}
	if (outer.isNotEmpty()) {
		Text(
			if (nested) hint else stringResource(R.string.references_zones_error),
			style = MaterialTheme.typography.bodySmall,
			color = if (nested) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
		)
	}
	TextButton(onClick = { outer.add(RangeInput(null)) }, shapes = ButtonDefaults.shapes()) {
		Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
		Spacer(Modifier.width(8.dp))
		Text(stringResource(R.string.references_add_zone))
	}
}

/** Подпись зоны с цветной точкой и два поля: «от» и «до». */
@Composable
private fun ZoneFields(label: String, color: Color, input: RangeInput, onRemove: (() -> Unit)? = null, dragHandle: Modifier? = null) {
	Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
		Row(Modifier.fillMaxWidth().heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
			if (dragHandle != null) {
				Icon(
					com.example.openhealth.ui.common.ActionIcons.dragHandle,
					contentDescription = stringResource(R.string.references_zone_drag),
					tint = MaterialTheme.colorScheme.onSurfaceVariant,
					modifier = Modifier.size(32.dp).then(dragHandle).padding(4.dp),
				)
				Spacer(Modifier.width(4.dp))
			}
			Box(Modifier.size(10.dp).clip(CircleShape).background(color))
			Spacer(Modifier.width(8.dp))
			Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
			if (onRemove != null) {
				IconButton(onClick = onRemove, modifier = Modifier.size(32.dp)) {
					Icon(Icons.Default.Close, stringResource(R.string.references_zone_remove), modifier = Modifier.size(18.dp))
				}
			}
		}
		Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
			AppTextField(
				value = input.min,
				onValueChange = { input.min = it },
				singleLine = true,
				isError = !input.minOk || !input.range.isValid,
				keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
				label = { Text(stringResource(R.string.references_min)) },
				modifier = Modifier.weight(1f),
			)
			AppTextField(
				value = input.max,
				onValueChange = { input.max = it },
				singleLine = true,
				isError = !input.maxOk || !input.range.isValid,
				supportingText = if (!input.range.isValid) ({ Text(stringResource(R.string.labs_ref_error)) }) else null,
				keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
				label = { Text(stringResource(R.string.references_max)) },
				modifier = Modifier.weight(1f),
			)
		}
	}
}

/** Строка «Референсные значения» в настройках профиля: ведёт на [ReferencesScreen]. */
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
