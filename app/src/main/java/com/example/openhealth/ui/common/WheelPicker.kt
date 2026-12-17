package com.example.openhealth.ui.common

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Высота одной строки колеса и число видимых строк (нечётное: посередине — выбранная). */
val WheelItemHeight: Dp = 44.dp
const val WheelVisibleCount = 5

/**
 * Колесо выбора: список значений, которые листаются пальцем и сами встают по центру. Выбранное значение — в полосе по
 * центру; остальные уменьшаются и бледнеют к краям. На каждом шаге — тактильный «тик». Касание строки подводит её к центру.
 * Полосу выделения рисует контейнер ([WheelBand]), так что несколько колёс стоят в одной общей полосе.
 */
@Composable
fun WheelPicker(
	items: List<String>,
	selectedIndex: Int,
	onSelected: (Int) -> Unit,
	modifier: Modifier = Modifier,
	itemHeight: Dp = WheelItemHeight,
	/** `false` — выбор сообщается только когда колесо остановилось, а не на каждом шаге (список вокруг может меняться). */
	liveUpdates: Boolean = true,
) {
	val haptics = rememberHaptics()
	val liveNow by rememberUpdatedState(liveUpdates)
	val scope = rememberCoroutineScope()
	val safeIndex = selectedIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
	val state = rememberLazyListState(initialFirstVisibleItemIndex = safeIndex)
	val onSelectedNow by rememberUpdatedState(onSelected)
	val itemsSize by rememberUpdatedState(items.size)
	val itemPx = with(androidx.compose.ui.platform.LocalDensity.current) { itemHeight.toPx() }

	// Индекс строки, ближайшей к центру окна колеса: он и есть выбранное значение
	val centered by remember(state) {
		derivedStateOf {
			val info = state.layoutInfo
			val center = (info.viewportStartOffset + info.viewportEndOffset) / 2f
			info.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2f - center) }?.index ?: safeIndex
		}
	}
	LaunchedEffect(state) {
		snapshotFlow { centered }.distinctUntilChanged().collect { index ->
			if (index in 0 until itemsSize && state.isScrollInProgress) {
				haptics.tick()
				if (liveNow) onSelectedNow(index)
			}
		}
	}
	// Значение изменили снаружи (сброс, другое колесо): колесо подъезжает к нему
	val lastSize = remember { intArrayOf(items.size) }
	LaunchedEffect(safeIndex, items.size) {
		if (state.isScrollInProgress) return@LaunchedEffect
		if (lastSize[0] != items.size) {
			// Список стал другим (например, короткое колесо стало полным): встаём на выбранное сразу, без долгой прокрутки
			lastSize[0] = items.size
			state.scrollToItem(safeIndex)
		} else if (centered != safeIndex) {
			state.animateScrollToItem(safeIndex)
		}
	}
	// Колесо остановилось: итоговое значение сообщается и без движения (например, после касания строки)
	LaunchedEffect(state) {
		snapshotFlow { state.isScrollInProgress }.distinctUntilChanged().collect { moving ->
			if (!moving && centered in 0 until itemsSize) onSelectedNow(centered)
		}
	}

	val pad = itemHeight * (WheelVisibleCount / 2)
	LazyColumn(
		state = state,
		flingBehavior = rememberSnapFlingBehavior(state, snapPosition = SnapPosition.Center),
		contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = pad),
		modifier = modifier
			.height(itemHeight * WheelVisibleCount)
			// Края растворяются: значения уходят в фон, а не обрезаются
			.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
			.drawWithContent {
				drawContent()
				drawRect(
					Brush.verticalGradient(
						0f to Color.Transparent,
						0.28f to Color.Black,
						0.72f to Color.Black,
						1f to Color.Transparent,
					),
					blendMode = BlendMode.DstIn,
				)
			},
		horizontalAlignment = Alignment.CenterHorizontally,
	) {
		itemsIndexed(items) { index, label ->
			WheelItem(
				label = label,
				index = index,
				state = state,
				itemPx = itemPx,
				height = itemHeight,
				onClick = {
					haptics.tick()
					scope.launch { state.animateScrollToItem(index) }
				},
			)
		}
	}
}

@Composable
private fun WheelItem(
	label: String,
	index: Int,
	state: androidx.compose.foundation.lazy.LazyListState,
	itemPx: Float,
	height: Dp,
	onClick: () -> Unit,
) {
	// Расстояние до центра в строках считается на этапе отрисовки: колесо не пересобирается на каждый кадр
	Box(
		Modifier
			.fillMaxWidth()
			.height(height)
			.graphicsLayer {
				val info = state.layoutInfo
				val center = (info.viewportStartOffset + info.viewportEndOffset) / 2f
				val me = info.visibleItemsInfo.firstOrNull { it.index == index }
				val distance = if (me == null) WheelVisibleCount.toFloat() else abs(me.offset + me.size / 2f - center) / itemPx
				val closeness = (1f - distance / 2.2f).coerceIn(0f, 1f)
				val scale = 0.72f + 0.34f * closeness
				scaleX = scale
				scaleY = scale
				alpha = 0.28f + 0.72f * closeness
			}
			.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
		contentAlignment = Alignment.Center,
	) {
		Text(
			label,
			style = MaterialTheme.typography.headlineSmall,
			fontWeight = FontWeight.Medium,
			textAlign = TextAlign.Center,
			maxLines = 1,
			softWrap = false,
		)
	}
}

/**
 * Контейнер колёс: общая полоса выделения по центру (скруглённая плашка), поверх неё — колёса [content]. Полоса мягко
 * «пружинит», когда колесо включают в работу ([active]).
 */
@Composable
fun WheelBand(modifier: Modifier = Modifier, active: Boolean = false, content: @Composable () -> Unit) {
	val colors = MaterialTheme.colorScheme
	val grow by animateFloatAsState(
		if (active) 1.04f else 1f,
		animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
		label = "wheel band",
	)
	Box(modifier.fillMaxWidth().height(WheelItemHeight * WheelVisibleCount), contentAlignment = Alignment.Center) {
		Box(
			Modifier
				.fillMaxWidth()
				.height(WheelItemHeight)
				.padding(horizontal = 4.dp)
				.graphicsLayer { scaleX = grow; scaleY = grow }
				.drawWithContent {
					drawRoundRect(colors.secondaryContainer, cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2f))
				},
		)
		Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
	}
}

/**
 * Горизонтальное колесо одного целого числа: подпись сверху, под ней лента чисел, которую листают пальцем в стороны.
 * Выбранное число стоит в полосе по центру, соседние уменьшаются и бледнеют; на каждом шаге — тактильный «тик».
 * [value] — число текстом (как хранят формы); пустое или вне диапазона показывается как ближайшее допустимое и сразу записывается.
 */
@Composable
fun HorizontalNumberWheel(
	label: String,
	value: String,
	onValue: (String) -> Unit,
	range: IntRange,
	modifier: Modifier = Modifier,
	suffix: String? = null,
) {
	val colors = MaterialTheme.colorScheme
	val haptics = rememberHaptics()
	val scope = rememberCoroutineScope()
	val current = value.toIntOrNull()?.coerceIn(range.first, range.last) ?: range.first
	val onValueNow by rememberUpdatedState(onValue)
	// Пустое поле сразу получает видимое на колесе число: на экране и в данных одно и то же
	LaunchedEffect(value) { if (value.toIntOrNull() != current) onValueNow(current.toString()) }

	Column(modifier.fillMaxWidth(), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp)) {
		Row(verticalAlignment = Alignment.CenterVertically) {
			Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
			if (suffix != null) Text(suffix, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
		}
		androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().height(56.dp)) {
			val itemWidth = maxWidth / 5
			val itemPx = with(androidx.compose.ui.platform.LocalDensity.current) { itemWidth.toPx() }
			val count = range.last - range.first + 1
			val state = rememberLazyListState(initialFirstVisibleItemIndex = current - range.first)
			val centered by remember(state) {
				derivedStateOf {
					val info = state.layoutInfo
					val center = (info.viewportStartOffset + info.viewportEndOffset) / 2f
					info.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2f - center) }?.index ?: (current - range.first)
				}
			}
			LaunchedEffect(state) {
				snapshotFlow { centered }.distinctUntilChanged().collect { index ->
					if (index in 0 until count && state.isScrollInProgress) {
						haptics.tick()
						onValueNow((range.first + index).toString())
					}
				}
			}
			LaunchedEffect(current) {
				if (!state.isScrollInProgress && centered != current - range.first) state.animateScrollToItem(current - range.first)
			}
			Box(
				Modifier
					.align(Alignment.Center)
					.width(itemWidth)
					.height(48.dp)
					.drawWithContent { drawRoundRect(colors.secondaryContainer, cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2f)) },
			)
			androidx.compose.foundation.lazy.LazyRow(
				state = state,
				flingBehavior = rememberSnapFlingBehavior(state, snapPosition = SnapPosition.Center),
				contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = itemWidth * 2),
				modifier = Modifier
					.fillMaxSize()
					.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
					.drawWithContent {
						drawContent()
						drawRect(
							Brush.horizontalGradient(0f to Color.Transparent, 0.2f to Color.Black, 0.8f to Color.Black, 1f to Color.Transparent),
							blendMode = BlendMode.DstIn,
						)
					},
				verticalAlignment = Alignment.CenterVertically,
			) {
				items(count) { index ->
					Box(
						Modifier
							.width(itemWidth)
							.fillMaxHeight()
							.graphicsLayer {
								val info = state.layoutInfo
								val center = (info.viewportStartOffset + info.viewportEndOffset) / 2f
								val me = info.visibleItemsInfo.firstOrNull { it.index == index }
								val distance = if (me == null) 5f else abs(me.offset + me.size / 2f - center) / itemPx
								val closeness = (1f - distance / 2.2f).coerceIn(0f, 1f)
								val scale = 0.72f + 0.34f * closeness
								scaleX = scale
								scaleY = scale
								alpha = 0.28f + 0.72f * closeness
							}
							.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
								haptics.tick()
								scope.launch { state.animateScrollToItem(index) }
							},
						contentAlignment = Alignment.Center,
					) {
						Text(
							(range.first + index).toString(),
							style = MaterialTheme.typography.titleLarge,
							fontWeight = FontWeight.Medium,
							maxLines = 1,
							softWrap = false,
						)
					}
				}
			}
		}
	}
}
