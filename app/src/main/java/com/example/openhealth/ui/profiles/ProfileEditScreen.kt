@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.profiles

import com.example.openhealth.ui.common.ReleaseFocusOnScroll
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.Icons
import com.example.openhealth.ui.common.AppTextField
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
import androidx.compose.material.icons.filled.History
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.shape.CircleShape
import java.time.LocalTime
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
import com.example.openhealth.ui.common.OptionalDateField
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.PregnantWoman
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
 * Страница профиля: название, пол, фото, цвета, ночной порог и вход в Health Connect. Все правки лежат в черновике и
 * сохраняются кнопкой «Сохранить» (она активна, пока есть отличия от сохранённого). Есть несохранённая правка — выход (кнопка
 * «назад», жест) спрашивает подтверждение. Новое фото кладётся в файлы сразу, но профилю назначается только при сохранении;
 * при отказе файл удаляется.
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
	// Черновик правок; переживает переход на вложенные страницы (Health Connect, нормы)
	var name by rememberSaveable(current?.id) { mutableStateOf(current?.name.orEmpty()) }
	var avatar by rememberSaveable(current?.id) { mutableStateOf(current?.avatarPath) }
	var sex by rememberSaveable(current?.id) { mutableStateOf(current?.sex ?: Sex.UNSPECIFIED) }
	var kind by rememberSaveable(current?.id) { mutableStateOf(current?.kind ?: ProfileKind.HUMAN) }
	var birthDate by rememberSaveable(current?.id) { mutableStateOf(current?.birthDate) }
	var pregnancyDue by rememberSaveable(current?.id) { mutableStateOf(current?.pregnancyDue) }
	var colorMode by rememberSaveable(current?.id) { mutableStateOf(current?.colorMode ?: ProfileColorMode.APP) }
	var colorSeed by rememberSaveable(current?.id) { mutableStateOf(current?.colorSeed) }
	var thresholdDraft by rememberSaveable(current?.id) { mutableStateOf<LocalTime?>(null) }
	val threshold = thresholdDraft ?: nightThreshold
	val staleMonths by repository.observeLabStaleMonths().collectAsState(initial = null)
	var staleDraft by rememberSaveable(current?.id) { mutableStateOf<Int?>(null) }
	var choosingStale by remember { mutableStateOf(false) }
	var picking by remember { mutableStateOf(false) }
	var confirmDiscard by remember { mutableStateOf(false) }
	val dirty = current != null && (
		name.trim() != current.name || avatar != current.avatarPath || sex != current.sex || kind != current.kind ||
			birthDate != current.birthDate || pregnancyDue != current.pregnancyDue ||
			colorMode != current.colorMode || colorSeed != current.colorSeed || (thresholdDraft != null && thresholdDraft != nightThreshold) ||
			(staleDraft != null && staleDraft != staleMonths)
		)
	/** Выход без сохранения: фото, выбранное в этой сессии и не назначенное профилю, больше не нужно. */
	fun leave() {
		if (avatar != current?.avatarPath) scope.launch { removeImage(avatar) }
		onBack()
	}
	val requestClose = { if (dirty) confirmDiscard = true else onBack() }
	// Перехват жеста только при несохранённых правках: иначе «назад» идёт в навигацию с её анимацией (predictive back)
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
						onClick = {
							val saved = current ?: return@Button
							scope.launch {
								if (name.trim() != saved.name) registry.rename(profileId, name.trim())
								if (avatar != saved.avatarPath) {
									registry.setAvatar(profileId, avatar)
									removeImage(saved.avatarPath)
								}
								if (sex != saved.sex) registry.setSex(profileId, sex)
								if (kind != saved.kind) registry.setKind(profileId, kind)
								// Беременность — только у женского профиля
								val due = pregnancyDue.takeIf { sex == Sex.FEMALE }
								if (birthDate != saved.birthDate || due != saved.pregnancyDue) registry.setBody(profileId, birthDate, due)
								if (colorMode != saved.colorMode || colorSeed != saved.colorSeed) registry.setColors(profileId, colorMode, colorSeed)
								thresholdDraft?.takeIf { it != nightThreshold }?.let { repository.saveNightThreshold(it) }
								staleDraft?.takeIf { it != staleMonths }?.let { repository.saveLabStaleMonths(it) }
								onBack()
							}
						},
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
		ContentWidth(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()).imePadding()) {
			val scroll = rememberScrollState()
			ReleaseFocusOnScroll(scroll.interactionSource)
			Column(
				Modifier.fillMaxSize().verticalScroll(scroll).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = padding.calculateBottomPadding() + 32.dp),
				verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
			) {
				val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
					if (uri != null) {
						// Новое фото кладём в файлы, профилю оно назначится при сохранении; прежний черновик удаляем
						scope.launch {
							val old = avatar
							avatar = storeImage(context, "avatars", profileId, uri)
							if (old != current.avatarPath) removeImage(old)
						}
					}
				}
				// Фото и название: вверху страницы, по центру
				Column(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
					Box {
						ProfileAvatar(
							name = name.ifBlank { current.name },
							path = avatar,
							size = 96.dp,
							modifier = Modifier.clip(CircleShape).clickable(onClickLabel = stringResource(R.string.profile_photo_pick)) { pick.launch("image/*") },
						)
						if (avatar != null) {
							CornerTrash(
								description = stringResource(R.string.profile_photo_remove),
								onClick = {
									val old = avatar
									avatar = null
									if (old != current.avatarPath) scope.launch { removeImage(old) }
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
				AppTextField(
					value = name,
					onValueChange = { name = it },
					singleLine = true,
					icon = Icons.Rounded.Person,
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
					onSelect = { kind = it },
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
					onSelect = { sex = it },
					modifier = Modifier.fillMaxWidth(),
				)

				// Возраст и беременность — для норм анализов из справочника
				if (kind == ProfileKind.HUMAN) {
					val today = java.time.LocalDate.now()
					OptionalDateField(
						label = stringResource(R.string.profile_birth_date),
						value = birthDate,
						empty = stringResource(R.string.profile_not_set),
						initial = today.minusYears(30),
						onChange = { birthDate = it },
						icon = Icons.Default.Cake,
					)
					if (sex == Sex.FEMALE) {
						OptionalDateField(
							label = stringResource(R.string.profile_pregnancy_due),
							value = pregnancyDue,
							empty = stringResource(R.string.profile_not_pregnant),
							initial = today.plusMonths(6),
							onChange = { pregnancyDue = it },
							icon = Icons.Default.PregnantWoman,
						)
					}
					Text(
						com.example.openhealth.domain.NormContext.trimester(pregnancyDue.takeIf { sex == Sex.FEMALE }, today)
							?.let { stringResource(R.string.profile_norms_hint_trimester, it) }
							?: stringResource(R.string.profile_norms_hint),
						style = MaterialTheme.typography.bodySmall,
						color = MaterialTheme.colorScheme.onSurfaceVariant,
						modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
					)
				}

				// Цвета профиля: Monet (цвета системы) или схема Material 3 из выбранного цвета; применяются при сохранении
				SectionHeader(stringResource(R.string.profile_colors))
				val monetSupported = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S
				if (monetSupported) {
					val monetOn = colorMode == ProfileColorMode.MONET
					val haptics = rememberHaptics()
					SegmentedListItem(
						onClick = {
							haptics.toggle(!monetOn)
							colorMode = if (!monetOn) ProfileColorMode.MONET else if (colorSeed != null) ProfileColorMode.CUSTOM else ProfileColorMode.APP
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
								},
							)
						}
					}
				}

				SectionHeader(stringResource(R.string.profile_more))
				val stale = staleDraft ?: staleMonths
				val rows = (if (threshold != null) 3 else 2) + (if (stale != null) 1 else 0)
				threshold?.let { threshold ->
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
				com.example.openhealth.ui.references.ReferencesRow(if (stale != null) rows - 2 else rows - 1, rows, onOpenReferences)
				stale?.let { months ->
					SegmentedListItem(
						onClick = { choosingStale = true },
						shapes = ListItemDefaults.segmentedShapes(rows - 1, rows),
						colors = rowColors(),
						leadingContent = { IconBadge(Icons.Default.History) },
						supportingContent = {
							Text(if (months > 0) stringResource(R.string.lab_stale_months_hint, months) else stringResource(R.string.lab_stale_months_off))
						},
					) { Text(stringResource(R.string.lab_stale_months), style = MaterialTheme.typography.titleMedium) }
				}
			}
		}
	}
	if (choosingStale) {
		val selectedMonths = staleDraft ?: staleMonths
		androidx.compose.material3.ModalBottomSheet(
			onDismissRequest = { choosingStale = false },
			sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
		) {
			Text(
				stringResource(R.string.lab_stale_months),
				style = MaterialTheme.typography.titleMedium,
				modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
			)
			Column(Modifier.padding(bottom = 16.dp)) {
				com.example.openhealth.domain.LabStats.STALE_MONTHS_CHOICES.forEach { months ->
					val selected = months == selectedMonths
					androidx.compose.material3.ListItem(
						trailingContent = { androidx.compose.material3.RadioButton(selected = selected, onClick = null) },
						modifier = Modifier.selectable(selected = selected, role = androidx.compose.ui.semantics.Role.RadioButton) {
							staleDraft = months
							choosingStale = false
						},
					) { Text(if (months > 0) stringResource(R.string.lab_stale_months_choice, months) else stringResource(R.string.lab_stale_months_choice_off)) }
				}
			}
		}
	}
	if (picking) {
		threshold?.let { shown ->
			TimeDialog(initial = shown, onConfirm = { thresholdDraft = it; picking = false }, onDismiss = { picking = false })
		}
	}
	if (confirmDiscard) {
		ConfirmDialog(
			title = stringResource(R.string.discard_title),
			text = stringResource(R.string.discard_text),
			confirmLabel = stringResource(R.string.discard_confirm),
			onConfirm = { confirmDiscard = false; leave() },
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
