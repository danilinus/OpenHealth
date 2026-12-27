package com.example.openhealth.ui.common

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Ряд чипов с горизонтальной прокруткой: длинный список вариантов занимает одну строку. Прокручивается до краёв экрана, а не
 * обрезается на полях: [edge] — боковой отступ содержимого, в котором стоит ряд (в покое чипы выровнены по нему).
 */
@Composable
fun ChipRow(modifier: Modifier = Modifier, edge: Dp = FormEdge, content: @Composable RowScope.() -> Unit) {
	// Без невидимого поля 48 dp над и под чипами: иначе заголовок и настройки отъезжают от ряда. Касание у края система засчитывает сама
	CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
		Row(
			modifier.bleed(edge).horizontalScroll(rememberScrollState()).padding(horizontal = edge),
			horizontalArrangement = Arrangement.spacedBy(8.dp),
			content = content,
		)
	}
}

/**
 * Расширяет содержимое на [edge] в обе стороны за поля родителя; место в разметке остаётся прежним. Нужен и анимации вокруг
 * ряда: затухание рисует блок в слой по его границам, и у блока уже ряда края ряда срезались бы.
 */
internal fun Modifier.bleed(edge: Dp) = layout { measurable, constraints ->
	val extra = edge.roundToPx()
	val width = constraints.maxWidth + extra * 2
	val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
	layout(constraints.maxWidth, placeable.height) { placeable.place(-extra, 0) }
}
