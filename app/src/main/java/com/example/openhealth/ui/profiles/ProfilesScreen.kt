@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.profiles

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.openhealth.R
import com.example.openhealth.app
import com.example.openhealth.data.registry.ProfileRegistry
import com.example.openhealth.domain.Profile
import com.example.openhealth.ui.common.ConfirmDialog
import com.example.openhealth.ui.common.ContentWidth
import com.example.openhealth.ui.common.EmptyState
import com.example.openhealth.ui.common.ProfileAvatar
import androidx.compose.ui.unit.dp
import com.example.openhealth.ui.common.LoadingPane
import com.example.openhealth.ui.common.MenuAction
import com.example.openhealth.ui.common.NameSheet
import com.example.openhealth.ui.common.RowActions
import com.example.openhealth.ui.common.TooltipIconButton
import com.example.openhealth.ui.common.listPadding
import com.example.openhealth.ui.common.formatDate
import com.example.openhealth.ui.common.toLocalDateTime
import com.example.openhealth.ui.common.rememberHaptics
import com.example.openhealth.ui.common.rowColors
import com.example.openhealth.data.backup.BackupTask
import com.example.openhealth.ui.settings.BackupProgressCard
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Действия над списком профилей. Профили — отдельные базы, поэтому создание и удаление идут через [ProfileRegistry]. */
class ProfilesViewModel(private val registry: ProfileRegistry) : ViewModel() {
	/** `null` — список ещё читается. */
	val profiles = registry.profiles.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

	/** Создаёт профиль и передаёт его id в [onCreated] — экран сразу открывает новый профиль. */
	fun create(name: String, onCreated: (String) -> Unit) = viewModelScope.launch { onCreated(registry.create(name)) }

	fun rename(id: String, name: String) = viewModelScope.launch { registry.rename(id, name) }

	fun delete(id: String) = viewModelScope.launch { registry.delete(id) }
}

/** Список профилей: касание открывает профиль, удержание — меню «Переименовать» и «Удалить». */
@Composable
fun ProfilesScreen(onOpen: (String) -> Unit, onSettings: () -> Unit, onEditProfile: (String) -> Unit = {}, onCreated: (String) -> Unit = onOpen) {
	val registry = LocalContext.current.app.registry
	val vm: ProfilesViewModel = viewModel(factory = viewModelFactory { initializer { ProfilesViewModel(registry) } })
	val profilesOrNull by vm.profiles.collectAsState()
	val profiles = profilesOrNull.orEmpty()
	var creating by remember { mutableStateOf(false) }
	var deleting by remember { mutableStateOf<Profile?>(null) }
	var serverFor by remember { mutableStateOf<Profile?>(null) }
	var attaching by remember { mutableStateOf(false) }
	val app = LocalContext.current.app
	val linked by app.sync.configs.collectAsState()
	val backupTask by app.backup.task.collectAsState()
	val backupRunning = backupTask is BackupTask.Running
	val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

	Scaffold(
		modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
		topBar = {
			LargeFlexibleTopAppBar(
				title = { Text(stringResource(R.string.app_name)) },
				subtitle = { Text(stringResource(R.string.profiles_subtitle)) },
				actions = {
					TooltipIconButton(stringResource(R.string.server_attach), Icons.Default.CloudDownload, { attaching = true })
					TooltipIconButton(stringResource(R.string.settings), Icons.Default.Settings, onSettings)
				},
				scrollBehavior = scrollBehavior,
			)
		},
		floatingActionButton = {
			ExtendedFloatingActionButton(
				onClick = { creating = true },
				icon = { Icon(Icons.Default.Add, null) },
				text = { Text(stringResource(R.string.new_profile)) },
			)
		},
		containerColor = MaterialTheme.colorScheme.background,
	) { padding ->
		// Без Crossfade: список читается за доли секунды, и перетекание из индикатора выглядело как подтормаживание
		run {
			val loading = profilesOrNull == null
			val empty = profiles.isEmpty()
			when {
				loading -> LoadingPane(padding)
				empty && !backupRunning -> ContentWidth {
					EmptyState(
						icon = Icons.Default.FavoriteBorder,
						title = stringResource(R.string.empty_profiles_title),
						text = stringResource(R.string.empty_profiles_text),
						modifier = Modifier.padding(padding),
						primaryAction = stringResource(R.string.new_profile) to { creating = true },
					)
				}
				else -> ContentWidth {
					LazyColumn(
						Modifier.fillMaxSize(),
						contentPadding = listPadding(padding),
						verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
					) {
						// Копия сохраняется или восстанавливается: профили появляются по одному, и видно, что это ещё не всё
						if (backupRunning) item(key = "backup") { BackupProgressCard(Modifier.animateItem().padding(bottom = 12.dp)) }
						itemsIndexed(profiles, key = { _, p -> p.id }) { index, profile ->
							ProfileRow(
								profile = profile,
								index = index,
								count = profiles.size,
								onOpen = { onOpen(profile.id) },
								onRename = { onEditProfile(profile.id) },
								// Удаление закрыло бы базу, в которую идёт восстановление
								onDelete = if (backupRunning) null else ({ deleting = profile }),
								onServer = { serverFor = profile },
								linked = profile.id in linked,
								modifier = Modifier.animateItem(),
							)
						}
					}
				}
			}
		}
	}

	if (creating) {
		NameSheet(
			title = stringResource(R.string.profile_new_title),
			initial = "",
			saveLabel = stringResource(R.string.create),
			onDismiss = { creating = false },
			onSave = { name -> vm.create(name, onCreated); creating = false },
		)
	}
	serverFor?.let { profile -> ServerSheet(profile = profile, onDismiss = { serverFor = null }) }
	if (attaching) {
		AttachSheet(existingIds = profiles.map { it.id }.toSet(), onDismiss = { attaching = false }, onAttached = { id -> attaching = false; onOpen(id) })
	}
	deleting?.let { profile ->
		ConfirmDialog(
			title = stringResource(R.string.delete_profile_title, profile.name),
			text = stringResource(R.string.delete_profile_text),
			confirmLabel = stringResource(R.string.delete),
			onConfirm = { app.sync.unlink(profile.id); vm.delete(profile.id); deleting = null },
			onDismiss = { deleting = null },
		)
	}
}

@Composable
private fun ProfileRow(
	profile: Profile,
	index: Int,
	count: Int,
	onOpen: () -> Unit,
	onRename: () -> Unit,
	onDelete: (() -> Unit)?,
	onServer: () -> Unit,
	linked: Boolean,
	modifier: Modifier,
) {
	val haptics = rememberHaptics()
	var menu by remember { mutableStateOf(false) }
	SegmentedListItem(
		onClick = onOpen,
		onLongClick = { haptics.longPress(); menu = true },
		onLongClickLabel = stringResource(R.string.actions),
		shapes = ListItemDefaults.segmentedShapes(index, count),
		colors = rowColors(),
		modifier = modifier,
		leadingContent = { ProfileAvatar(profile.name, profile.avatarPath, 48.dp) },
		supportingContent = {
				val opened = profile.lastOpenedAt?.let { formatDate(it.toLocalDateTime().toLocalDate()) }
				val base = if (opened != null) stringResource(R.string.profile_opened, opened) else stringResource(R.string.storage_local)
				Text(if (linked) base + " · " + stringResource(R.string.server_linked) else base)
			},
		trailingContent = {
			RowActions(
				groups = listOfNotNull(
					listOf(
						MenuAction(stringResource(R.string.rename), Icons.Default.Edit, onClick = onRename),
						MenuAction(stringResource(R.string.server_title), Icons.Default.Cloud, onClick = onServer),
					),
					onDelete?.let { listOf(MenuAction(stringResource(R.string.delete), Icons.Default.Delete, destructive = true, onClick = it)) },
				),
				open = menu,
				onOpenChange = { menu = it },
			)
		},
	) {
		Text(profile.name, style = MaterialTheme.typography.titleMediumEmphasized)
	}
}
