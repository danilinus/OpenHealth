@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.labs

import com.example.openhealth.ui.common.tabTransition
import androidx.compose.ui.draw.rotate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.height
import androidx.compose.material3.VerticalDivider
import com.example.openhealth.ui.common.formatFullDate
import androidx.compose.runtime.Stable
import com.example.openhealth.domain.LabStats
import com.example.openhealth.domain.LabQualitative
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Tab
import androidx.compose.material3.PrimaryTabRow
import com.example.openhealth.domain.CatalogLab
import com.example.openhealth.app
import com.example.openhealth.domain.ReferenceCatalog
import com.example.openhealth.domain.CatalogRules
import com.example.openhealth.domain.Zone
import com.example.openhealth.domain.ReferenceZones
import com.example.openhealth.domain.ReferenceBook
import com.example.openhealth.domain.LabZones
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.data.HealthRepository
import com.example.openhealth.domain.LabFlag
import com.example.openhealth.domain.LabPanel
import com.example.openhealth.domain.LabTrends
import com.example.openhealth.domain.LabValue
import com.example.openhealth.domain.LabVerdict
import com.example.openhealth.domain.LabReference
import com.example.openhealth.domain.ReferenceRules
import com.example.openhealth.ui.common.ActionIcons
import com.example.openhealth.ui.common.ActionMenu
import com.example.openhealth.ui.common.ConfirmDialog
import com.example.openhealth.ui.common.ContentWidth
import com.example.openhealth.ui.common.EmptyState
import com.example.openhealth.ui.common.ItemIcon
import com.example.openhealth.ui.common.LoadingPane
import com.example.openhealth.ui.common.MenuAction
import com.example.openhealth.ui.common.SectionHeader
import com.example.openhealth.ui.common.TooltipIconButton
import com.example.openhealth.ui.common.formatAmount
import com.example.openhealth.ui.common.formatDate
import com.example.openhealth.ui.common.listPadding
import com.example.openhealth.ui.common.rememberHaptics
import com.example.openhealth.ui.common.rowColors
import kotlinx.coroutines.launch

/** Открытая форма набора: `panel` = `null` — создание. */
internal class PanelEdit(val panel: LabPanel?)

/** Открытая форма значения: к какому набору относится и само значение (`null` — новое). */
internal class ValueEdit(val panelId: String, val value: LabValue?)

/**
 * Открытые формы «Анализов» и раскрытый набор. Формы полноэкранные (как у препарата) и рисуются поверх всего экрана
 * профиля ([LabForms]), поэтому состояние живёт в профиле, а не во вкладке.
 */
@Stable
class LabFormsState {
	internal var panel by mutableStateOf<PanelEdit?>(null)
	internal var value by mutableStateOf<ValueEdit?>(null)
	internal var expandedPanel by mutableStateOf<String?>(null)

	/** Новый набор: открывает «+» профиля. */
	fun createPanel() {
		panel = PanelEdit(null)
	}
}

@Composable
fun rememberLabFormsState(): LabFormsState = remember { LabFormsState() }

/**
 * Формы набора и значения поверх экрана профиля. После создания набора он раскрывается и сразу открывается ввод
 * первого значения. [catalogNorms] — для кого нормы справочника; `null` — не подставлять.
 */
@Composable
fun LabForms(
	forms: LabFormsState,
	repository: HealthRepository,
	catalogNorms: com.example.openhealth.domain.NormContext?,
	/** Открыть экран набора; `true` — сразу распознать его PDF (новый набор с бланком). */
	/** Открыть набор; второй аргумент — код [RecognizeMode]: распознать бланк сразу после открытия. */
	onOpenPanel: ((String, String) -> Unit)? = null,
) {
	val scope = rememberCoroutineScope()
	val valuesFlow = remember(repository) { repository.observeLabValues() }
	val values by valuesFlow.collectAsState(initial = emptyList())
	val referencesFlow = remember(repository) { repository.observeReferences() }
	val book by referencesFlow.collectAsState(initial = ReferenceBook())
	val app = androidx.compose.ui.platform.LocalContext.current.app
	val catalog by app.catalog.catalog.collectAsState()
	// Картинки, уже добавленные в профиль: у препаратов и у других наборов; их можно взять для набора
	val panelsFlow = remember(repository) { repository.observeLabPanels() }
	val medicationsFlow = remember(repository) { repository.observeMedications() }
	val panelList by panelsFlow.collectAsState(initial = emptyList())
	val medicationList by medicationsFlow.collectAsState(initial = emptyList())
	val labFilesFlow = remember(repository) { repository.observeLabFiles() }
	val labFiles by labFilesFlow.collectAsState(initial = emptyList())
	val imageNamesFlow = remember(repository) { repository.observeLabImageNames() }
	val imageNames by imageNamesFlow.collectAsState(initial = emptyMap())
	forms.panel?.let { edit ->
		key(edit) {
			// Картинки других наборов и препаратов (у самого набора — своя, её среди них нет, если она не общая)
			val existingImages = remember(panelList, medicationList) {
				(panelList.filter { it.id != edit.panel?.id }.mapNotNull { it.imagePath } + medicationList.mapNotNull { it.imagePath })
					.distinct().filter { java.io.File(it).isFile }
			}
			PanelEditSheet(
				initial = edit.panel,
				existingImages = existingImages,
				onDismiss = { forms.panel = null },
				otherFiles = labFiles.map { f -> f to LabFiles.panelLabel(panelList.firstOrNull { it.id == f.panelId }) { formatFullDate(it) } },
				otherPanels = panelList,
				imageNames = imageNames,
				onImageNames = { names -> scope.launch { repository.saveLabImageNames(names) } },
				onSave = { panel, files, mode ->
					scope.launch {
						repository.saveLabPanel(panel)
						files.forEach { repository.saveLabFile(it) }
					}
					forms.panel = null
					if (edit.panel == null && onOpenPanel != null && mode != RecognizeMode.NONE) {
						// новый набор с бланком: экран набора и проверка распознанных значений (на телефоне или через ИИ)
						onOpenPanel(panel.id, mode.code)
					} else if (edit.panel == null) {
						// новый набор: раскрываем его и сразу вводим значения
						forms.expandedPanel = panel.id
						forms.value = ValueEdit(panel.id, null)
					}
				},
			)
		}
	}
	forms.value?.let { edit ->
		// key — после «Сохранить и добавить ещё» форма пересоздаётся с пустыми полями
		key(edit) {
			ValueEditSheet(
				panelId = edit.panelId,
				initial = edit.value,
				knownValues = values,
				panelDates = remember(panelList) { panelList.associate { it.id to it.date } },
				references = book,
				catalog = catalog,
				norms = catalogNorms,
				onDismiss = { forms.value = null },
				onSave = { value, more ->
					scope.launch { repository.saveLabValue(value) }
					forms.value = if (more) ValueEdit(edit.panelId, null) else null
				},
				onSaveZones = { name, unit, zones ->
					val stored = book.lab(name)
					val item = LabReference(name, unit, zones, stored?.code ?: catalog?.find(name)?.code, custom = true)
					scope.launch { repository.saveReferences(ReferenceRules.withLab(book, name, item)) }
				},
			)
		}
	}
}

/** Действия над наборами и значениями; экран сам открывает листы и подтверждения. */
private class LabActions(
	val onOpenPanel: (LabPanel) -> Unit,
	val onEditPanel: (LabPanel) -> Unit,
	val onDeletePanel: (LabPanel) -> Unit,
	val onAddValue: (LabPanel) -> Unit,
	val onEditValue: (LabValue) -> Unit,
	val onDeleteValue: (LabValue) -> Unit,
	val onTrend: (String) -> Unit,
)

/** Нормы профиля и справочник: по справочнику сокращение из бланка («HGB») находит норму «Гемоглобин». */
internal class LabNorms(val book: ReferenceBook, val catalog: ReferenceCatalog?) {
	fun lab(name: String) = CatalogRules.findLab(book, name, catalog)

	/** Параметр справочника: для перевода единиц (в том числе через молярную массу). */
	fun catalogLab(name: String): CatalogLab? = catalog?.find(name) ?: lab(name)?.code?.let { catalog?.lab(it) }
}

/** Зоны значения: норма из бланка, а без неё и для жёлтой и оранжевой зон — референс профиля (в единице значения). */
internal fun LabValue.zones(norms: LabNorms): ReferenceZones? = LabZones.of(this, norms.lab(parameterName), norms.catalogLab(parameterName))

/** Норма словами: своя (из бланка), а без неё — из справочника. */
internal fun LabValue.words(norms: LabNorms): List<String> = LabZones.words(this, norms.catalogLab(parameterName))

/** Оценка значения: зона и положение — по границам или по норме словами. */
internal fun LabValue.verdict(norms: LabNorms, zones: ReferenceZones? = zones(norms)): LabVerdict =
	LabZones.verdict(value, text, zones, words(norms))

/** Значение вне нормы (в жёлтой, оранжевой или красной зоне или не из допустимых слов). */
internal fun LabValue.outside(norms: LabNorms): Boolean = verdict(norms).zone.let { it != null && !it.isGreen }

/**
 * Раздел «Анализы» (вкладка профиля): «Наборы» (дата, лаборатория, значения) и «Показатели» (параметры за все наборы).
 * Данные — из [repository] текущего профиля. Формы набора и значения — в [forms], их рисует [LabForms].
 */
@Composable
fun LabsScreen(
	repository: HealthRepository,
	padding: PaddingValues,
	/** Открытые формы: рисует их [LabForms] поверх экрана профиля. */
	forms: LabFormsState,
	/** Открытая вкладка: 0 — «Наборы», 1 — «Показатели»; хранится в профиле, чтобы «Сводка» могла открыть показатели. */
	page: Int = 0,
	onPageChange: (Int) -> Unit = {},
	/** Раскрытый параметр на «Показателях» ([LabStats.key]). */
	focus: String? = null,
	onFocus: (String?) -> Unit = {},
	/** Цвет полосы вкладок: как у верхней панели. */
	tabsColor: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Transparent,
	/** Открыть набор на отдельном экране (значения, файлы). */
	onOpenPanel: (String) -> Unit = {},
	/** Открыть набор и показать в нём значение показателя (ключ [LabStats.key]) — из истории показателя. */
	onOpenPanelAt: (panel: String, key: String) -> Unit = { panel, _ -> onOpenPanel(panel) },
) {
	// Потоки запоминаются: иначе каждая перерисовка заново подписывалась бы на базу
	val panelsFlow = remember(repository) { repository.observeLabPanels() }
	val valuesFlow = remember(repository) { repository.observeLabValues() }
	val panelsOrNull by panelsFlow.collectAsState(initial = null)
	val valuesOrNull by valuesFlow.collectAsState(initial = null)
	val filesFlow = remember(repository) { repository.observeLabFiles() }
	val files by filesFlow.collectAsState(initial = emptyList())
	// Нормы профиля: дают зоны значениям без нормы из бланка и жёлтую и оранжевую зоны остальным
	val referencesFlow = remember(repository) { repository.observeReferences() }
	val book by referencesFlow.collectAsState(initial = ReferenceBook())
	val app = androidx.compose.ui.platform.LocalContext.current.app
	val catalog by app.catalog.catalog.collectAsState()
	androidx.compose.runtime.LaunchedEffect(Unit) { app.catalog.load() }
	val references = remember(book, catalog) { LabNorms(book, catalog) }
	val staleFlow = remember(repository) { repository.observeLabStaleMonths() }
	val staleMonths by staleFlow.collectAsState(initial = com.example.openhealth.domain.LabStats.DEFAULT_STALE_MONTHS)
	val scope = rememberCoroutineScope()

	var deletePanel by remember { mutableStateOf<LabPanel?>(null) }
	var deleteValue by remember { mutableStateOf<LabValue?>(null) }

	val panels = panelsOrNull
	val values = valuesOrNull
	val panelsState = rememberLazyListState()
	// «Показатели» открываются со списка: ряд поиска и вида над ним уже прокручен вверх, к нему — потянуть вниз
	val parametersState = rememberLazyListState(initialFirstVisibleItemIndex = 1)
	// Повторное нажатие на открытую вкладку возвращает её в начало
	fun select(index: Int) {
		if (page == index) scope.launch { (if (index == 0) panelsState else parametersState).animateScrollToItem(0) } else onPageChange(index)
	}
	// Вкладки лежат под верхней панелью, содержимое получает только нижний отступ
	Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
		PrimaryTabRow(selectedTabIndex = page, containerColor = tabsColor) {
			Tab(selected = page == 0, onClick = { select(0) }, text = { Text(stringResource(R.string.labs_tab_panels)) })
			Tab(selected = page == 1, onClick = { select(1) }, text = { Text(stringResource(R.string.labs_tab_parameters)) })
		}
		val inner = PaddingValues(bottom = padding.calculateBottomPadding())
		androidx.compose.animation.AnimatedContent(
			targetState = page,
			modifier = Modifier.weight(1f),
			transitionSpec = { tabTransition() },
			label = "labsTab",
		) { page ->
			if (panels == null || values == null) {
				LoadingPane(inner)
			} else if (page == 1) {
				val parameters = remember(panels, values, references) { labParameters(panels, values, references) }
				ParametersList(parameters, catalog, inner, focus, onFocus, parametersState, panels = panels, onOpenPanel = onOpenPanelAt, staleMonths = staleMonths)
			} else {
				LabsList(
					panels = panels,
					values = values,
					files = files,
					references = references,
					padding = inner,
					state = panelsState,
					expandedPanel = forms.expandedPanel,
					onToggle = { id -> forms.expandedPanel = if (forms.expandedPanel == id) null else id },
					actions = LabActions(
						onOpenPanel = { onOpenPanel(it.id) },
						onEditPanel = { forms.panel = PanelEdit(it) },
						onDeletePanel = { deletePanel = it },
						onAddValue = { forms.value = ValueEdit(it.id, null) },
						onEditValue = { forms.value = ValueEdit(it.panelId, it) },
						onDeleteValue = { deleteValue = it },
						onTrend = { name -> onFocus(LabStats.key(name, catalog)); onPageChange(1) },
					),
				)
			}
		}
	}

	deletePanel?.let { panel ->
		ConfirmDialog(
			title = stringResource(R.string.labs_delete_panel_title),
			text = stringResource(R.string.labs_delete_panel_text),
			confirmLabel = stringResource(R.string.delete),
			onConfirm = {
				scope.launch {
					// Копии файлов набора больше не нужны
					files.filter { it.panelId == panel.id }.forEach { LabFiles.remove(it.path) }
					repository.deleteLabPanel(panel.id)
				}
				deletePanel = null
			},
			onDismiss = { deletePanel = null },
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
}

/** Вкладка «Наборы»: наборы по дням с заголовками (новые первыми), раскрытый — со значениями. */
@Composable
private fun LabsList(
	panels: List<LabPanel>,
	values: List<LabValue>,
	files: List<com.example.openhealth.domain.LabFile>,
	references: LabNorms,
	padding: PaddingValues,
	state: LazyListState,
	expandedPanel: String?,
	onToggle: (String) -> Unit,
	actions: LabActions,
) {
	val valuesByPanel = remember(values) { values.groupBy { it.panelId } }
	val filesByPanel = remember(files) { files.groupingBy { it.panelId }.eachCount() }
	val sorted = remember(panels) { panels.sortedWith(compareByDescending<LabPanel> { it.date }.thenBy { it.name }) }
	val byDay = remember(sorted) { sorted.groupBy { it.date } }

	ContentWidth {
		LazyColumn(
			Modifier.fillMaxSize(),
			state = state,
			contentPadding = listPadding(padding),
			verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
		) {
			if (sorted.isEmpty()) {
				item(key = "empty") {
					EmptyState(
						icon = ActionIcons.analysis,
						title = stringResource(R.string.labs_empty_title),
						text = stringResource(R.string.labs_empty_text),
					)
				}
			} else {
				// Наборы разных дней не склеиваются: у каждого дня свой заголовок и свои скруглённые края
				byDay.forEach { (date, dayPanels) ->
					item(key = "day-$date") { SectionHeader(formatFullDate(date), Modifier.animateItem()) }
					itemsIndexed(dayPanels, key = { _, p -> p.id }) { index, panel ->
						PanelRow(
							panel = panel,
							values = valuesByPanel[panel.id].orEmpty().sortedBy { it.parameterName.lowercase() },
							files = filesByPanel[panel.id] ?: 0,
							references = references,
							index = index,
							count = dayPanels.size,
							open = expandedPanel == panel.id,
							onToggle = { onToggle(panel.id) },
							actions = actions,
							modifier = Modifier.animateItem(),
						)
					}
				}
			}
		}
	}
}

/**
 * Строка набора: касание открывает набор на отдельном экране, стрелка справа (за разделителем) раскрывает значения
 * здесь же, удержание — меню набора.
 */
@Composable
private fun PanelRow(
	panel: LabPanel,
	values: List<LabValue>,
	files: Int,
	references: LabNorms,
	index: Int,
	count: Int,
	open: Boolean,
	onToggle: () -> Unit,
	actions: LabActions,
	modifier: Modifier,
) {
	var menu by remember { mutableStateOf(false) }
	val haptics = rememberHaptics()
	val outside = values.count { it.outside(references) }
	Column(modifier) {
		Box {
			SegmentedListItem(
				onClick = { actions.onOpenPanel(panel) },
				onLongClick = { haptics.longPress(); menu = true },
				onLongClickLabel = stringResource(R.string.actions),
				shapes = ListItemDefaults.segmentedShapes(index, count),
				colors = rowColors(),
				leadingContent = { LabPanelIcon(panel.imagePath) },
				supportingContent = {
					Column {
						Text(
									listOfNotNull(
										// дата — в заголовке дня над набором
								panel.laboratory.takeIf { it.isNotBlank() },
								pluralStringResource(R.plurals.labs_values_count, values.size, values.size),
								files.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.labs_files_count, it, it) },
							).joinToString(" · "),
							style = MaterialTheme.typography.bodySmall,
							color = MaterialTheme.colorScheme.onSurfaceVariant,
						)
						if (outside > 0) {
							Text(
								pluralStringResource(R.plurals.labs_outside_count, outside, outside),
								style = MaterialTheme.typography.labelMedium,
								color = MaterialTheme.colorScheme.error,
							)
						}
					}
				},
				trailingContent = {
					// Слева от разделителя — переход к набору, справа — раскрытие значений на месте
					Row(verticalAlignment = Alignment.CenterVertically) {
						VerticalDivider(Modifier.height(36.dp), color = MaterialTheme.colorScheme.outlineVariant)
						Spacer(Modifier.width(4.dp))
						val rotation by animateFloatAsState(if (open) 180f else 0f, label = "expand")
						TooltipIconButton(
							stringResource(if (open) R.string.labs_collapse else R.string.labs_expand),
							Icons.Default.ExpandMore,
							onToggle,
							modifier = Modifier.rotate(rotation),
						)
					}
				},
			) {
				Text(panel.name.ifBlank { formatFullDate(panel.date) }, style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
			}
			ActionMenu(
				expanded = menu,
				onDismiss = { menu = false },
				groups = listOf(
					listOf(
						MenuAction(stringResource(R.string.labs_open_panel), ActionIcons.show) { actions.onOpenPanel(panel) },
						MenuAction(stringResource(R.string.labs_edit_panel), ActionIcons.edit) { actions.onEditPanel(panel) },
						MenuAction(stringResource(R.string.labs_add_value), ActionIcons.add) { actions.onAddValue(panel) },
					),
					listOf(
						MenuAction(stringResource(R.string.labs_delete_panel), ActionIcons.delete, destructive = true) { actions.onDeletePanel(panel) },
					),
				),
			)
		}
		AnimatedVisibility(visible = open) {
			Column(
				Modifier.fillMaxWidth().padding(start = 8.dp, end = 0.dp, top = 6.dp, bottom = 8.dp),
				verticalArrangement = Arrangement.spacedBy(6.dp),
			) {
				if (panel.note.isNotBlank()) {
					Text(
						panel.note,
						style = MaterialTheme.typography.bodyMedium,
						color = MaterialTheme.colorScheme.onSurfaceVariant,
						modifier = Modifier.padding(horizontal = 12.dp),
					)
				}
				if (values.isEmpty()) {
					Text(
						stringResource(R.string.labs_no_values),
						style = MaterialTheme.typography.bodyMedium,
						color = MaterialTheme.colorScheme.onSurfaceVariant,
						modifier = Modifier.padding(horizontal = 12.dp),
					)
				}
				values.forEach { value ->
					ValueRow(
						value = value,
						zones = value.zones(references),
						words = value.words(references),
						onEdit = { actions.onEditValue(value) },
						onDelete = { actions.onDeleteValue(value) },
						onTrend = { actions.onTrend(value.parameterName) },
					)
				}
				TextButton(onClick = { actions.onAddValue(panel) }, shapes = ButtonDefaults.shapes()) {
					Icon(ActionIcons.add, contentDescription = null, modifier = Modifier.size(18.dp))
					Spacer(Modifier.width(8.dp))
					Text(stringResource(R.string.labs_add_value), maxLines = 1, softWrap = false)
				}
			}
		}
	}
}

/** Значение параметра: название, норма, результат с подсветкой; касание — править, удержание — меню, значок — тренд. */
@Composable
internal fun ValueRow(
	value: LabValue,
	zones: ReferenceZones?,
	/** Норма словами (своя или справочника). */
	words: List<String> = emptyList(),
	onEdit: () -> Unit,
	onDelete: () -> Unit,
	onTrend: (() -> Unit)?,
	modifier: Modifier = Modifier,
	/** Подсветка: значение, к которому перешли из истории показателя. */
	highlighted: Boolean = false,
) {
	var menu by remember { mutableStateOf(false) }
	val haptics = rememberHaptics()
	// Результат словом: «не обнаружено» — как ноль, «обнаружено» и «следы» — выше нормы «не обнаружено»; прочие слова —
	// по норме словами, а без неё — без зоны
	val (zone, flag) = LabZones.verdict(value.value, value.text, zones, words)
	val colors = MaterialTheme.colorScheme
	Box(modifier) {
		Surface(
			Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).combinedClickable(
				onClick = onEdit,
				onLongClick = { haptics.longPress(); menu = true },
				onLongClickLabel = stringResource(R.string.actions),
			),
			shape = MaterialTheme.shapes.large,
			// Обычного цвета: зона — кружком и цветом числа; подсвеченное — ненадолго цветом выделения
			color = androidx.compose.animation.animateColorAsState(
				if (highlighted) colors.secondaryContainer else colors.surfaceContainerHigh,
				animationSpec = androidx.compose.animation.core.tween(400),
				label = "valueHighlight",
			).value,
		) {
			Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
				ZoneDot(zone)
				Spacer(Modifier.width(12.dp))
				// Значение — не шире половины строки, чтобы название помещалось целиком (переносится по словам); если длинное
				// слово названия («ЛПНП-холестерин») рядом со значением не влезет — значение строкой под названием
				val result = resultText(value)
				val stacked = value.parameterName.split(' ').maxOf { it.length } + result.length > 26
				val valueColumn = @Composable { mod: Modifier ->
					Column(mod.widthIn(max = 168.dp), horizontalAlignment = Alignment.End) {
						Text(
							result,
							style = MaterialTheme.typography.titleMediumEmphasized,
							color = zoneColor(zone),
							textAlign = androidx.compose.ui.text.style.TextAlign.End,
						)
						if (flag == LabFlag.ABOVE || flag == LabFlag.BELOW || flag == LabFlag.OUTSIDE) {
							Text(flagText(flag), style = MaterialTheme.typography.labelSmall, color = zoneColor(zone))
						}
					}
				}
				Column(Modifier.weight(1f)) {
					Text(value.parameterName, style = MaterialTheme.typography.bodyLarge)
					if (stacked) valueColumn(Modifier.align(Alignment.End))
					referenceText(zones?.green?.min, zones?.green?.max, words.takeIf { value.value == null }.orEmpty())?.let {
						Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
					}
				}
				if (!stacked) valueColumn(Modifier.padding(start = 8.dp))
				if (onTrend != null) TooltipIconButton(stringResource(R.string.labs_show_trend), ActionIcons.trend, onTrend)
				else Spacer(Modifier.width(12.dp))
			}
		}
		ActionMenu(
			expanded = menu,
			onDismiss = { menu = false },
			groups = listOf(
				listOf(MenuAction(stringResource(R.string.labs_edit_value), ActionIcons.edit) { onEdit() }),
				listOf(MenuAction(stringResource(R.string.labs_delete_value), ActionIcons.delete, destructive = true) { onDelete() }),
			),
		)
	}
}
