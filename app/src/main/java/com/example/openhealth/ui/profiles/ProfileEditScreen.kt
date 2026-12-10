@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.profiles

import com.example.openhealth.domain.ProfileKind
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.app
import com.example.openhealth.domain.ProfileColorMode
import com.example.openhealth.domain.Sex
import com.example.openhealth.ui.common.BackButton
import com.example.openhealth.ui.common.ConfirmDialog
import com.example.openhealth.ui.common.ConnectedChoice
import com.example.openhealth.ui.common.ContentWidth
import com.example.openhealth.ui.common.CornerTrash
import com.example.openhealth.ui.common.HealthConnectLogo
import com.example.openhealth.ui.common.PickerRow
import com.example.openhealth.ui.common.ProfileAvatar
import com.example.openhealth.ui.common.SwitchLine
import com.example.openhealth.ui.common.TimeDialog
import com.example.openhealth.ui.common.formatTime
import com.example.openhealth.ui.common.removeImage
import com.example.openhealth.ui.common.storeImage
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import com.example.openhealth.ui.common.SectionHeader
import com.example.openhealth.ui.common.rememberHaptics
import com.example.openhealth.ui.common.rowColors
import kotlinx.coroutines.launch

/**
 * Страница профиля: название, пол, фото, цвета, ночной порог и вход в Health Connect. Фото, пол, цвета и порог сохраняются
 * сразу, название — кнопкой «Сохранить». Есть несохранённое название — выход (кнопка «назад», жест) спрашивает подтверждение.
 */
@Composable
fun ProfileEditScreen(profileId: String, onBack: () -> Unit, onOpenHealthConnect: (String) -> Unit, onOpenReferences: () -> Unit = {}) {
	val context = LocalContext.current
	val registry = context.app.registry
	val profile by registry.profile(profileId).collectAsState(initial = null)
	val repository = remember(profileId) { registry.repository(profileId) }
	val nightThreshold by repository.observeNightThreshold().collectAsState(initial = null)
	val scope = rememberCoroutineScope()
	val current = profile
	var name by remember(current?.id) { mutableStateOf(current?.name.orEmpty()) }
	var picking by remember { mutableStateOf(false) }
	var confirmDiscard by remember { mutableStateOf(false) }
	val dirty = current != null && name.trim() != current.name
	val requestClose = { if (dirty) confirmDiscard = true else onBack() }
	// Перехват жеста только при несохранённом названии: иначе «назад» идёт в навигацию с её анимацией (predictive back)
	BackHandler(enabled = dirty, onBack = requestClose)
	val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

	Scaffold(
		modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
		topBar = {
			LargeFlexibleTopAppBar(
				title = { Text(stringResource(R.string.profile_edit_title)) },
				navigationIcon = { BackButton(requestClose) },
				actions = {
					Button(
						onClick = { scope.launch { registry.rename(profileId, name.trim()); onBack() } },
						enabled = dirty && name.isNotBlank(),
						modifier = Modifier.padding(end = 8.dp),
					) { Text(stringResource(R.string.save), maxLines = 1, softWrap = false) }
				},
				scrollBehavior = scrollBehavior,
			)
		},
		containerColor = MaterialTheme.colorScheme.background,
	) { padding ->
		if (current == null) return@Scaffold
		ContentWidth(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
			Column(
				Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = padding.calculateBottomPadding() + 32.dp),
				verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
			) {
				var avatar by remember { mutableStateOf(current.avatarPath) }
				var sex by remember { mutableStateOf(current.sex) }
				var kind by remember { mutableStateOf(current.kind) }
				var colorMode by remember { mutableStateOf(current.colorMode) }
				var colorSeed by remember { mutableStateOf(current.colorSeed) }
				val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
					if (uri != null) {
						// Выбор фото: сохраняем файл и обновляем реестр; старый файл удаляем
						scope.launch {
							val old = avatar
							val path = storeImage(context, "avatars", profileId, uri)
							registry.setAvatar(profileId, path)
							removeImage(old)
							avatar = path
						}
					}
				}
				// Фото и название: вверху страницы, по центру
				Column(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
					Box {
						ProfileAvatar(name = name.ifBlank { current.name }, path = avatar, size = 96.dp)
						if (avatar != null) {
							CornerTrash(
								description = stringResource(R.string.profile_photo_remove),
								onClick = {
									scope.launch {
										val old = avatar
										registry.setAvatar(profileId, null)
										removeImage(old)
										avatar = null
									}
								},
								modifier = Modifier.align(Alignment.TopEnd),
							)
						}
					}
					FilledTonalButton(onClick = { pick.launch("image/*") }) {
						Icon(Icons.Default.Photo, contentDescription = null, modifier = Modifier.size(18.dp))
						Text(stringResource(R.string.profile_photo_pick), modifier = Modifier.padding(start = 8.dp))
					}
				}
				OutlinedTextField(
					value = name,
					onValueChange = { name = it },
					singleLine = true,
					label = { Text(stringResource(R.string.name)) },
					modifier = Modifier.fillMaxWidth(),
				)

				// Чей профиль: у животного нормы из справочника не берутся
				SectionHeader(stringResource(R.string.profile_kind_label))
				ConnectedChoice(
					options = listOf(
						ProfileKind.HUMAN to stringResource(R.string.profile_kind_human),
						ProfileKind.ANIMAL to stringResource(R.string.profile_kind_animal),
					),
					selected = kind,
					onSelect = { kind = it; scope.launch { registry.setKind(profileId, it) } },
					modifier = Modifier.fillMaxWidth(),
				)

				SectionHeader(stringResource(R.string.sex_label))
				ConnectedChoice(
					options = listOf(
						Sex.UNSPECIFIED to stringResource(R.string.sex_unspecified),
						Sex.FEMALE to stringResource(R.string.sex_female),
						Sex.MALE to stringResource(R.string.sex_male),
					),
					selected = sex,
					// Пол сохраняется сразу: от него зависят доступные симптомы и цикл
					onSelect = { sex = it; scope.launch { registry.setSex(profileId, it) } },
					modifier = Modifier.fillMaxWidth(),
				)

				// Цвета профиля: Monet (цвета системы) или схема Material 3 из выбранного цвета; применяются сразу
				SectionHeader(stringResource(R.string.profile_colors))
				val monetSupported = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S
				if (monetSupported) {
					val monetOn = colorMode == ProfileColorMode.MONET
					val haptics = rememberHaptics()
					SegmentedListItem(
						onClick = {
							haptics.toggle(!monetOn)
							colorMode = if (!monetOn) ProfileColorMode.MONET else if (colorSeed != null) ProfileColorMode.CUSTOM else ProfileColorMode.APP
							scope.launch { registry.setColors(profileId, colorMode, colorSeed) }
						},
						shapes = ListItemDefaults.segmentedShapes(0, if (monetOn) 1 else 2),
						colors = rowColors(),
						leadingContent = { IconBadge(Icons.Default.Palette) },
						trailingContent = {
							Switch(
								checked = monetOn,
								onCheckedChange = null,
								thumbContent = if (monetOn) ({ Icon(Icons.Default.Check, null, Modifier.padding(2.dp)) }) else null,
							)
						},
					) { Text(stringResource(R.string.profile_colors_monet), style = MaterialTheme.typography.titleMedium) }
				}
				if (colorMode != ProfileColorMode.MONET) {
					val shapes = ListItemDefaults.segmentedShapes(if (monetSupported) 1 else 0, if (monetSupported) 2 else 1)
					Surface(shape = shapes.shape, color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
						Box(Modifier.padding(16.dp)) {
							ProfilePalette(
								seed = colorSeed.takeIf { colorMode == ProfileColorMode.CUSTOM },
								onPick = { picked ->
									colorSeed = picked ?: colorSeed
									colorMode = if (picked == null) ProfileColorMode.APP else ProfileColorMode.CUSTOM
									scope.launch { registry.setColors(profileId, colorMode, colorSeed) }
								},
							)
						}
					}
				}

				SectionHeader(stringResource(R.string.profile_more))
				val rows = if (nightThreshold != null) 3 else 2
				nightThreshold?.let { threshold ->
					SegmentedListItem(
						onClick = { picking = true },
						shapes = ListItemDefaults.segmentedShapes(0, rows),
						colors = rowColors(),
						leadingContent = { IconBadge(Icons.Default.Bedtime) },
						supportingContent = { Text(stringResource(R.string.night_threshold_hint)) },
						trailingContent = { Text(formatTime(threshold), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary) },
					) { Text(stringResource(R.string.night_threshold), style = MaterialTheme.typography.titleMedium) }
				}
				val on = remember { context.app.healthConnect.enabled(profileId) }
				SegmentedListItem(
					onClick = { onOpenHealthConnect(profileId) },
					shapes = ListItemDefaults.segmentedShapes(rows - 2, rows),
					colors = rowColors(),
					leadingContent = { HealthConnectLogo(size = 40.dp, background = MaterialTheme.colorScheme.secondaryContainer) },
					supportingContent = { Text(stringResource(if (on) R.string.hc_link_on else R.string.hc_link_off)) },
					trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = stringResource(R.string.hc_open_manage)) },
				) { Text(stringResource(R.string.hc_title), style = MaterialTheme.typography.titleMedium) }
				com.example.openhealth.ui.references.ReferencesRow(rows - 1, rows, onOpenReferences)
			}
		}
	}
	if (picking) {
		nightThreshold?.let { threshold ->
			TimeDialog(initial = threshold, onConfirm = { scope.launch { repository.saveNightThreshold(it) }; picking = false }, onDismiss = { picking = false })
		}
	}
	if (confirmDiscard) {
		ConfirmDialog(
			title = stringResource(R.string.discard_title),
			text = stringResource(R.string.discard_text),
			confirmLabel = stringResource(R.string.discard_confirm),
			onConfirm = { confirmDiscard = false; onBack() },
			onDismiss = { confirmDiscard = false },
			icon = Icons.Default.Warning,
		)
	}
}

/**
 * Палитра цветов профиля: первый кружок — «как в приложении», остальные — исходные цвета схемы Material 3. Выбранный отмечен
 * галочкой. Цвета палитры — данные выбора, а не цвета интерфейса.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ProfilePalette(seed: Int?, onPick: (Int?) -> Unit) {
	val outline = MaterialTheme.colorScheme.outline
	androidx.compose.foundation.layout.FlowRow(
		horizontalArrangement = Arrangement.spacedBy(10.dp),
		verticalArrangement = Arrangement.spacedBy(10.dp),
	) {
		// «Как в приложении»: кружок с контуром цвета текущей темы
		androidx.compose.foundation.layout.Box(
			Modifier
				.size(40.dp)
				.clip(androidx.compose.foundation.shape.CircleShape)
				.background(MaterialTheme.colorScheme.primaryContainer)
				.border(if (seed == null) 3.dp else 1.dp, if (seed == null) MaterialTheme.colorScheme.primary else outline, androidx.compose.foundation.shape.CircleShape)
				.clickable { onPick(null) },
			contentAlignment = Alignment.Center,
		) {
			if (seed == null) Icon(Icons.Default.Check, contentDescription = stringResource(R.string.profile_colors_app), tint = MaterialTheme.colorScheme.onPrimaryContainer)
		}
		com.example.openhealth.ui.theme.ProfileSeedPalette.forEach { color ->
			val selected = seed == color
			androidx.compose.foundation.layout.Box(
				Modifier
					.size(40.dp)
					.clip(androidx.compose.foundation.shape.CircleShape)
					.background(androidx.compose.ui.graphics.Color(color))
					.then(if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, androidx.compose.foundation.shape.CircleShape) else Modifier)
					.clickable { onPick(color) },
				contentAlignment = Alignment.Center,
			) {
				if (selected) Icon(Icons.Default.Check, contentDescription = null, tint = androidx.compose.ui.graphics.Color.White)
			}
		}
	}
}
