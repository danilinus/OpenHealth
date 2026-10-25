@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.common

import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector

/** Пункт меню действий. [destructive] — опасное действие (удаление): красный цвет и отдельная группа. */
class MenuAction(
	val label: String,
	val icon: ImageVector,
	val destructive: Boolean = false,
	/** Подпись мелким текстом под названием пункта. */
	val supporting: String? = null,
	val onClick: () -> Unit,
)

/**
 * Меню действий в стиле Material 3 Expressive: всплывающее окно со сгруппированными пунктами
 * (`DropdownMenuPopup` + `DropdownMenuGroup`). [groups] — группы пунктов; опасные действия принято класть в последнюю группу.
 */
@Composable
fun ActionMenu(expanded: Boolean, onDismiss: () -> Unit, groups: List<List<MenuAction>>) {
	val total = groups.sumOf { it.size }
	DropdownMenuPopup(expanded = expanded, onDismissRequest = onDismiss) {
		var offset = 0
		groups.forEachIndexed { groupIndex, items ->
			val first = offset
			offset += items.size
			DropdownMenuGroup(shapes = MenuDefaults.groupShape(groupIndex, groups.size)) {
				items.forEachIndexed { index, action ->
					val danger = MaterialTheme.colorScheme.error
					DropdownMenuItem(
						text = { Text(action.label) },
						supportingText = action.supporting?.let { support -> { Text(support, style = MaterialTheme.typography.labelSmall) } },
						onClick = { onDismiss(); action.onClick() },
						// Форма пункта — по его месту во всём меню, чтобы подсветка нажатия повторяла скругления групп
						shape = MenuDefaults.itemShape(first + index, total).shape,
						leadingIcon = { Icon(action.icon, contentDescription = null) },
						colors = if (action.destructive) {
							MenuDefaults.itemColors(textColor = danger, leadingIconColor = danger)
						} else {
							MenuDefaults.itemColors()
						},
					)
				}
			}
		}
	}
}
