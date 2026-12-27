package com.example.openhealth.ui.references

import com.example.openhealth.domain.UnitText
import com.example.openhealth.ui.common.ReleaseFocusOnScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.app
import com.example.openhealth.domain.CatalogLab
import com.example.openhealth.domain.NormContext
import com.example.openhealth.domain.NormRule
import com.example.openhealth.domain.Norms
import com.example.openhealth.domain.ReferenceCatalog
import com.example.openhealth.domain.ReferenceZones
import com.example.openhealth.domain.Sex
import com.example.openhealth.ui.common.AppTextField
import com.example.openhealth.ui.common.BackButton
import com.example.openhealth.ui.common.ContentWidth
import com.example.openhealth.ui.common.SectionHeader
import com.example.openhealth.ui.common.formatAmount
import com.example.openhealth.ui.common.rowColors
import com.example.openhealth.ui.labs.rememberNormContext
import com.example.openhealth.ui.labs.specimenLabel
import com.example.openhealth.ui.profiles.IconBadge
import java.math.BigDecimal

/**
 * Весь справочник анализов: поиск по названиям и сокращениям, параметры по группам. У каждого — норма для этого профиля,
 * а в карточке — все правила справочника (пол, возраст, беременность, регион), материал, единицы и пояснение.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CatalogScreen(profileId: String, onBack: () -> Unit) {
	val app = LocalContext.current.app
	val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
	val catalog by app.catalog.catalog.collectAsState()
	LaunchedEffect(Unit) { app.catalog.load() }
	val profileFlow = remember(profileId) { app.registry.profile(profileId) }
	val profile by profileFlow.collectAsState(initial = null)
	val norms = rememberNormContext(profile)
	val language = stringResource(R.string.catalog_language)
	var query by rememberSaveable { mutableStateOf("") }
	var open by remember { mutableStateOf<CatalogLab?>(null) }

	// Без запроса — все параметры по группам в порядке справочника; с запросом — найденные по рангу
	val sections: List<Pair<String?, List<CatalogLab>>> = remember(catalog, query, language) {
		if (query.isNotBlank()) listOf(null to catalog.search(query, language, limit = 60))
		else catalog.labs.groupBy { it.group }.toList()
			.sortedBy { (group, _) -> catalog.groups.keys.indexOf(group).let { if (it < 0) Int.MAX_VALUE else it } }
			.map { (group, labs) -> catalog.groupName(group, language) to labs }
	}
	val other = stringResource(R.string.catalog_other_group)

	Scaffold(
		modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
		topBar = {
			LargeFlexibleTopAppBar(
				title = { Text(stringResource(R.string.catalog_title)) },
				subtitle = { Text(stringResource(R.string.catalog_count, catalog.labs.size)) },
				navigationIcon = { BackButton(onBack) },
				scrollBehavior = scrollBehavior,
			)
		},
		containerColor = MaterialTheme.colorScheme.background,
	) { padding ->
		ContentWidth(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()).imePadding()) {
			val list = rememberLazyListState()
			ReleaseFocusOnScroll(list.interactionSource)
			LazyColumn(
				Modifier.fillMaxSize(),
				state = list,
				contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, padding.calculateBottomPadding() + 32.dp),
				verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
			) {
				item(key = "search") {
					AppTextField(
						value = query,
						onValueChange = { query = it },
						modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
						icon = Icons.Default.Search,
						placeholder = { Text(stringResource(R.string.catalog_search)) },
						trailingIcon = if (query.isEmpty()) null else {
							{ IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, stringResource(R.string.date_clear)) } }
						},
						singleLine = true,
						keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
					)
				}
				if (sections.all { it.second.isEmpty() }) {
					item(key = "empty") {
						Text(
							stringResource(R.string.catalog_empty),
							style = MaterialTheme.typography.bodyMedium,
							color = MaterialTheme.colorScheme.onSurfaceVariant,
							modifier = Modifier.padding(16.dp),
						)
					}
				}
				sections.forEach { (title, labs) ->
					if (query.isBlank()) item(key = "h-" + (title ?: other)) { SectionHeader(title ?: other) }
					labs.forEachIndexed { index, lab ->
						item(key = lab.code) {
							SegmentedListItem(
								onClick = { open = lab },
								shapes = ListItemDefaults.segmentedShapes(index, labs.size),
								colors = rowColors(),
								leadingContent = { IconBadge(Icons.Default.Science) },
								supportingContent = { LabSummary(lab, norms) },
							) { Text(lab.name(language), style = MaterialTheme.typography.titleMedium) }
						}
					}
				}
			}
		}
	}

	open?.let { lab -> CatalogLabSheet(lab, catalog, norms, language) { open = null } }
}

/** Подпись строки: сокращения, материал и норма для профиля (или «нормы нет»). */
@Composable
private fun LabSummary(lab: CatalogLab, norms: NormContext?) {
	val details = listOfNotNull(
		lab.aliases.take(3).joinToString(", ").ifBlank { null },
		specimenLabel(lab.specimen),
	).joinToString(" · ")
	Column {
		if (details.isNotBlank()) Text(details, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
		val zones = norms?.let { lab.zonesFor(it) }
		when {
			zones != null -> Text(rangeText(zones.green, lab.unit.ifBlank { null }), color = MaterialTheme.colorScheme.primary)
			lab.norms.isEmpty() -> Text(
				UnitText.display(lab.unit).ifBlank { stringResource(R.string.catalog_no_norms_short) },
				style = MaterialTheme.typography.bodySmall,
				color = MaterialTheme.colorScheme.onSurfaceVariant,
			)
			else -> Text(
				listOfNotNull(stringResource(R.string.catalog_norms_other), UnitText.display(lab.unit).ifBlank { null }).joinToString(" · "),
				style = MaterialTheme.typography.bodySmall,
				color = MaterialTheme.colorScheme.onSurfaceVariant,
			)
		}
	}
}

/** Карточка параметра: названия, единицы, материал, пояснение и все правила норм; подходящее профилю — выделено. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CatalogLabSheet(lab: CatalogLab, catalog: ReferenceCatalog, norms: NormContext?, language: String, onDismiss: () -> Unit) {
	val picked = norms?.let { Norms.pick(lab.norms, it) }
	ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
		Column(
			Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 24.dp),
			verticalArrangement = Arrangement.spacedBy(12.dp),
		) {
			Column {
				Text(lab.name(language), style = MaterialTheme.typography.headlineSmall)
				val second = lab.names.filterKeys { it != language }.values.firstOrNull { it != lab.name(language) }
				if (second != null) Text(second, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
			}
			lab.description[language]?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
			if (lab.aliases.isNotEmpty()) Fact(stringResource(R.string.catalog_aliases), lab.aliases.joinToString(", "))
			listOfNotNull(
				specimenLabel(lab.specimen)?.let { stringResource(R.string.catalog_specimen) to it },
				UnitText.display(lab.unit).ifBlank { null }?.let { stringResource(R.string.catalog_unit) to it },
				catalog.groupName(lab.group, language)?.let { stringResource(R.string.catalog_group) to it },
			).forEach { (label, value) -> Fact(label, value) }
			if (lab.units.isNotEmpty()) {
				Fact(stringResource(R.string.catalog_units_other), lab.units.entries.joinToString("\n") { (u, k) -> "1 ${UnitText.display(u)} = ${formatAmount(k)} ${UnitText.display(lab.unit)}" })
			}
			lab.molarMass?.let { Fact(stringResource(R.string.catalog_molar), stringResource(R.string.catalog_molar_value, formatAmount(it))) }

			Text(stringResource(R.string.catalog_norms), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 4.dp))
			if (lab.norms.isEmpty()) {
				Text(stringResource(R.string.catalog_no_norms), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
			}
			lab.norms.sortedByDescending { it === picked }.forEach { rule -> RuleCard(rule, lab.unit.ifBlank { null }, catalog, language, current = rule === picked) }
			Text(stringResource(R.string.catalog_disclaimer), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
		}
	}
}

@Composable
private fun Fact(label: String, value: String) {
	Column {
		Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
		Text(value, style = MaterialTheme.typography.bodyLarge)
	}
}

/** Одно правило: для кого (пол, возраст, беременность, регион), норма и внешние зоны, пояснение. */
@Composable
private fun RuleCard(rule: NormRule, unit: String?, catalog: ReferenceCatalog, language: String, current: Boolean) {
	Surface(
		Modifier.fillMaxWidth(),
		shape = MaterialTheme.shapes.large,
		color = if (current) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
		contentColor = if (current) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
	) {
		Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
			Row {
				Text(ruleCondition(rule, catalog, language), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
				if (current) Text(stringResource(R.string.catalog_rule_current), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
			}
			Text(rangeText(rule.zones.green, unit), style = MaterialTheme.typography.titleMedium)
			outerZones(rule.zones)?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
			if (rule.note(language).isNotBlank()) Text(rule.note(language), style = MaterialTheme.typography.bodySmall)
		}
	}
}

@Composable
private fun outerZones(zones: ReferenceZones): String? = if (!zones.hasOuterZones) null else outerZonesText(zones)

/** «Женщины · 12–15 лет · II триместр · Международные» или «Все». */
@Composable
private fun ruleCondition(rule: NormRule, catalog: ReferenceCatalog, language: String): String {
	val parts = mutableListOf<String>()
	when (rule.sex) {
		Sex.FEMALE -> parts += stringResource(R.string.catalog_rule_female)
		Sex.MALE -> parts += stringResource(R.string.catalog_rule_male)
		Sex.UNSPECIFIED -> Unit
	}
	val from = rule.ageFrom?.let(::age)
	val to = rule.ageTo?.let(::age)
	when {
		from != null && to != null -> parts += stringResource(R.string.catalog_age_range, from, to)
		from != null -> parts += stringResource(R.string.catalog_age_from, from)
		to != null -> parts += stringResource(R.string.catalog_age_to, to)
	}
	when (rule.trimester) {
		null -> Unit
		0 -> parts += stringResource(R.string.catalog_pregnancy)
		else -> parts += stringResource(R.string.catalog_trimester, rule.trimester)
	}
	rule.regions.mapNotNull { catalog.regionName(it, language) }.takeIf { it.isNotEmpty() }?.let { parts += it.joinToString(", ") }
	return if (parts.isEmpty()) stringResource(R.string.catalog_rule_all) else parts.joinToString(" · ")
}

private fun age(years: BigDecimal): String = formatAmount(years)
