package com.example.openhealth.ui.settings

import com.example.openhealth.ui.common.rememberHaptics
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.example.openhealth.ui.profile.ProfileSection
import com.example.openhealth.ui.profile.toSection
import com.example.openhealth.ui.profile.ProfileTabsSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.ui.common.FitText
import com.example.openhealth.ui.common.ContentWidth
import com.example.openhealth.ui.common.rowColors
import com.example.openhealth.app
import com.example.openhealth.data.AppSettings
import com.example.openhealth.data.ThemeMode
import com.example.openhealth.ui.common.BackButton
import com.example.openhealth.ui.common.SectionHeader
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
	val repo = LocalContext.current.app.settings
	val settings by repo.settings.collectAsState(initial = AppSettings())
	val scope = rememberCoroutineScope()
	val dynamicSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
	val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
	var editingTabs by remember { mutableStateOf(false) }
	// Тот же редактор вкладок, что в профиле; здесь правится общий порядок по умолчанию
	if (editingTabs) {
		ProfileTabsSheet(
			visibleIn = settings.visibleTabs,
			onDismiss = { editingTabs = false },
			onSave = { tabs -> scope.launch { repo.setVisibleTabs(tabs) }; editingTabs = false },
		)
	}

	Scaffold(
		modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
		topBar = {
			LargeFlexibleTopAppBar(
				title = { Text(stringResource(R.string.settings)) },
				navigationIcon = { BackButton(onBack) },
				scrollBehavior = scrollBehavior,
			)
		},
		containerColor = MaterialTheme.colorScheme.background,
	) { padding ->
		ContentWidth {
		LazyColumn(
			Modifier.fillMaxSize(),
			contentPadding = PaddingValues(16.dp, padding.calculateTopPadding() + 8.dp, 16.dp, padding.calculateBottomPadding() + 24.dp),
			verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
		) {
			item { SectionHeader(stringResource(R.string.appearance)) }
			item {
				val modes = listOf(
					Triple(ThemeMode.SYSTEM, R.string.theme_system, Icons.Default.PhoneAndroid),
					Triple(ThemeMode.LIGHT, R.string.theme_light, Icons.Default.LightMode),
					Triple(ThemeMode.DARK, R.string.theme_dark, Icons.Default.DarkMode),
				)
				Column(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
					Text(stringResource(R.string.theme), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 16.dp))
					// Связанная группа переключаемых кнопок (Material 3 Expressive connected button group)
					Row(
						Modifier.fillMaxWidth().padding(horizontal = 8.dp),
						horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
					) {
						modes.forEachIndexed { i, (mode, label, icon) ->
							ToggleButton(
								checked = settings.themeMode == mode,
								onCheckedChange = { scope.launch { repo.setThemeMode(mode) } },
								modifier = Modifier.weight(1f),
								shapes = when (i) {
									0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
									modes.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
									else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
								},
							) {
								FitText(stringResource(label))
							}
						}
					}
				}
			}
			if (languageChoiceSupported) item { LanguageRow(index = 0, count = 3) }
			item {
				SwitchRow(
					index = if (languageChoiceSupported) 1 else 0, count = if (languageChoiceSupported) 3 else 2,
					icon = Icons.Default.Palette,
					title = stringResource(R.string.monet),
					text = stringResource(if (dynamicSupported) R.string.monet_hint else R.string.monet_unsupported),
					checked = settings.dynamicColor && dynamicSupported,
					enabled = dynamicSupported,
					onChange = { scope.launch { repo.setDynamicColor(it) } },
				)
			}
			item {
				SwitchRow(
					index = if (languageChoiceSupported) 2 else 1, count = if (languageChoiceSupported) 3 else 2,
					icon = Icons.Default.Contrast,
					title = stringResource(R.string.amoled),
					text = stringResource(R.string.amoled_hint),
					checked = settings.amoled,
					enabled = true,
					onChange = { scope.launch { repo.setAmoled(it) } },
				)
			}
			item { SectionHeader(stringResource(R.string.profile_tabs_block)) }
			item {
				val tabsText = settings.visibleTabs.map { it.toSection() }.distinct().map { stringResource(it.title) }.joinToString(" · ")
				SegmentedListItem(
					onClick = { editingTabs = true },
					shapes = ListItemDefaults.segmentedShapes(0, 1),
					colors = rowColors(),
					leadingContent = { Icon(Icons.Default.Tune, null) },
					supportingContent = { Text(tabsText) },
				) {
					Text(stringResource(R.string.profile_tabs_row), style = MaterialTheme.typography.titleMedium)
				}
			}
			item { SectionHeader(stringResource(R.string.startup_section)) }
			item {
				SwitchRow(
					index = 0, count = 1,
					icon = Icons.Default.Home,
					title = stringResource(R.string.open_last_profile),
					text = stringResource(R.string.open_last_profile_hint),
					checked = settings.openLastProfile,
					enabled = true,
					onChange = { scope.launch { repo.setOpenLastProfile(it) } },
				)
			}
			item { SectionHeader(stringResource(R.string.app_icon_title)) }
			item { IconSection() }
			reminderSettingsItems()
			aiSettingsItems()
			backupSettingsItems()
		}
		}
	}
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SwitchRow(
	index: Int,
	count: Int,
	icon: ImageVector,
	title: String,
	text: String,
	checked: Boolean,
	enabled: Boolean,
	onChange: (Boolean) -> Unit,
) {
	val haptics = rememberHaptics()
	SegmentedListItem(
		onClick = { haptics.toggle(!checked); onChange(!checked) },
		enabled = enabled,
		shapes = ListItemDefaults.segmentedShapes(index, count),
		colors = rowColors(),
		leadingContent = { Icon(icon, null) },
		supportingContent = { Text(text) },
		trailingContent = {
			Switch(
				checked = checked,
				onCheckedChange = null,
				enabled = enabled,
				thumbContent = if (checked) ({ Icon(Icons.Default.Check, null, Modifier.padding(2.dp)) }) else null,
			)
		},
	) { Text(title, style = MaterialTheme.typography.titleMedium) }
}
