@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.example.openhealth.R
import com.example.openhealth.domain.ProfileTab
import com.example.openhealth.domain.ProfileTabs
import com.example.openhealth.ui.common.EditSheet
import com.example.openhealth.ui.common.HapticSwitch
import com.example.openhealth.ui.common.TooltipIconButton
import com.example.openhealth.ui.common.rowColors

/**
 * Какие вкладки показывать внизу и в каком порядке. Скрытые вкладки остаются в списке, их можно вернуть.
 * Видимых не может быть меньше [ProfileTabs.MIN_VISIBLE].
 */
@Composable
fun ProfileTabsSheet(visible: List<ProfileTab>, onDismiss: () -> Unit, onSave: (List<ProfileTab>) -> Unit) {
	// Сначала видимые в их порядке, затем скрытые в порядке по умолчанию
	var order by remember { mutableStateOf(visible + ProfileTabs.DEFAULT.filterNot { it in visible }) }
	var shown by remember { mutableStateOf(visible.toSet()) }
	EditSheet(
		title = stringResource(R.string.tabs_title),
		saveLabel = stringResource(R.string.save),
		saveEnabled = shown.size >= ProfileTabs.MIN_VISIBLE,
		onDismiss = onDismiss,
		onSave = { onSave(order.filter { it in shown }) },
		dirty = order != visible + ProfileTabs.DEFAULT.filterNot { it in visible } || shown != visible.toSet(),
	) {
		Text(stringResource(R.string.tabs_hint), style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
		Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
			order.forEachIndexed { index, tab ->
				val section = ProfileSection.valueOf(tab.name)
				val isShown = tab in shown
				SegmentedListItem(
					onClick = { shown = toggle(shown, tab) },
					shapes = ListItemDefaults.segmentedShapes(index, order.size),
					colors = rowColors(),
					leadingContent = { androidx.compose.material3.Icon(section.icon, contentDescription = null) },
					trailingContent = {
						Row(verticalAlignment = Alignment.CenterVertically) {
							TooltipIconButton(stringResource(R.string.tab_move_up), Icons.Default.KeyboardArrowUp, {
								if (index > 0) order = swap(order, index, index - 1)
							}, enabled = index > 0)
							TooltipIconButton(stringResource(R.string.tab_move_down), Icons.Default.KeyboardArrowDown, {
								if (index < order.lastIndex) order = swap(order, index, index + 1)
							}, enabled = index < order.lastIndex)
							HapticSwitch(
								checked = isShown,
								onCheckedChange = { shown = toggle(shown, tab) },
							)
						}
					},
				) {
					Text(stringResource(section.title))
				}
			}
		}
	}
}

/** Переключает видимость вкладки, не опуская число видимых ниже минимума. */
private fun toggle(shown: Set<ProfileTab>, tab: ProfileTab): Set<ProfileTab> = when {
	tab in shown && shown.size <= ProfileTabs.MIN_VISIBLE -> shown
	tab in shown -> shown - tab
	else -> shown + tab
}

private fun <T> swap(list: List<T>, i: Int, j: Int): List<T> = list.toMutableList().apply { this[i] = list[j]; this[j] = list[i] }
