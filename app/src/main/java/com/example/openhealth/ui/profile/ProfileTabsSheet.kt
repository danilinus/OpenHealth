@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.example.openhealth.ui.profile

import com.example.openhealth.ui.common.rememberHaptics
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.offset
import com.example.openhealth.R
import com.example.openhealth.domain.ProfileTab
import com.example.openhealth.domain.ProfileTabs
import com.example.openhealth.ui.common.ActionIcons
import com.example.openhealth.ui.common.EditSheet
import com.example.openhealth.ui.common.HapticSwitch
import com.example.openhealth.ui.common.rowColors
import kotlin.math.roundToInt

/**
 * Какие вкладки показывать внизу и в каком порядке. Порядок меняют перетаскиванием за ручку: строка приподнимается,
 * соседние уступают место с тактильным щелчком.
 * Скрытые вкладки остаются в списке, их можно вернуть. Видимых не может быть меньше [ProfileTabs.MIN_VISIBLE].
 */
@Composable
fun ProfileTabsSheet(visibleIn: List<ProfileTab>, onDismiss: () -> Unit, onSave: (List<ProfileTab>) -> Unit) {
	// «Графики» объединены с «Препаратами», «Записи» — с «Дневником»: отдельных строк для них нет
	val merged = setOf(ProfileTab.SCHEDULES, ProfileTab.RECORDS)
	val visible = visibleIn.filterNot { it in merged }
	// Сначала видимые в их порядке, затем скрытые в порядке по умолчанию
	var order by remember { mutableStateOf(visible + ProfileTabs.DEFAULT.filterNot { it in visible || it in merged }) }
	var shown by remember { mutableStateOf(visible.toSet()) }
	var dragging by remember { mutableStateOf<ProfileTab?>(null) }
	var dragOffset by remember { mutableFloatStateOf(0f) }
	var rowHeightPx by remember { mutableFloatStateOf(0f) }
	val gapPx = with(LocalDensity.current) { ListItemDefaults.SegmentedGap.toPx() }
	val haptics = rememberHaptics()

	EditSheet(
		title = stringResource(R.string.tabs_title),
		saveLabel = stringResource(R.string.save),
		saveEnabled = shown.size >= ProfileTabs.MIN_VISIBLE,
		onDismiss = onDismiss,
		onSave = { onSave(order.filter { it in shown }) },
		dirty = order != visible + ProfileTabs.DEFAULT.filterNot { it in visible || it in merged } || shown != visible.toSet(),
	) {
		Text(stringResource(R.string.tabs_hint), style = MaterialTheme.typography.bodySmall)
		Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
			order.forEachIndexed { index, tab ->
				// key — строка держит своё состояние жеста, когда соседние меняются местами
				key(tab) {
					val section = tab.toSection()
					val isShown = tab in shown
					val isDragged = dragging == tab
					SegmentedListItem(
						onClick = { shown = toggle(shown, tab) },
						shapes = ListItemDefaults.segmentedShapes(index, order.size),
						colors = rowColors(),
						modifier = Modifier
							.fillMaxWidth()
							.onSizeChanged { rowHeightPx = it.height + gapPx }
							.zIndex(if (isDragged) 1f else 0f)
							.offset { IntOffset(0, if (isDragged) dragOffset.roundToInt() else 0) }
							// перетаскиваемая строка приподнята над остальными
							.graphicsLayer {
								val lift = if (isDragged) 1f else 0f
								scaleX = 1f + 0.03f * lift
								scaleY = 1f + 0.03f * lift
								shadowElevation = 8.dp.toPx() * lift
								shape = RoundedCornerShape(16.dp)
							},
						leadingContent = {
							Icon(
								ActionIcons.dragHandle,
								contentDescription = stringResource(R.string.tab_drag_handle),
								modifier = Modifier.size(40.dp).padding(8.dp).pointerInput(tab) {
									detectDragGestures(
										onDragStart = { haptics.longPress(); dragging = tab; dragOffset = 0f },
										onDragEnd = { dragging = null; dragOffset = 0f },
										onDragCancel = { dragging = null; dragOffset = 0f },
										onDrag = { change, amount ->
											change.consume()
											dragOffset += amount.y
											val i = order.indexOf(tab)
											// переставляем, когда строка сдвинулась больше чем на полшага
											if (rowHeightPx > 0f) {
												if (dragOffset > rowHeightPx / 2 && i < order.lastIndex) {
													order = swap(order, i, i + 1)
													dragOffset -= rowHeightPx
													haptics.tick()
												} else if (dragOffset < -rowHeightPx / 2 && i > 0) {
													order = swap(order, i, i - 1)
													dragOffset += rowHeightPx
													haptics.tick()
												}
											}
										},
									)
								},
							)
						},
						trailingContent = {
							HapticSwitch(checked = isShown, onCheckedChange = { shown = toggle(shown, tab) })
						},
					) {
						Row(verticalAlignment = Alignment.CenterVertically) {
							Icon(section.icon, contentDescription = null, modifier = Modifier.size(20.dp))
							Spacer(Modifier.width(12.dp))
							Text(stringResource(section.title))
						}
					}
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
