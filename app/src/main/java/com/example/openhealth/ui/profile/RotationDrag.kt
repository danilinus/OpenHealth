package com.example.openhealth.ui.profile

import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import com.example.openhealth.ui.common.Haptics
import com.example.openhealth.ui.common.rememberHaptics
import com.example.openhealth.ui.theme.Motion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

internal fun rotationKey(id: Int) = "day-$id"

/**
 * Перетаскивание дней своего цикла за ручку. Карточка идёт за пальцем и меняется местами с соседней, пройдя половину её высоты;
 * у края экрана список прокручивается сам, чтобы день можно было унести далеко.
 */
@Stable
internal class RotationDrag(private val state: PatternState, private val editing: PatternEditing, private val list: LazyListState, private val haptics: Haptics, private val scope: CoroutineScope) {
	/** Постоянный номер дня под пальцем (или ещё встающего на место после отпускания). */
	var id by mutableStateOf<Int?>(null)
		private set
	var offset by mutableFloatStateOf(0f)
		private set
	var held by mutableStateOf(false)
		private set
	private var settling: Job? = null

	private fun item(id: Int): LazyListItemInfo? = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == rotationKey(id) }

	fun start(day: Int) {
		settling?.cancel()
		haptics.longPress()
		id = day
		offset = 0f
		held = true
	}

	fun drag(dy: Float) {
		offset += dy
		swapIfPassed()
	}

	fun stop() {
		held = false
		settling = scope.launch {
			animate(offset, 0f, animationSpec = Motion.spatialFast()) { value, _ -> offset = value }
			id = null
		}
	}

	private fun swapIfPassed() {
		val day = id ?: return
		val ids = state.rotationIds
		val at = ids.indexOf(day)
		val me = item(day) ?: return
		val above = ids.getOrNull(at - 1)?.let(::item)
		val below = ids.getOrNull(at + 1)?.let(::item)
		// Прошлая перестановка ещё не легла в разметку — ждём следующего кадра
		if (above != null && above.index != me.index - 1 || below != null && below.index != me.index + 1) return
		val (to, step) = when {
			below != null && offset > below.size / 2f -> at + 1 to -below.size
			above != null && offset < -above.size / 2f -> at - 1 to above.size
			else -> return
		}
		// Список держится за первую видимую строку; если переезжает она, он уехал бы вместе с ней
		val first = list.firstVisibleItemIndex
		if (first == me.index || first == me.index + (to - at)) list.requestScrollToItem(first, list.firstVisibleItemScrollOffset)
		editing.move { state.moveRotationDay(day, to) }
		offset += step
		haptics.tick()
	}

	/** Прокрутка у края: чем дальше карточка вышла за край, тем быстрее. */
	suspend fun scrollAtEdges() {
		while (kotlin.coroutines.coroutineContext.isActive && held) {
			withFrameNanos { }
			val me = id?.let(::item) ?: continue
			val info = list.layoutInfo
			val top = me.offset + offset
			val over = when {
				offset < 0 && top < info.viewportStartOffset -> top - info.viewportStartOffset
				offset > 0 && top + me.size > info.viewportEndOffset -> top + me.size - info.viewportEndOffset
				else -> continue
			}
			offset += list.scrollBy((over * 0.15f).coerceIn(-24f, 24f))
			swapIfPassed()
		}
	}

	fun handle(day: Int): Modifier = Modifier.pointerInput(day) {
		detectDragGestures(
			onDragStart = { start(day) },
			onDragEnd = { stop() },
			onDragCancel = { stop() },
			onDrag = { change, amount -> change.consume(); drag(amount.y) },
		)
	}
}

@Composable
internal fun rememberRotationDrag(state: PatternState, editing: PatternEditing, list: LazyListState): RotationDrag {
	val haptics = rememberHaptics()
	val scope = rememberCoroutineScope()
	val drag = remember(state, editing, list) { RotationDrag(state, editing, list, haptics, scope) }
	LaunchedEffect(drag.held) { if (drag.held) drag.scrollAtEdges() }
	return drag
}
