@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.labs

import com.example.openhealth.domain.UnitText
import com.example.openhealth.ui.common.ReleaseFocusOnScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.material3.IconButton
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import com.example.openhealth.ui.common.AppTextField
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.example.openhealth.ui.common.ContentMaxWidth
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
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
import androidx.compose.animation.animateContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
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
	listOf(formatAmount(value), UnitText.display(unit)).filter { it.isNotBlank() }.joinToString(" ")

/**
 * Вкладка «Показатели»: каждый параметр за все наборы — плитка с последним значением, отметкой зоны, давностью и
 * мини-графиком тренда. Сверху — что вне нормы сейчас, ниже — по группам справочника. Касание плитки открывает окно
 * показателя с подробным графиком и всеми значениями ([focus]); открытый снаружи (из набора, из «Сводки») показатель
 * сначала прокручивается в вид.
 */
@Composable
internal fun ParametersList(
	parameters: List<LabParameter>,
	catalog: ReferenceCatalog?,
	padding: PaddingValues,
	focus: String?,
	onFocus: (String?) -> Unit,
	state: LazyListState = rememberLazyListState(),
	/** Наборы: в истории показателя у каждого значения — его набор (название, лаборатория), его можно открыть. */
	panels: List<com.example.openhealth.domain.LabPanel> = emptyList(),
	/** Открыть набор и в нём значение этого показателя: набор, ключ показателя. */
	onOpenPanel: ((String, String) -> Unit)? = null,
	/** Срок из настроек профиля: показатели без значений за столько месяцев — в конце, в разделе «Устаревшие»; 0 — не отделять. */
	staleMonths: Int = LabStats.DEFAULT_STALE_MONTHS,
) {
	val language = stringResource(R.string.catalog_language)
	val other = stringResource(R.string.labs_group_other)
	val today = remember { java.time.LocalDate.now() }
	// Поиск по названию и написаниям справочника: сужает все разделы, включая «Вне нормы» и устаревшие
	var query by rememberSaveable { mutableStateOf("") }
	var searchOpen by rememberSaveable { mutableStateOf(false) }
	val found = remember(parameters, query) { LabStats.search(parameters, query) }
	val (fresh, stale) = remember(found, staleMonths, today) {
		LabStats.splitStale(found, today, staleMonths).let { (fresh, stale) -> fresh to stale.sortedByDescending { it.latest.date } }
	}
	val outside = remember(fresh) { LabStats.outside(fresh) }
	// Вид: плитки или список строк — настройка приложения, переключается над списком
	val settingsRepo = LocalContext.current.app.settings
	val asList by remember(settingsRepo) { settingsRepo.settings.map { it.labParametersAsList } }.collectAsState(initial = false)
	val viewScope = rememberCoroutineScope()
	fun grouped(items: List<LabParameter>): List<Pair<String, List<LabParameter>>> {
		val order = catalog?.groups?.keys?.toList().orEmpty()
		return items.groupBy { it.lab?.group?.takeIf { g -> g in order } }
			.toList()
			.sortedBy { (group, _) -> group?.let(order::indexOf) ?: Int.MAX_VALUE }
			.map { (group, items) -> (catalog?.groupName(group, language) ?: other) to items }
	}
	val groups = remember(fresh, catalog, language) { grouped(fresh) }
	// Устаревшие — тоже по группам справочника, внутри группы свежие сверху
	val staleGroups = remember(stale, catalog, language) { grouped(stale) }
	// Материал у показателей, которые без него легко спутать («Эритроциты» крови и мочи)
	val specimens = remember(parameters) { LabStats.specimenLabels(parameters) }
	// Плиток в ряд: две на телефоне, больше — на широком экране (но не шире ContentMaxWidth)
	val width = minOf(LocalConfiguration.current.screenWidthDp, ContentMaxWidth.value.toInt())
	val columns = if (asList) 1 else (width / 170).coerceIn(2, 4)
	// Открытый касанием в самом списке — без прокрутки
	var tapped by remember { mutableStateOf<String?>(null) }
	LaunchedEffect(focus, parameters.isEmpty()) {
		val key = focus ?: return@LaunchedEffect
		if (key == tapped) return@LaunchedEffect
		// Первая строка — поиск и переключатель вида
		var index = 1 + if (outside.isNotEmpty()) 1 + (outside.size + columns - 1) / columns else 0
		for ((_, items) in groups) {
			index += 1
			val at = items.indexOfFirst { it.key == key }
			if (at >= 0) { state.animateScrollToItem(index + at / columns); break }
			index += (items.size + columns - 1) / columns
		}
		for ((_, items) in staleGroups) {
			index += 1
			val at = items.indexOfFirst { it.key == key }
			if (at >= 0) { state.animateScrollToItem(index + at / columns); break }
			index += (items.size + columns - 1) / columns
		}
	}
	fun open(key: String) {
		tapped = key
		onFocus(key)
	}
	val outsideTitle = stringResource(R.string.labs_outside_title)
	val focusManager = LocalFocusManager.current
	ReleaseFocusOnScroll(state.interactionSource)
	ContentWidth(Modifier.imePadding()) {
		LazyColumn(
			Modifier.fillMaxSize(),
			state = state,
			contentPadding = listPadding(padding),
			verticalArrangement = Arrangement.spacedBy(8.dp),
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
			// Поиск и вид — один ряд над списком; при открытии вкладки он уже прокручен вверх и не мешает
			item(key = "controls") {
				ParametersControls(
					asList = asList,
					onViewChange = { list -> viewScope.launch { settingsRepo.setLabParametersAsList(list) } },
					searchOpen = searchOpen,
					onSearchOpen = { open ->
						searchOpen = open
						if (!open) { query = ""; focusManager.clearFocus() }
					},
					query = query,
					onQuery = { query = it },
					onSearch = { focusManager.clearFocus() },
				)
			}
			if (found.isEmpty()) {
				item(key = "not-found") {
					Text(
						stringResource(R.string.labs_params_not_found),
						style = MaterialTheme.typography.bodyLarge,
						color = MaterialTheme.colorScheme.onSurfaceVariant,
						modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
						textAlign = androidx.compose.ui.text.style.TextAlign.Center,
					)
				}
			}
			/** Раздел показателей; [muted] — устаревшие: подзаголовок группы и приглушённые цвета. */
			fun section(title: String, keyPrefix: String, items: List<LabParameter>, muted: Boolean = false) {
				// Заголовок группы прилипает к верху, пока листается её список: видно, какую группу смотришь
				stickyHeader(key = "h-$keyPrefix$title") {
					Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
						if (muted) {
							Text(
								stringResource(R.string.labs_stale_group, title),
								style = MaterialTheme.typography.titleMediumEmphasized,
								color = MaterialTheme.colorScheme.onSurfaceVariant,
								modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 4.dp),
							)
						} else {
							SectionHeader(title)
						}
					}
				}
				val look = if (muted) Modifier.muted() else Modifier
				if (asList) {
					items.forEach { p ->
						item(key = keyPrefix + p.key) {
							ParameterRow(p, specimens[p.key], onClick = { open(p.key) }, modifier = Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null).then(look))
						}
					}
					return
				}
				items.chunked(columns).forEach { row ->
					item(key = keyPrefix + row.first().key) {
						Row(Modifier.fillMaxWidth().animateItem(fadeInSpec = null, fadeOutSpec = null).then(look), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
							row.forEach { p -> ParameterTile(p, specimens[p.key], onClick = { open(p.key) }, modifier = Modifier.weight(1f)) }
							repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
						}
					}
				}
			}
			if (outside.isNotEmpty()) section(outsideTitle, "out-", outside)
			groups.forEach { (title, items) -> section(title, "", items) }
			staleGroups.forEach { (title, items) -> section(title, "old-", items, muted = true) }
		}
	}
	parameters.firstOrNull { it.key == focus }?.let { p ->
		val byId = remember(panels) { panels.associateBy { it.id } }
		ParameterSheet(
			p,
			panels = byId,
			onOpenPanel = onOpenPanel?.let { open -> { id: String -> tapped = null; onFocus(null); open(id, p.key) } },
			onDismiss = { tapped = null; onFocus(null) },
		)
	}
}

/**
 * Ряд над «Показателями»: слева круглая кнопка поиска, справа вид — плитки или список (связанные кнопки, как у других
 * выборов приложения). Кнопка поиска раскрывает под рядом поле ввода и ставит в него курсор; повторное нажатие или
 * крестик в пустом поле — закрывает поиск и сбрасывает запрос.
 */
@Composable
private fun ParametersControls(
	asList: Boolean,
	onViewChange: (Boolean) -> Unit,
	searchOpen: Boolean,
	onSearchOpen: (Boolean) -> Unit,
	query: String,
	onQuery: (String) -> Unit,
	onSearch: () -> Unit,
) {
	val focus = remember { FocusRequester() }
	// Курсор — в поле сразу при открытии (не при возврате на экран с уже открытым поиском)
	var justOpened by remember { mutableStateOf(false) }
	Column(Modifier.fillMaxWidth()) {
		Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
			ToggleButton(
				checked = searchOpen,
				onCheckedChange = { open -> justOpened = open; onSearchOpen(open) },
				contentPadding = PaddingValues(horizontal = 14.dp),
			) {
				Icon(
					if (searchOpen) Icons.Rounded.SearchOff else ActionIcons.search,
					contentDescription = stringResource(R.string.labs_params_search),
					modifier = Modifier.size(ToggleButtonDefaults.IconSize),
				)
			}
			Spacer(Modifier.weight(1f))
			com.example.openhealth.ui.common.ConnectedChoice(
				options = listOf(false to stringResource(R.string.labs_view_tiles), true to stringResource(R.string.labs_view_list)),
				selected = asList,
				onSelect = onViewChange,
				fillWidth = false,
				icons = listOf(Icons.Rounded.GridView, Icons.AutoMirrored.Rounded.ViewList),
			)
		}
		AnimatedVisibility(
			visible = searchOpen,
			enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
			exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
		) {
			AppTextField(
				value = query,
				onValueChange = onQuery,
				modifier = Modifier.fillMaxWidth().padding(top = 8.dp).focusRequester(focus),
				placeholder = { Text(stringResource(R.string.labs_params_search)) },
				trailingIcon = {
					// Есть текст — стирает его, пустое поле — закрывает поиск
					IconButton(onClick = { if (query.isEmpty()) onSearchOpen(false) else onQuery("") }) {
						Icon(Icons.Rounded.Close, stringResource(if (query.isEmpty()) R.string.close else R.string.date_clear))
					}
				},
				singleLine = true,
				keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
				keyboardActions = KeyboardActions(onSearch = { onSearch() }),
			)
			LaunchedEffect(Unit) {
				if (justOpened) { focus.requestFocus(); justOpened = false }
			}
		}
	}
}

/**
 * Строка показателя (вид «список»): мини-график, название и давность, последнее значение с единицей и отметкой зоны.
 * Касание открывает окно показателя, как у плитки.
 */
@Composable
private fun ParameterRow(p: LabParameter, specimen: com.example.openhealth.domain.LabSpecimen?, onClick: () -> Unit, modifier: Modifier = Modifier) {
	val colors = MaterialTheme.colorScheme
	Surface(onClick = onClick, modifier = modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = colors.surfaceContainerHigh) {
		Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
			Box(Modifier.size(width = 64.dp, height = 40.dp).clip(MaterialTheme.shapes.small).background(colors.surfaceContainerHighest), contentAlignment = Alignment.Center) {
				// Одно значение — тоже график: точка посередине среди полосы нормы
				LabSparkline(p, Modifier.fillMaxSize().padding(vertical = 2.dp), lineWidth = 2.dp, dotRadius = 3.5.dp, guide = false)
			}
			Spacer(Modifier.width(12.dp))
			// Название — на всю ширину справа от графика; ниже давность слева и значение в правом нижнем углу
			Column(Modifier.weight(1f)) {
				Text(p.name, style = MaterialTheme.typography.bodyLarge)
				specimen?.let { specimenLabel(it) }?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant) }
				Row(verticalAlignment = Alignment.CenterVertically) {
					Text(agoText(p.latest.date), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, modifier = Modifier.weight(1f).padding(end = 8.dp))
					Text(p.valueText(), style = MaterialTheme.typography.titleMediumEmphasized, color = zoneColor(p.zone))
					Spacer(Modifier.width(6.dp))
					ZoneMark(p.zone, p.latest.flag, 10.dp)
				}
			}
		}
	}
}

/** «сегодня», «вчера», «15 дн. назад», «3 мес. назад», «2 г. назад». */
@Composable
internal fun agoText(date: LocalDate, today: LocalDate = LocalDate.now()): String {
	val days = ChronoUnit.DAYS.between(date, today)
	return when {
		days <= 0L -> stringResource(R.string.labs_ago_today)
		days == 1L -> stringResource(R.string.labs_ago_yesterday)
		days < 45L -> stringResource(R.string.labs_ago_days, days.toInt())
		days < 365L -> stringResource(R.string.labs_ago_months, (days / 30).toInt())
		else -> stringResource(R.string.labs_ago_years, (days / 365).toInt())
	}
}

/**
 * Плитка показателя: название, мини-график от края до края с полосой нормы, а в правом нижнем углу — крупное последнее
 * значение с отметкой зоны (кружок — в норме, треугольник вверх или вниз — выше или ниже нормы) и давность.
 */
@Composable
private fun ParameterTile(p: LabParameter, specimen: com.example.openhealth.domain.LabSpecimen?, onClick: () -> Unit, modifier: Modifier = Modifier) {
	val colors = MaterialTheme.colorScheme
	Surface(onClick = onClick, modifier = modifier, shape = MaterialTheme.shapes.large, color = colors.surfaceContainer) {
		Column {
			Text(
				p.name,
				style = MaterialTheme.typography.titleSmall,
				maxLines = 2,
				minLines = 2,
				overflow = TextOverflow.Ellipsis,
				modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 12.dp),
			)
			// Материал, если без него показатель легко спутать: «моча», «кровь»
			specimen?.let { specimenLabel(it) }?.let {
				Text(it, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 14.dp))
			}
			// Мини-график от края до края, под ним в правом нижнем углу — значение и давность
			LabSparkline(p, Modifier.fillMaxWidth().height(44.dp).padding(top = 6.dp))
			Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 10.dp), horizontalAlignment = Alignment.End) {
				Row(verticalAlignment = Alignment.CenterVertically) {
					Text(
						formatAmount(p.latest.value),
						style = MaterialTheme.typography.headlineSmallEmphasized,
						color = zoneColor(p.zone),
						maxLines = 1,
					)
					if (p.unit.isNotBlank()) Text(
						" " + UnitText.display(p.unit),
						style = MaterialTheme.typography.labelMedium,
						color = colors.onSurfaceVariant,
						maxLines = 1,
						overflow = TextOverflow.Ellipsis,
						modifier = Modifier.weight(1f, fill = false),
					)
					Spacer(Modifier.width(6.dp))
					ZoneMark(p.zone, p.latest.flag)
				}
				Text(
					agoText(p.latest.date),
					style = MaterialTheme.typography.bodySmall,
					color = colors.onSurfaceVariant,
					maxLines = 1,
					overflow = TextOverflow.Ellipsis,
				)
			}
		}
	}
}

/**
 * Отметка зоны значения: кружок — в норме, треугольник вершиной вверх или вниз — выше или ниже нормы, цветом зоны.
 * Без нормы — ничего.
 */
@Composable
internal fun ZoneMark(zone: Zone?, flag: LabFlag, size: androidx.compose.ui.unit.Dp = 12.dp) {
	val color = zone?.let { com.example.openhealth.ui.common.zonePalette().of(it) } ?: return
	val description = flagText(flag)
	androidx.compose.foundation.Canvas(Modifier.size(size).semantics { contentDescription = description }) {
		when (flag) {
			LabFlag.ABOVE, LabFlag.BELOW -> {
				// Равносторонний треугольник со скруглёнными углами: заливка меньшего треугольника и обводка
				// с круглыми стыками толщиной 2r дают углы радиуса r ровно в исходных границах
				val up = flag == LabFlag.ABOVE
				val side = this.size.width
				val h = side * kotlin.math.sqrt(3f) / 2
				val cx = side / 2
				val cy = this.size.height / 2 + if (up) h / 6 else -h / 6 // центр треугольника
				val inner = side / (2 * kotlin.math.sqrt(3f))
				val r = side * 0.14f
				val k = (inner - r) / inner
				val dir = if (up) -1f else 1f
				val pts = listOf(
					cx to cy + dir * h * 2 / 3,
					cx + side / 2 to cy - dir * h / 3,
					cx - side / 2 to cy - dir * h / 3,
				).map { (x, y) -> androidx.compose.ui.geometry.Offset(cx + (x - cx) * k, cy + (y - cy) * k) }
				val path = androidx.compose.ui.graphics.Path().apply {
					moveTo(pts[0].x, pts[0].y); lineTo(pts[1].x, pts[1].y); lineTo(pts[2].x, pts[2].y); close()
				}
				drawPath(path, color)
				drawPath(path, color, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2 * r, join = androidx.compose.ui.graphics.StrokeJoin.Round))
			}
			else -> drawCircle(color)
		}
	}
}

/**
 * Окно показателя: последнее значение с нормой, подробный график и все значения от новых к старым. Палец на графике
 * подсвечивает строку значения; строки раскрываются независимо (норма значения, набор, «Открыть набор»).
 */
@Composable
internal fun ParameterSheet(
	p: LabParameter,
	panels: Map<String, com.example.openhealth.domain.LabPanel>,
	onOpenPanel: ((String) -> Unit)?,
	onDismiss: () -> Unit,
) {
	val colors = MaterialTheme.colorScheme
	// Раскрытые строки истории: норма этого значения, набор и лаборатория; открытые не сворачиваются сами
	var expanded by remember(p.key) { mutableStateOf(emptySet<String>()) }
	// Значение, выбранное пальцем на графике (индекс в p.points)
	var selected by remember(p.key) { mutableStateOf<Int?>(null) }
	androidx.compose.material3.ModalBottomSheet(
		onDismissRequest = onDismiss,
		sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
		containerColor = colors.surfaceContainerLow,
	) {
		Column(
			Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 24.dp),
			verticalArrangement = Arrangement.spacedBy(12.dp),
		) {
			Text(p.name, style = MaterialTheme.typography.headlineSmall)
			Row(verticalAlignment = Alignment.CenterVertically) {
				Text(formatAmount(p.latest.value), style = MaterialTheme.typography.displaySmallEmphasized)
				if (p.unit.isNotBlank()) Text(" " + UnitText.display(p.unit), style = MaterialTheme.typography.titleMedium, color = colors.onSurfaceVariant)
				Spacer(Modifier.width(10.dp))
				ZoneMark(p.zone, p.latest.flag, 16.dp)
			}
			Text(
				listOfNotNull(
					formatDate(p.latest.date),
					flagText(p.latest.flag).takeIf { p.latest.flag == LabFlag.ABOVE || p.latest.flag == LabFlag.BELOW },
					referenceText(p.latest.refMin, p.latest.refMax),
				).joinToString(" · "),
				style = MaterialTheme.typography.bodyMedium,
				color = colors.onSurfaceVariant,
			)
			// График и при одном значении: точка среди зон
			LabTrendChart(p.points, Modifier.fillMaxWidth().padding(vertical = 8.dp), unit = UnitText.display(p.unit), selected = selected, onSelect = { selected = it })
			Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
				p.points.asReversed().forEachIndexed { index, point ->
					val rowKey = point.panelId + point.date
					val open = rowKey in expanded
					val pointIndex = p.points.lastIndex - index
					val highlighted = selected == pointIndex
					val panel = panels[point.panelId]
					val background by androidx.compose.animation.animateColorAsState(
						when {
							highlighted -> colors.secondaryContainer
							open -> colors.surfaceContainerHigh
							else -> colors.surfaceContainer
						},
						label = "historyRow",
					)
					Surface(
						onClick = {
							expanded = if (open) expanded - rowKey else expanded + rowKey
							if (!open) selected = pointIndex
						},
						shape = ListItemDefaults.segmentedShapes(index, p.points.size).shape,
						color = background,
						contentColor = if (highlighted) colors.onSecondaryContainer else colors.onSurface,
						modifier = Modifier.fillMaxWidth(),
					) {
						// Дата видна всегда: логотип маленький и без широких отступов, значение при нехватке места сокращается.
						// Открытая строка компактна: под логотипом — лаборатория, рядом — норма и «Открыть набор» в одну строку
						Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 6.dp).animateContentSize()) {
							Row(Modifier.heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
								LabPanelIcon(panel?.imagePath, size = 28.dp)
								Spacer(Modifier.width(10.dp))
								Text(formatDate(point.date), style = MaterialTheme.typography.bodyLarge, maxLines = 1, softWrap = false)
								Spacer(Modifier.width(8.dp))
								// Число крупно, единица мельче; не хватает места — единица переносится под число, ничего не обрезается
								val unitStyle = MaterialTheme.typography.labelMedium.toSpanStyle()
								Text(
									androidx.compose.ui.text.buildAnnotatedString {
										append(formatAmount(point.value))
										if (p.unit.isNotBlank()) {
											append(" ")
											pushStyle(unitStyle)
											append(UnitText.display(p.unit))
											pop()
										}
									},
									style = MaterialTheme.typography.titleMedium,
									color = zoneColor(point.zone),
									textAlign = androidx.compose.ui.text.style.TextAlign.End,
									modifier = Modifier.weight(1f),
								)
								Spacer(Modifier.width(6.dp))
								Box(Modifier.size(12.dp), contentAlignment = Alignment.Center) { ZoneMark(point.zone, point.flag, 10.dp) }
							}
							if (open) {
								// Под логотипом — лаборатория в одну строку и норма этого значения (из бланка или справочника); справа — переход к набору
								Row(verticalAlignment = Alignment.CenterVertically) {
									Column(Modifier.weight(1f).padding(start = 2.dp)) {
										panel?.laboratory?.takeIf { it.isNotBlank() }?.let { lab ->
											Text(lab, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
										}
										Text(
											referenceText(point.refMin, point.refMax) ?: stringResource(R.string.labs_flag_none),
											style = MaterialTheme.typography.bodyMedium,
											color = colors.onSurfaceVariant,
										)
									}
									if (onOpenPanel != null && panel != null) {
										TextButton(
											onClick = { onOpenPanel(panel.id) },
											contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp),
										) { Text(stringResource(R.string.labs_open_panel)) }
									}
								}
							}
						}
					}
				}
			}
			if (p.skipped > 0) {
				Text(
					pluralStringResource(R.plurals.labs_skipped, p.skipped, p.skipped, UnitText.display(p.unit)),
					style = MaterialTheme.typography.bodySmall,
					color = colors.onSurfaceVariant,
				)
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
					// Мини-график тренда слева, как миниатюра; у единственного значения — просто отметка зоны
					Box(Modifier.size(width = 56.dp, height = 36.dp).clip(MaterialTheme.shapes.small).background(colors.surfaceContainerHigh), contentAlignment = Alignment.Center) {
						if (p.points.size > 1) LabSparkline(p, Modifier.fillMaxSize().padding(vertical = 2.dp), lineWidth = 2.dp, dotRadius = 3.5.dp, guide = false)
						else ZoneMark(p.zone, p.latest.flag)
					}
					Spacer(Modifier.width(12.dp))
					Column(Modifier.weight(1f)) {
						Text(p.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
						Text(agoText(p.latest.date), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
					}
					Spacer(Modifier.width(12.dp))
					Text(p.valueText(), style = MaterialTheme.typography.titleSmall)
					Spacer(Modifier.width(6.dp))
					ZoneMark(p.zone, p.latest.flag, 10.dp)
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

/** Приглушённые цвета (устаревшие показатели): насыщенность снижена, оттенок зон ещё различим. */
private val MutedPaint = androidx.compose.ui.graphics.Paint().apply {
	colorFilter = androidx.compose.ui.graphics.ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix().apply { setToSaturation(0.3f) })
	alpha = 0.85f
}

private fun Modifier.muted(): Modifier = drawWithContent {
	drawIntoCanvas { canvas ->
		canvas.saveLayer(androidx.compose.ui.geometry.Rect(androidx.compose.ui.geometry.Offset.Zero, size), MutedPaint)
		drawContent()
		canvas.restore()
	}
}
