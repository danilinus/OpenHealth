@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.labs

import androidx.compose.foundation.clickable
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import com.example.openhealth.R
import com.example.openhealth.app
import com.example.openhealth.data.HealthRepository
import com.example.openhealth.domain.LabFlag
import com.example.openhealth.domain.LabPanel
import com.example.openhealth.domain.LabParameter
import com.example.openhealth.domain.LabStats
import com.example.openhealth.domain.LabValue
import com.example.openhealth.domain.ReferenceBook
import com.example.openhealth.domain.ReferenceCatalog
import com.example.openhealth.domain.Zone
import com.example.openhealth.ui.common.ActionIcons
import com.example.openhealth.ui.common.ContentWidth
import com.example.openhealth.ui.common.EmptyState
import com.example.openhealth.ui.common.SectionHeader
import com.example.openhealth.ui.common.formatAmount
import com.example.openhealth.ui.common.formatDate
import com.example.openhealth.ui.common.listPadding

/** Параметры профиля по наборам и значениям: нормы — из бланка и референсов профиля [norms]. */
internal fun labParameters(panels: List<LabPanel>, values: List<LabValue>, norms: LabNorms): List<LabParameter> =
	LabStats.parameters(panels, values, norms.catalog) { norms.lab(it) }

/** Параметры анализов профиля [repository] — для экранов вне «Анализов» (карточка в «Сводке»); `null` — ещё грузятся. */
@Composable
fun rememberLabParameters(repository: HealthRepository): List<LabParameter>? {
	val panelsFlow = remember(repository) { repository.observeLabPanels() }
	val valuesFlow = remember(repository) { repository.observeLabValues() }
	val referencesFlow = remember(repository) { repository.observeReferences() }
	val panels by panelsFlow.collectAsState(initial = null)
	val values by valuesFlow.collectAsState(initial = null)
	val book by referencesFlow.collectAsState(initial = ReferenceBook())
	val app = LocalContext.current.app
	val catalog by app.catalog.catalog.collectAsState()
	LaunchedEffect(Unit) { app.catalog.load() }
	val p = panels ?: return null
	val v = values ?: return null
	return remember(p, v, book, catalog) { labParameters(p, v, LabNorms(book, catalog)) }
}

private fun LabParameter.valueText(value: java.math.BigDecimal = latest.value): String =
	listOf(formatAmount(value), unit).filter { it.isNotBlank() }.joinToString(" ")

/**
 * Вкладка «Показатели»: каждый параметр за все наборы — последнее значение с зоной и тренд. Сверху — что вне нормы
 * сейчас, ниже — по группам справочника. У каждой карточки — низкий график тренда; касание раскрывает все значения.
 * [focus] — раскрытый параметр: раскрытый снаружи (из набора, из «Сводки») прокручивается к себе, раскрытый касанием —
 * нет, чтобы список не прыгал.
 */
@Composable
internal fun ParametersList(
	parameters: List<LabParameter>,
	catalog: ReferenceCatalog?,
	padding: PaddingValues,
	focus: String?,
	onFocus: (String?) -> Unit,
	state: LazyListState = rememberLazyListState(),
) {
	val language = stringResource(R.string.catalog_language)
	val other = stringResource(R.string.labs_group_other)
	val outside = remember(parameters) { LabStats.outside(parameters) }
	val groups = remember(parameters, catalog, language) {
		val order = catalog?.groups?.keys?.toList().orEmpty()
		parameters.groupBy { it.lab?.group?.takeIf { g -> g in order } }
			.toList()
			.sortedBy { (group, _) -> group?.let(order::indexOf) ?: Int.MAX_VALUE }
			.map { (group, items) -> (catalog?.groupName(group, language) ?: other) to items }
	}
	// Раскрытый касанием в самом списке — без прокрутки
	var tapped by remember { mutableStateOf<String?>(null) }
	fun toggle(key: String) {
		val next = if (focus == key) null else key
		tapped = next
		onFocus(next)
	}
	// Раскрытый снаружи параметр (значок тренда в наборе, строка «Сводки», карточка «Вне нормы») — прокрутить к нему
	LaunchedEffect(focus, parameters.isEmpty()) {
		val key = focus ?: return@LaunchedEffect
		if (key == tapped) return@LaunchedEffect
		var index = if (outside.isNotEmpty()) 1 + outside.size else 0
		for ((_, items) in groups) {
			index += 1
			val at = items.indexOfFirst { it.key == key }
			if (at >= 0) { state.animateScrollToItem(index + at); break }
			index += items.size
		}
	}
	ContentWidth {
		LazyColumn(
			Modifier.fillMaxSize(),
			state = state,
			contentPadding = listPadding(padding),
			verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
		) {
			if (parameters.isEmpty()) {
				item(key = "empty") {
					EmptyState(
						icon = ActionIcons.trend,
						title = stringResource(R.string.labs_params_empty_title),
						text = stringResource(R.string.labs_params_empty_text),
					)
				}
				return@LazyColumn
			}
			if (outside.isNotEmpty()) {
				item(key = "outside") { SectionHeader(stringResource(R.string.labs_outside_title)) }
				items(outside, key = { "out-${it.key}" }) { p ->
					ParameterCard(p, open = false, compact = true, onToggle = { tapped = null; onFocus(p.key) }, modifier = Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null))
				}
			}
			groups.forEach { (title, items) ->
				item(key = "group-$title") { SectionHeader(title) }
				items(items, key = { it.key }) { p ->
					ParameterCard(p, open = focus == p.key, compact = false, onToggle = { toggle(p.key) }, modifier = Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null))
				}
			}
		}
	}
}

/** Карточка параметра: название, последнее значение с зоной и прошлое, низкий график тренда; раскрытая — все значения. */
@Composable
private fun ParameterCard(p: LabParameter, open: Boolean, compact: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
	val colors = MaterialTheme.colorScheme
	val zone = p.zone
	Surface(
		onClick = onToggle,
		modifier = modifier.fillMaxWidth(),
		shape = MaterialTheme.shapes.large,
		// Карточка обычного цвета: отклонение показывает кружок зоны и цвет числа
		color = colors.surfaceContainer,
	) {
		Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
			Row(verticalAlignment = Alignment.CenterVertically) {
				ZoneDot(zone)
				Spacer(Modifier.width(12.dp))
				Column(Modifier.weight(1f)) {
					Text(p.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
					val previous = p.previous
					Text(
						listOfNotNull(
							formatDate(p.latest.date),
							previous?.let { stringResource(R.string.labs_previous, p.valueText(it.value)) },
							referenceText(p.latest.refMin, p.latest.refMax).takeIf { !compact },
						).joinToString(" · "),
						style = MaterialTheme.typography.bodySmall,
						color = colors.onSurfaceVariant,
						maxLines = 2,
					)
				}
				Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(start = 8.dp)) {
					Text(p.valueText(), style = MaterialTheme.typography.titleMediumEmphasized, color = zoneColor(zone))
					val flag = p.latest.flag
					if (flag == LabFlag.ABOVE || flag == LabFlag.BELOW) {
						Text(flagText(flag), style = MaterialTheme.typography.labelSmall, color = zoneColor(zone))
					}
				}
				if (!compact) Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null, modifier = Modifier.padding(start = 4.dp))
			}
			if (p.points.size > 1) LabTrendChart(p.points, Modifier.fillMaxWidth().padding(end = 8.dp), compact = true)
			AnimatedVisibility(visible = open) {
				Column(Modifier.padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
					p.points.asReversed().forEach { point ->
						Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
							Text(formatDate(point.date), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.weight(1f))
							Text(p.valueText(point.value), style = MaterialTheme.typography.titleSmall, color = zoneColor(point.zone))
						}
					}
					if (p.skipped > 0) {
						Text(
							pluralStringResource(R.plurals.labs_skipped, p.skipped, p.skipped, p.unit),
							style = MaterialTheme.typography.bodySmall,
							color = colors.onSurfaceVariant,
						)
					}
				}
			}
		}
	}
}

/** Точка цвета зоны; без нормы — контур. */
@Composable
internal fun ZoneDot(zone: Zone?) {
	val color = zone?.let { com.example.openhealth.ui.common.zonePalette().of(it) } ?: MaterialTheme.colorScheme.outlineVariant
	Box(Modifier.size(12.dp).clip(CircleShape).background(color))
}

/**
 * Карточка «Сводки»: показатели, последнее значение которых вне нормы, худшие сверху. Касание открывает «Анализы» →
 * «Показатели» ([onOpen]; `null` — вкладка «Анализы» скрыта).
 */
@Composable
fun LabOutsideCard(parameters: List<LabParameter>, onOpen: ((String?) -> Unit)?, modifier: Modifier = Modifier) {
	val outside = remember(parameters) { LabStats.outside(parameters) }
	if (outside.isEmpty()) return
	val colors = MaterialTheme.colorScheme
	Surface(
		onClick = { onOpen?.invoke(null) },
		enabled = onOpen != null,
		modifier = modifier.fillMaxWidth(),
		shape = MaterialTheme.shapes.extraLarge,
		color = colors.surfaceContainer,
	) {
		Column(Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
			Row(verticalAlignment = Alignment.CenterVertically) {
				Icon(ActionIcons.analysis, contentDescription = null, tint = colors.primary)
				Spacer(Modifier.width(12.dp))
				Column(Modifier.weight(1f)) {
					Text(stringResource(R.string.labs_outside_card_title), style = MaterialTheme.typography.titleMediumEmphasized)
					Text(
						pluralStringResource(R.plurals.labs_outside_card_text, outside.size, outside.size),
						style = MaterialTheme.typography.bodySmall,
						color = colors.onSurfaceVariant,
					)
				}
			}
			outside.take(6).forEach { p ->
				// Строка открывает свой показатель раскрытым
				Row(
					Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).then(if (onOpen != null) Modifier.clickable { onOpen(p.key) } else Modifier).padding(vertical = 4.dp),
					verticalAlignment = Alignment.CenterVertically,
				) {
					ZoneDot(p.zone)
					Spacer(Modifier.width(12.dp))
					Text(p.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
					Text(formatDate(p.latest.date), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
					Spacer(Modifier.width(12.dp))
					Text(p.valueText(), style = MaterialTheme.typography.titleSmall, color = zoneColor(p.zone))
				}
			}
			if (onOpen != null) {
				TextButton(onClick = { onOpen(null) }, modifier = Modifier.align(Alignment.End)) {
					Text(stringResource(R.string.labs_outside_card_open))
				}
			}
		}
	}
}
