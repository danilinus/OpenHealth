package com.example.openhealth.ui.profiles

import com.example.openhealth.ui.common.localized
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import com.example.openhealth.R
import com.example.openhealth.ui.common.FitText
import com.example.openhealth.app
import com.example.openhealth.data.health.HealthConnectState
import com.example.openhealth.domain.BuiltinRecordType
import com.example.openhealth.ui.common.BackButton
import com.example.openhealth.ui.common.ConfirmDialog
import com.example.openhealth.ui.common.ContentWidth
import com.example.openhealth.ui.common.HealthConnectLogo
import com.example.openhealth.ui.common.SectionHeader
import com.example.openhealth.ui.common.TooltipIconButton
import com.example.openhealth.ui.common.rememberHaptics
import com.example.openhealth.ui.common.rowColors
import com.example.openhealth.ui.profile.recordIconFor
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalConfiguration
import com.example.openhealth.domain.RecordType
import com.example.openhealth.ui.summary.CalendarTarget
import com.example.openhealth.ui.summary.ItemHistoryList
import kotlinx.coroutines.flow.first
import com.example.openhealth.ui.common.TimelineEntry
import com.example.openhealth.ui.common.timelineDays
import com.example.openhealth.ui.common.toLocalDateTime
import com.example.openhealth.ui.profile.recordDetail
import com.example.openhealth.ui.profile.recordIcon
import java.time.LocalDate
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private const val HEALTH_CONNECT_PACKAGE = "com.google.android.apps.healthdata"

/**
 * Страница управления Health Connect для профиля. Две вкладки сверху: «Импорт» (загрузка данных в профиль: включение,
 * разрешения на чтение, типы данных, глазок скрытия, отключение с удалением) и «Экспорт» (отправка записей профиля: разрешение
 * на запись и типы данных). У каждой вкладки свои разрешения и свой список. Импорт включается для профиля на этом
 * устройстве; экспорт от него не зависит.
 *
 * Сетка: поля страницы 16 dp, внутри карточек и строк тоже 16 dp, поэтому подписи секций, текст карточки и текст строк стоят
 * на одной вертикали. Значки строк — круглые плашки одного размера.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HealthConnectScreen(profileId: String, onBack: () -> Unit) {
	val context = LocalContext.current
	val hc = context.app.healthConnect
	val scope = rememberCoroutineScope()
	val haptics = rememberHaptics()
	val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
	val state = remember { hc.state() }
	var enabled by remember { mutableStateOf(hc.enabled(profileId)) }
	var granted by remember { mutableStateOf(false) }
	var background by remember { mutableStateOf(false) }
	var history by remember { mutableStateOf(false) }
	var writeAllowed by remember { mutableStateOf(false) }
	var last by remember { mutableLongStateOf(hc.lastSync(profileId)) }
	var result by remember { mutableStateOf<Int?>(null) }
	var removed by remember { mutableStateOf<Int?>(null) }
	var busy by remember { mutableStateOf(false) }
	var askDisable by remember { mutableStateOf(false) }
	var askUnlink by remember { mutableStateOf(false) }
	var deleting by remember { mutableStateOf<BuiltinRecordType?>(null) }
	// Вид, чей список открыт, и откуда записи: true — загружены из Health Connect, false — свои, уходящие в него
	var listing by remember { mutableStateOf<Pair<BuiltinRecordType, Boolean>?>(null) }
	val pager = rememberPagerState { 2 }
	var counts by remember { mutableStateOf<Map<BuiltinRecordType, Int>?>(null) }
	var ownCounts by remember { mutableStateOf<Map<BuiltinRecordType, Int>?>(null) }
	val exporting = remember { mutableStateListOf<BuiltinRecordType>().apply { addAll(hc.exportKinds.filter { hc.exportEnabled(profileId, it) }) } }
	val skipped = remember { mutableStateListOf<BuiltinRecordType>().apply { addAll(hc.kinds.filter { !hc.importEnabled(profileId, it) }) } }

	fun syncNow() {
		scope.launch {
			busy = true
			result = hc.sync(profileId)
			last = hc.lastSync(profileId)
			busy = false
		}
	}

	suspend fun refreshAccess() {
		granted = hc.permissionsGranted()
		background = hc.backgroundGranted()
		history = hc.historyGranted()
		writeAllowed = hc.writeGranted()
	}

	val request = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) {
		scope.launch {
			refreshAccess()
			if (granted && enabled) syncNow()
			if (writeAllowed) runCatching { hc.exportIfEnabled(profileId) }
		}
	}
	LaunchedEffect(Unit) { refreshAccess() }
	// Счётчики обновляются после каждой сверки и после удаления
	LaunchedEffect(last, removed) {
		counts = hc.importedCounts(profileId)
		ownCounts = hc.ownCounts(profileId)
	}

	fun disable(removeData: Boolean) {
		enabled = false
		hc.setEnabled(profileId, false)
		if (removeData) scope.launch { result = null; removed = hc.removeImported(profileId) }
	}

	if (askDisable) {
		AlertDialog(
			onDismissRequest = { askDisable = false },
			title = { Text(stringResource(R.string.hc_disable_title)) },
			text = { Text(stringResource(R.string.hc_disable_text)) },
			confirmButton = { TextButton(onClick = { askDisable = false; disable(true) }) { Text(stringResource(R.string.hc_disable_remove)) } },
			dismissButton = { TextButton(onClick = { askDisable = false; disable(false) }) { Text(stringResource(R.string.hc_disable_keep)) } },
		)
	}
	if (askUnlink) {
		ConfirmDialog(
			title = stringResource(R.string.hc_unlink_title),
			text = stringResource(R.string.hc_unlink_text),
			confirmLabel = stringResource(R.string.hc_unlink_confirm),
			icon = Icons.Default.LinkOff,
			onConfirm = { askUnlink = false; disable(true) },
			onDismiss = { askUnlink = false },
		)
	}

	deleting?.let { kind ->
		ConfirmDialog(
			title = stringResource(R.string.hc_kind_delete_title),
			text = stringResource(R.string.hc_kind_delete_text, stringResource(kindLabel(kind))),
			confirmLabel = stringResource(R.string.hc_kind_delete_confirm),
			onConfirm = {
				deleting = null
				listing = null
				scope.launch {
					hc.removeImported(profileId, kind)
					if (kind !in skipped) skipped.add(kind)
					counts = hc.importedCounts(profileId)
				}
			},
			onDismiss = { deleting = null },
		)
	}
	listing?.let { (kind, imported) -> KindRecordsSheet(profileId, kind, imported, onDelete = if (imported) ({ deleting = kind }) else null) { listing = null } }

	Scaffold(
		modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
		topBar = {
			LargeFlexibleTopAppBar(
				title = { Text(stringResource(R.string.hc_title)) },
				navigationIcon = { BackButton(onBack) },
				scrollBehavior = scrollBehavior,
			)
		},
		containerColor = MaterialTheme.colorScheme.background,
	) { padding ->
		Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
			// Содержимое одной вкладки: у каждой свои разрешения и свой список
			val pageContent: @Composable (Int) -> Unit = { tab ->
				ContentWidth(Modifier.fillMaxSize()) {
					LazyColumn(
						Modifier.fillMaxSize(),
						contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, padding.calculateBottomPadding() + 32.dp),
						verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
					) {
					if (state != HealthConnectState.AVAILABLE) {
						item {
							StatusCard(active = false) {
								Text(
									stringResource(if (state == HealthConnectState.NEEDS_UPDATE) R.string.hc_needs_update else R.string.hc_unavailable),
									style = MaterialTheme.typography.titleMedium,
								)
								FilledTonalButton(
									onClick = {
										context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$HEALTH_CONNECT_PACKAGE")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
									},
									modifier = Modifier.fillMaxWidth(),
								) { Text(stringResource(R.string.hc_install)) }
							}
						}
						return@LazyColumn
					}

					if (tab == 0) {
						item {
							Text(
								stringResource(R.string.hc_hint),
								style = MaterialTheme.typography.bodySmall,
								color = MaterialTheme.colorScheme.onSurfaceVariant,
								modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
							)
						}
						removed?.let { count ->
							item { Text(stringResource(R.string.hc_removed, count), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp)) }
						}
						item { SectionHeader(stringResource(R.string.hc_access_title)) }
						item {
							AccessRow(0, 3, Icons.Default.Lock, stringResource(R.string.hc_access_data), stringResource(R.string.hc_need_permission), granted) { request.launch(hc.permissions) }
						}
						item {
							AccessRow(1, 3, Icons.Default.Sync, stringResource(R.string.hc_access_background), stringResource(R.string.hc_background_hint), background) { request.launch(setOf(hc.backgroundPermission)) }
						}
						item {
							AccessRow(2, 3, Icons.Default.History, stringResource(R.string.hc_access_history), stringResource(R.string.hc_history_hint), history) { request.launch(setOf(hc.historyPermission)) }
						}

						if (granted) {
							val allOn = hc.kinds.all { it !in skipped }
							item {
								SectionHeader(
									stringResource(R.string.hc_kinds_title),
									action = stringResource(if (allOn) R.string.hc_select_none else R.string.hc_select_all) to {
										hc.kinds.forEach { hc.setImportEnabled(profileId, it, !allOn) }
										skipped.clear()
										if (allOn) skipped.addAll(hc.kinds)
									},
								)
							}
							item { Caption(stringResource(R.string.hc_kinds_hint)) }
							// Сначала виды, по которым уже есть загруженные записи, потом остальные
							val known = counts
							if (known != null) {
								val (withData, withoutData) = hc.kinds.partition { (known[it] ?: 0) > 0 }
								kindBlocks("in", R.string.hc_kinds_with_data, R.string.hc_kinds_without_data, withData, withoutData) { index, count, kind ->
									KindRow(
										index = index, count = count, kind = kind,
										imported = known[kind] ?: 0, import = kind !in skipped,
										onImport = { on ->
											hc.setImportEnabled(profileId, kind, on)
											if (on) {
												skipped.remove(kind)
												// Включённый вид подтягивается сразу
												if (granted) syncNow()
											} else {
												skipped.add(kind)
											}
										},
										onOpen = { listing = kind to true },
										onDelete = { deleting = kind },
									)
								}
							}
						}

						// Отключение целиком — только пока связь включена; при выключенной данные удаляются по видам
						if (enabled) item { SectionHeader(stringResource(R.string.hc_danger_title)) }
						if (enabled) item {
							SegmentedListItem(
								onClick = { askUnlink = true },
								shapes = ListItemDefaults.segmentedShapes(0, 1),
								colors = rowColors(),
								leadingContent = { IconBadge(Icons.Default.LinkOff, MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer) },
								supportingContent = { Text(stringResource(R.string.hc_unlink_hint)) },
							) { Text(stringResource(R.string.hc_unlink), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error) }
						}
					} else {
						item { SectionHeader(stringResource(R.string.hc_export_access_title)) }
						item {
							AccessRow(0, 1, Icons.Default.Upload, stringResource(R.string.hc_export_access), stringResource(R.string.hc_export_access_hint), writeAllowed) {
								request.launch(hc.writePermissions)
							}
						}
						val allOn = hc.exportKinds.all { it in exporting }
						item {
							SectionHeader(
								stringResource(R.string.hc_kinds_title),
								action = stringResource(if (allOn) R.string.hc_select_none else R.string.hc_select_all) to {
									hc.exportKinds.forEach { hc.setExportEnabled(profileId, it, !allOn) }
									exporting.clear()
									if (!allOn) exporting.addAll(hc.exportKinds)
									if (!allOn && writeAllowed) scope.launch { runCatching { hc.exportIfEnabled(profileId) } }
								},
							)
						}
						item { Caption(stringResource(R.string.hc_export_hint)) }
						val own = ownCounts
						if (own != null) {
							val (withData, withoutData) = hc.exportKinds.partition { (own[it] ?: 0) > 0 }
							kindBlocks("out", R.string.hc_export_with_data, R.string.hc_export_without_data, withData, withoutData) { index, count, kind ->
								ExportRow(
									index = index, count = count, kind = kind, own = own[kind] ?: 0, export = kind in exporting,
										onOpen = { listing = kind to false },
									onExport = { on ->
										hc.setExportEnabled(profileId, kind, on)
										if (on) exporting.add(kind) else exporting.remove(kind)
										// Включённый вид уходит сразу, не дожидаясь следующей сверки
										if (on && writeAllowed) scope.launch { runCatching { hc.exportIfEnabled(profileId) } }
									},
								)
							}
						}
					}
				}
			}
			}
			if (state == HealthConnectState.AVAILABLE) {
				Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
					Box(Modifier.widthIn(max = com.example.openhealth.ui.common.ContentMaxWidth).fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp)) {
						val subtitle = when {
							!enabled -> stringResource(R.string.hc_status_off)
							last == 0L -> stringResource(R.string.hc_never)
							else -> stringResource(
								R.string.hc_last_sync,
								Instant.ofEpochMilli(last).atZone(ZoneId.systemDefault()).let { at ->
									// Сегодня — только время, раньше — только дата: строка должна уместиться рядом с переключателем
									if (at.toLocalDate() == java.time.LocalDate.now()) stringResource(R.string.calendar_taken_at, DateTimeFormatter.ofPattern("HH:mm").format(at))
									else com.example.openhealth.ui.common.formatShortDate(at.toLocalDate())
								},
							)
						}
						StatusCard(active = enabled) {
							Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
								HealthConnectLogo(
									size = 40.dp,
									background = if (enabled) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
								)
								Column(Modifier.weight(1f)) {
									Text(stringResource(if (enabled) R.string.hc_link_on else R.string.hc_link_off), style = MaterialTheme.typography.titleMedium)
									FitText(subtitle, style = MaterialTheme.typography.bodyMedium, color = LocalContentColor.current.copy(alpha = 0.8f))
									result?.let { Text(stringResource(R.string.hc_imported, it), style = MaterialTheme.typography.bodyMedium, color = LocalContentColor.current.copy(alpha = 0.8f)) }
								}
								Switch(
									checked = enabled,
									onCheckedChange = { on ->
										haptics.toggle(on)
										if (on) {
											enabled = true
											hc.setEnabled(profileId, true)
											if (granted) syncNow() else request.launch(hc.permissions)
										} else {
											askDisable = true
										}
									},
									thumbContent = if (enabled) ({ Icon(Icons.Default.Check, null, Modifier.padding(2.dp)) }) else null,
								)
							}
							if (enabled && granted) {
								Button(onClick = ::syncNow, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
									Text(stringResource(if (busy) R.string.hc_syncing else R.string.hc_sync_now))
								}
							}
						}
					}
				}
				// Вкладки и списки нужны, пока связь включена или остались связанные данные: их можно удалить или выключить до включения связи
				val linked = enabled || exporting.isNotEmpty() || skipped.size < hc.kinds.size || (counts?.values?.sum() ?: 0) > 0
				AnimatedVisibility(
					visible = linked,
					modifier = Modifier.weight(1f),
					enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
					exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
				) {
					Column(Modifier.fillMaxSize()) {
					PrimaryTabRow(selectedTabIndex = pager.currentPage, containerColor = com.example.openhealth.ui.common.topBarTabsColor(scrollBehavior)) {
						listOf(R.string.hc_tab_import, R.string.hc_tab_export).forEachIndexed { index, label ->
							Tab(
								selected = pager.currentPage == index,
								onClick = { scope.launch { pager.animateScrollToPage(index) } },
								text = { Text(stringResource(label)) },
							)
						}
					}
					// Вкладки листаются свайпом и переключаются касанием: страницы едут вслед за пальцем
					HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth()) { page -> pageContent(page) }
					}
				}
			} else {
				Box(Modifier.weight(1f)) { pageContent(0) }
			}
		}
	}
}

/** Пояснение под заголовком секции: стоит на одной вертикали с подписями строк. */
@Composable
private fun Caption(text: String) {
	Text(
		text,
		style = MaterialTheme.typography.bodySmall,
		color = MaterialTheme.colorScheme.onSurfaceVariant,
		modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
	)
}

/** Круглая плашка со значком: одинаковый размер у всех строк, чтобы значки и текст стояли ровно. */
@Composable
internal fun IconBadge(
	icon: ImageVector,
	container: Color = MaterialTheme.colorScheme.secondaryContainer,
	content: Color = MaterialTheme.colorScheme.onSecondaryContainer,
) {
	Box(Modifier.size(40.dp).clip(CircleShape).background(container), contentAlignment = Alignment.Center) {
		Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(22.dp))
	}
}

/** Карточка состояния: содержимое выровнено по сетке 16 dp, промежутки между блоками одинаковые. */
@Composable
private fun StatusCard(active: Boolean, content: @Composable () -> Unit) {
	Surface(
		shape = MaterialTheme.shapes.extraLarge,
		color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
		contentColor = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
		modifier = Modifier.fillMaxWidth(),
	) {
		Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
	}
}

/** Строка разрешения: название и пояснение, справа галочка «выдано» или кнопка выдачи. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AccessRow(index: Int, count: Int, icon: ImageVector, title: String, hint: String, granted: Boolean, onGrant: () -> Unit) {
	SegmentedListItem(
		onClick = { if (!granted) onGrant() },
		shapes = ListItemDefaults.segmentedShapes(index, count),
		colors = rowColors(),
		leadingContent = { IconBadge(icon) },
		supportingContent = { Text(if (granted) stringResource(R.string.hc_access_ok) else hint) },
		trailingContent = {
			if (granted) Icon(Icons.Default.Check, contentDescription = stringResource(R.string.hc_access_ok), tint = MaterialTheme.colorScheme.primary)
			else TextButton(onClick = onGrant) { Text(stringResource(R.string.hc_grant_short)) }
		},
	) { Text(title, style = MaterialTheme.typography.titleMedium) }
}

/** Два блока видов: сначала те, по которым есть данные, потом остальные. Один порядок на обеих вкладках. */
private fun LazyListScope.kindBlocks(
	prefix: String,
	withTitle: Int,
	withoutTitle: Int,
	withData: List<BuiltinRecordType>,
	withoutData: List<BuiltinRecordType>,
	row: @Composable (index: Int, count: Int, kind: BuiltinRecordType) -> Unit,
) {
	listOf(withTitle to withData, withoutTitle to withoutData).forEachIndexed { block, (title, kinds) ->
		if (kinds.isEmpty()) return@forEachIndexed
		item(key = "$prefix-group-$title") {
			Text(
				stringResource(title),
				style = MaterialTheme.typography.labelLarge,
				color = MaterialTheme.colorScheme.onSurfaceVariant,
				modifier = Modifier.animateItem().padding(start = 16.dp, end = 16.dp, top = if (block == 0) 0.dp else 20.dp, bottom = 6.dp),
			)
		}
		kinds.forEachIndexed { index, kind ->
			item(key = "$prefix-kind-${kind.name}") { Box(Modifier.animateItem()) { row(index, kinds.size, kind) } }
		}
	}
}

/**
 * Строка вида данных: слева значок, название и число записей (касание открывает их список), справа за тонкой чертой —
 * переключатель. Переключатель срабатывает только от касания по нему самому.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DataRow(
	index: Int,
	count: Int,
	kind: BuiltinRecordType,
	supporting: String?,
	checked: Boolean,
	onChecked: (Boolean) -> Unit,
	onOpen: (() -> Unit)?,
	onLongClick: (() -> Unit)? = null,
) {
	val haptics = rememberHaptics()
	SegmentedListItem(
		// Без списка записей строка целиком работает как переключатель, без разделителя
		onClick = { if (onOpen != null) onOpen() else { haptics.toggle(!checked); onChecked(!checked) } },
		onLongClick = onLongClick,
		shapes = ListItemDefaults.segmentedShapes(index, count),
		colors = rowColors(),
		leadingContent = { IconBadge(recordIconFor(kind)) },
		supportingContent = if (supporting != null) ({ Text(supporting) }) else null,
		trailingContent = {
			Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
				if (onOpen != null) VerticalDivider(Modifier.height(32.dp), color = MaterialTheme.colorScheme.outlineVariant)
				Switch(
					checked = checked,
					onCheckedChange = { haptics.toggle(it); onChecked(it) },
					thumbContent = if (checked) ({ Icon(Icons.Default.Check, null, Modifier.padding(2.dp)) }) else null,
				)
			}
		},
	) { Text(stringResource(kindLabel(kind)), style = MaterialTheme.typography.titleMedium) }
}

/** Вид для загрузки. Долгое нажатие — меню «Удалить данные» (красным; само удаление спрашивает подтверждение). */
@Composable
private fun KindRow(
	index: Int,
	count: Int,
	kind: BuiltinRecordType,
	imported: Int,
	import: Boolean,
	onImport: (Boolean) -> Unit,
	onOpen: () -> Unit,
	onDelete: () -> Unit,
) {
	val haptics = rememberHaptics()
	var menu by remember { mutableStateOf(false) }
	Box {
		DataRow(
			index, count, kind,
			supporting = if (imported > 0) stringResource(R.string.hc_kind_count, imported) else null,
			checked = import,
			onChecked = onImport,
			onOpen = if (imported > 0) onOpen else null,
			onLongClick = if (imported > 0) ({ haptics.confirm(); menu = true }) else null,
		)
		DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
			DropdownMenuItem(
				text = { Text(stringResource(R.string.hc_kind_delete), color = MaterialTheme.colorScheme.error) },
				leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
				onClick = { menu = false; onDelete() },
			)
		}
	}
}

/** Вид для отправки: число своих записей и переключатель. */
@Composable
private fun ExportRow(index: Int, count: Int, kind: BuiltinRecordType, own: Int, export: Boolean, onOpen: () -> Unit, onExport: (Boolean) -> Unit) {
	DataRow(
		index, count, kind,
		supporting = if (own > 0) stringResource(R.string.hc_export_own_count, own) else null,
		checked = export,
		onChecked = onExport,
		onOpen = if (own > 0) onOpen else null,
	)
}

/** Список записей вида — та же лента, что на вкладке «Список» в сводке измерения: загруженные из Health Connect или свои. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KindRecordsSheet(profileId: String, kind: BuiltinRecordType, imported: Boolean, onDelete: (() -> Unit)?, onDismiss: () -> Unit) {
	val context = LocalContext.current
	val repository = remember(profileId) { context.app.registry.repository(profileId) }
	val type by produceState<RecordType?>(null) {
		value = repository.observeRecordTypes(activeOnly = false).first().firstOrNull { it.builtinKey == kind && !it.deleted }?.localized(context)
	}
	ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
		Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
			Text(stringResource(kindLabel(kind)), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
			// Корзина: то же, что «Удалить данные» в меню строки; удаление спрашивает подтверждение
			if (onDelete != null) TooltipIconButton(stringResource(R.string.hc_kind_delete), Icons.Default.Delete, onDelete, tint = MaterialTheme.colorScheme.error)
		}
		type?.let { t ->
			val yes = stringResource(R.string.yes)
			val no = stringResource(R.string.no)
			// Все записи вида за всё время (лента сводки подгружает только последние месяцы, а запись может быть и старой)
			val days by produceState<List<Pair<LocalDate, List<TimelineEntry>>>?>(null, t) {
				value = repository.observeRecords(t.id).first()
					.filter { !it.deleted && it.fromHealthConnect == imported }
					.map { TimelineEntry(it.recordedAt.toLocalDateTime(), null, recordDetail(t, it, yes, no), null, icon = recordIcon(t), fromHealthConnect = it.fromHealthConnect) }
					.groupBy { it.at.toLocalDate() }.toSortedMap(compareByDescending { it })
					.map { (day, list) -> day to list.sortedByDescending { it.at } }
			}
			LazyColumn(Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(LocalConfiguration.current.screenHeightDp.dp * 0.6f), contentPadding = PaddingValues(bottom = 8.dp)) {
				days?.let { timelineDays(it) { MaterialTheme.colorScheme.surfaceContainerLow } }
			}
		}
	}
}

private fun kindLabel(kind: BuiltinRecordType): Int = when (kind) {
	BuiltinRecordType.WEIGHT -> R.string.hc_kind_weight
	BuiltinRecordType.BLOOD_PRESSURE -> R.string.hc_kind_pressure
	BuiltinRecordType.PULSE -> R.string.hc_kind_pulse
	BuiltinRecordType.TEMPERATURE -> R.string.hc_kind_temperature
	BuiltinRecordType.GLUCOSE -> R.string.hc_kind_glucose
	BuiltinRecordType.SATURATION -> R.string.hc_kind_saturation
	BuiltinRecordType.SLEEP -> R.string.hc_kind_sleep
	BuiltinRecordType.STEPS -> R.string.hc_kind_steps
	BuiltinRecordType.BODY_FAT -> R.string.hc_kind_body_fat
	BuiltinRecordType.BONE_MASS -> R.string.hc_kind_bone_mass
	BuiltinRecordType.LEAN_MASS -> R.string.hc_kind_lean_mass
	BuiltinRecordType.BODY_WATER -> R.string.hc_kind_body_water
	BuiltinRecordType.BASAL_METABOLISM -> R.string.hc_kind_bmr
	BuiltinRecordType.HEIGHT -> R.string.hc_kind_height
	BuiltinRecordType.RESPIRATORY_RATE -> R.string.hc_kind_respiratory
	BuiltinRecordType.VO2_MAX -> R.string.hc_kind_vo2
	BuiltinRecordType.ACTIVE_CALORIES -> R.string.hc_kind_active_calories
	BuiltinRecordType.DISTANCE -> R.string.hc_kind_distance
	else -> R.string.hc_title
}
