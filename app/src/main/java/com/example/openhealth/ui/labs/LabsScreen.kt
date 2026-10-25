@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.labs

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.data.HealthRepository
import com.example.openhealth.domain.LabPanel
import com.example.openhealth.domain.LabPoint
import com.example.openhealth.domain.LabTrends
import com.example.openhealth.domain.LabValue
import com.example.openhealth.ui.common.ActionIcons
import com.example.openhealth.ui.common.ActionMenu
import com.example.openhealth.ui.common.BackButton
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

/** Открытый лист набора: `panel` = `null` — создание. */
private class PanelEdit(val panel: LabPanel?)

/** Открытый лист значения: к какому набору относится и само значение (`null` — новое). */
private class ValueEdit(val panelId: String, val value: LabValue?)

/** Действия над наборами и значениями; экран сам открывает листы и подтверждения. */
private class LabActions(
	val onEditPanel: (LabPanel) -> Unit,
	val onDeletePanel: (LabPanel) -> Unit,
	val onAddValue: (LabPanel) -> Unit,
	val onEditValue: (LabValue) -> Unit,
	val onDeleteValue: (LabValue) -> Unit,
	val onTrend: (String) -> Unit,
)

/**
 * Раздел «Анализы»: наборы анализов (дата, лаборатория, параметры) и тренд выбранного параметра по датам.
 * Данные — из [repository] текущего профиля; маршрут и «назад» задаёт вызывающий код через [onBack].
 */
@Composable
fun LabsScreen(repository: HealthRepository, onBack: () -> Unit) {
	val panelsOrNull by repository.observeLabPanels().collectAsState(initial = null)
	val valuesOrNull by repository.observeLabValues().collectAsState(initial = null)
	val scope = rememberCoroutineScope()
	val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

	var trendParam by rememberSaveable { mutableStateOf<String?>(null) }
	var expandedPanel by rememberSaveable { mutableStateOf<String?>(null) }
	var editPanel by remember { mutableStateOf<PanelEdit?>(null) }
	var editValue by remember { mutableStateOf<ValueEdit?>(null) }
	var deletePanel by remember { mutableStateOf<LabPanel?>(null) }
	var deleteValue by remember { mutableStateOf<LabValue?>(null) }

	Scaffold(
		modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
		topBar = {
			MediumFlexibleTopAppBar(
				title = { Text(stringResource(R.string.labs_title)) },
				navigationIcon = { BackButton(onBack) },
				actions = {
					TooltipIconButton(stringResource(R.string.labs_add_panel), ActionIcons.add, { editPanel = PanelEdit(null) })
				},
				scrollBehavior = scrollBehavior,
			)
		},
	) { padding ->
		val panels = panelsOrNull
		val values = valuesOrNull
		if (panels == null || values == null) {
			LoadingPane(padding)
		} else {
			LabsList(
				panels = panels,
				values = values,
				padding = padding,
				trendParam = trendParam,
				expandedPanel = expandedPanel,
				onCreatePanel = { editPanel = PanelEdit(null) },
				onToggle = { id -> expandedPanel = if (expandedPanel == id) null else id },
				actions = LabActions(
					onEditPanel = { editPanel = PanelEdit(it) },
					onDeletePanel = { deletePanel = it },
					onAddValue = { editValue = ValueEdit(it.id, null) },
					onEditValue = { editValue = ValueEdit(it.panelId, it) },
					onDeleteValue = { deleteValue = it },
					onTrend = { trendParam = it },
				),
				onSelectTrend = { trendParam = it },
			)
		}
	}

	editPanel?.let { edit ->
		PanelEditSheet(
			initial = edit.panel,
			onDismiss = { editPanel = null },
			onSave = { panel ->
				scope.launch { repository.saveLabPanel(panel) }
				editPanel = null
			},
		)
	}
	editValue?.let { edit ->
		ValueEditSheet(
			panelId = edit.panelId,
			initial = edit.value,
			knownNames = valuesOrNull?.let { LabTrends.parameterNames(it) }.orEmpty(),
			onDismiss = { editValue = null },
			onSave = { value ->
				scope.launch { repository.saveLabValue(value) }
				editValue = null
			},
		)
	}
	deletePanel?.let { panel ->
		ConfirmDialog(
			title = stringResource(R.string.labs_delete_panel_title),
			text = stringResource(R.string.labs_delete_panel_text),
			confirmLabel = stringResource(R.string.delete),
			onConfirm = {
				scope.launch { repository.deleteLabPanel(panel.id) }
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

/** Содержимое: карточка тренда сверху, ниже — наборы по дате (новые первыми). */
@Composable
private fun LabsList(
	panels: List<LabPanel>,
	values: List<LabValue>,
	padding: PaddingValues,
	trendParam: String?,
	expandedPanel: String?,
	onCreatePanel: () -> Unit,
	onToggle: (String) -> Unit,
	actions: LabActions,
	onSelectTrend: (String) -> Unit,
) {
	val names = remember(values) { LabTrends.parameterNames(values) }
	val chosen = names.firstOrNull { it == trendParam } ?: names.firstOrNull()
	val points = remember(panels, values, chosen) { chosen?.let { LabTrends.series(panels, values, it) }.orEmpty() }
	val valuesByPanel = remember(values) { values.groupBy { it.panelId } }
	val sorted = remember(panels) { panels.sortedWith(compareByDescending<LabPanel> { it.date }.thenBy { it.name }) }

	ContentWidth {
		LazyColumn(
			Modifier.fillMaxSize(),
			contentPadding = listPadding(padding),
			verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
		) {
			if (chosen != null) {
				item(key = "trend") {
					TrendCard(names = names, chosen = chosen, points = points, onSelect = onSelectTrend)
				}
			}
			if (sorted.isEmpty()) {
				item(key = "empty") {
					EmptyState(
						icon = ActionIcons.analysis,
						title = stringResource(R.string.labs_empty_title),
						text = stringResource(R.string.labs_empty_text),
						primaryAction = stringResource(R.string.labs_add_panel) to onCreatePanel,
					)
				}
			} else {
				item(key = "panels") { SectionHeader(stringResource(R.string.labs_panels_title)) }
				itemsIndexed(sorted, key = { _, p -> p.id }) { index, panel ->
					PanelRow(
						panel = panel,
						values = valuesByPanel[panel.id].orEmpty().sortedBy { it.parameterName.lowercase() },
						index = index,
						count = sorted.size,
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

/** Карточка тренда: выбор параметра, график и список точек от новых к старым. */
@Composable
private fun TrendCard(names: List<String>, chosen: String, points: List<LabPoint>, onSelect: (String) -> Unit) {
	Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer) {
		Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
			Text(
				stringResource(R.string.labs_trend_title),
				style = MaterialTheme.typography.titleMediumEmphasized,
				color = MaterialTheme.colorScheme.primary,
			)
			Row(
				Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
				verticalAlignment = Alignment.CenterVertically,
			) {
				names.forEach { name ->
					FilterChip(
						selected = name == chosen,
						onClick = { onSelect(name) },
						label = { Text(name, maxLines = 1, softWrap = false) },
					)
					Spacer(Modifier.width(8.dp))
				}
			}
			LabTrendChart(points, Modifier.fillMaxWidth())
			points.asReversed().forEach { point ->
				Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
					Text(
						formatDate(point.date),
						style = MaterialTheme.typography.bodyMedium,
						color = MaterialTheme.colorScheme.onSurfaceVariant,
						modifier = Modifier.weight(1f),
					)
					Text(
						listOf(formatAmount(point.value), point.unit).filter { it.isNotBlank() }.joinToString(" "),
						style = MaterialTheme.typography.titleSmall,
						color = flagColor(point.flag),
					)
					Spacer(Modifier.width(12.dp))
					Text(flagText(point.flag), style = MaterialTheme.typography.labelMedium, color = flagColor(point.flag))
				}
			}
		}
	}
}

/** Строка набора: касание раскрывает значения, удержание или ⋮ — меню набора. */
@Composable
private fun PanelRow(
	panel: LabPanel,
	values: List<LabValue>,
	index: Int,
	count: Int,
	open: Boolean,
	onToggle: () -> Unit,
	actions: LabActions,
	modifier: Modifier,
) {
	var menu by remember { mutableStateOf(false) }
	val haptics = rememberHaptics()
	Column(modifier) {
		Box {
			SegmentedListItem(
				onClick = onToggle,
				onLongClick = { haptics.longPress(); menu = true },
				onLongClickLabel = stringResource(R.string.actions),
				shapes = ListItemDefaults.segmentedShapes(index, count),
				colors = rowColors(),
				leadingContent = { ItemIcon(ActionIcons.analysis) },
				supportingContent = {
					Text(
						listOfNotNull(formatDate(panel.date), panel.laboratory.takeIf { it.isNotBlank() }).joinToString(" · "),
						style = MaterialTheme.typography.bodySmall,
						color = MaterialTheme.colorScheme.onSurfaceVariant,
					)
				},
				trailingContent = {
					Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null)
				},
			) {
				Text(panel.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
			}
			ActionMenu(
				expanded = menu,
				onDismiss = { menu = false },
				groups = listOf(
					listOf(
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
				Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
				verticalArrangement = Arrangement.spacedBy(8.dp),
			) {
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
private fun ValueRow(value: LabValue, onEdit: () -> Unit, onDelete: () -> Unit, onTrend: () -> Unit) {
	var menu by remember { mutableStateOf(false) }
	val haptics = rememberHaptics()
	val flag = LabTrends.flag(value.value, value.refMin, value.refMax)
	Box {
		Surface(
			Modifier.fillMaxWidth().combinedClickable(
				onClick = onEdit,
				onLongClick = { haptics.longPress(); menu = true },
				onLongClickLabel = stringResource(R.string.actions),
			),
			shape = MaterialTheme.shapes.large,
			color = MaterialTheme.colorScheme.surfaceContainerHighest,
		) {
			Row(Modifier.padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
				Column(Modifier.weight(1f)) {
					Text(value.parameterName, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
					referenceText(value.refMin, value.refMax)?.let {
						Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
					}
				}
				Text(
					listOf(formatAmount(value.value), value.unit).filter { it.isNotBlank() }.joinToString(" "),
					style = MaterialTheme.typography.titleMediumEmphasized,
					color = flagColor(flag),
				)
				TooltipIconButton(stringResource(R.string.labs_show_trend), ActionIcons.trend, onTrend)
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
