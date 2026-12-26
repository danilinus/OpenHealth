package com.example.openhealth.ui.profile

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.openhealth.R
import com.example.openhealth.ui.common.ActionIcons
import com.example.openhealth.ui.common.formatTime
import com.example.openhealth.ui.theme.Motion
import java.time.LocalTime

private val CellHeight = 36.dp
private val CellGap = 8.dp
private val RemoveWidth = 32.dp

/** Плитка времени в сетке; ушедшая остаётся на своём месте, пока не исчезнет. */
private class TimeCellState(val time: LocalTime, index: Int, appeared: Boolean) {
	var index by mutableIntStateOf(index)
	var leaving by mutableStateOf(false)
	val shown = Animatable(if (appeared) 1f else 0f)
}

/**
 * Времена приёма ровной сеткой: касание плитки — изменить время, крестик — убрать. Последняя плитка добавляет время и
 * занимает остаток ряда, поэтому правый край всегда ровный; когда ей достаётся одна клетка, на ней только «+».
 * Новое время вырастает на своём месте, убранное сжимается, остальные плитки переезжают.
 */
@Composable
internal fun TimeGrid(times: List<LocalTime>, addLabel: String, onEdit: (LocalTime) -> Unit, onRemove: (LocalTime) -> Unit, onAdd: () -> Unit, modifier: Modifier = Modifier) {
	val cells = remember { mutableStateListOf<TimeCellState>().apply { times.distinct().forEachIndexed { i, time -> add(TimeCellState(time, i, appeared = true)) } } }
	LaunchedEffect(times) {
		val unique = times.distinct()
		cells.forEach { if (it.time !in unique) it.leaving = true }
		unique.forEachIndexed { i, time ->
			val cell = cells.firstOrNull { it.time == time }
			if (cell == null) cells.add(TimeCellState(time, i, appeared = false)) else { cell.index = i; cell.leaving = false }
		}
	}
	BoxWithConstraints(modifier.fillMaxWidth()) {
		// Самая узкая клетка, в которую встаёт время с крестиком: с крупным шрифтом колонок меньше
		val narrow = 10.dp + RemoveWidth + 44.dp * LocalDensity.current.fontScale
		val columns = ((maxWidth + CellGap) / (narrow + CellGap)).toInt().coerceAtLeast(1)
		val cellWidth = (maxWidth - CellGap * (columns - 1)) / columns
		fun left(index: Int): Dp = (cellWidth + CellGap) * (index % columns)
		fun top(index: Int): Dp = (CellHeight + CellGap) * (index / columns)
		val full = maxWidth
		val count = cells.count { !it.leaving }
		val height by animateDpAsState(top(count) + CellHeight, Motion.effects(), label = "grid height")
		// Плитки ниже обычных 48 dp; касание рядом с краем система засчитывает сама
		CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
			Box(Modifier.fillMaxWidth().height(height)) {
				// Правый край плитки «Добавить» не дрожит: место и ширина меняются без пружинения
				val addLeft by animateDpAsState(left(count), Motion.effects(), label = "add x")
				val addTop by animateDpAsState(top(count), Motion.effects(), label = "add y")
				val addWidth by animateDpAsState(full - left(count), Motion.effects(), label = "add width")
				AddCell(
					addLabel,
					showLabel = columns - count % columns > 1 || columns == 1,
					onAdd,
					Modifier.offset(addLeft, addTop).width(addWidth),
				)
				cells.forEach { cell ->
					key(cell.time) {
						LaunchedEffect(cell.leaving) {
							if (cell.leaving) {
								cell.shown.animateTo(0f, Motion.exit())
								cells.remove(cell)
							} else {
								cell.shown.animateTo(1f, Motion.spatialFast())
							}
						}
						val x by animateDpAsState(left(cell.index), Motion.spatialFast(), label = "cell x")
						val y by animateDpAsState(top(cell.index), Motion.spatialFast(), label = "cell y")
						TimeCell(
							cell.time,
							onEdit = { if (!cell.leaving) onEdit(cell.time) },
							onRemove = { if (!cell.leaving) onRemove(cell.time) },
							Modifier.offset(x, y).width(cellWidth).graphicsLayer {
								val k = cell.shown.value
								alpha = k.coerceIn(0f, 1f)
								scaleX = 0.7f + 0.3f * k
								scaleY = scaleX
							},
						)
					}
				}
			}
		}
	}
}

@Composable
private fun TimeCell(time: LocalTime, onEdit: () -> Unit, onRemove: () -> Unit, modifier: Modifier) {
	val colors = MaterialTheme.colorScheme
	Surface(onClick = onEdit, shape = MaterialTheme.shapes.medium, color = colors.secondaryContainer, contentColor = colors.onSecondaryContainer, modifier = modifier.height(CellHeight)) {
		Row(verticalAlignment = Alignment.CenterVertically) {
			Text(
				formatTime(time),
				style = MaterialTheme.typography.titleMedium,
				textAlign = TextAlign.Center,
				maxLines = 1,
				softWrap = false,
				modifier = Modifier.weight(1f).padding(start = 10.dp),
			)
			Box(Modifier.width(RemoveWidth).fillMaxHeight().clickable(role = Role.Button, onClick = onRemove), contentAlignment = Alignment.Center) {
				Icon(
					Icons.Rounded.Close,
					contentDescription = stringResource(R.string.schedule_time_remove, formatTime(time)),
					modifier = Modifier.size(16.dp),
				)
			}
		}
	}
}

@Composable
private fun AddCell(label: String, showLabel: Boolean, onClick: () -> Unit, modifier: Modifier) {
	val colors = MaterialTheme.colorScheme
	Surface(
		onClick = onClick,
		shape = MaterialTheme.shapes.medium,
		color = Color.Transparent,
		contentColor = colors.primary,
		border = BorderStroke(1.dp, colors.outlineVariant),
		modifier = modifier.height(CellHeight).semantics { if (!showLabel) contentDescription = label },
	) {
		Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
			Icon(ActionIcons.add, contentDescription = null, modifier = Modifier.size(20.dp))
			AnimatedVisibility(
				visible = showLabel,
				enter = fadeIn(Motion.effects()) + expandHorizontally(Motion.effects()),
				exit = fadeOut(Motion.exit()) + shrinkHorizontally(Motion.effects()),
			) {
				Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 8.dp))
			}
		}
	}
}
