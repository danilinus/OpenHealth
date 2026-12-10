package com.example.openhealth.ui.common

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import com.example.openhealth.domain.ReferenceZones
import com.example.openhealth.domain.Zone
import com.example.openhealth.ui.theme.SuccessGreen
import com.example.openhealth.ui.theme.ZoneOrange
import com.example.openhealth.ui.theme.ZoneYellow

/** Цвета зон референса: зелёная, жёлтая, оранжевая — смысловые, красная — `error` темы. */
class ZonePalette(val green: Color, val yellow: Color, val orange: Color, val red: Color) {
	fun of(zone: Zone): Color = when (zone) {
		Zone.GREEN -> green
		Zone.YELLOW -> yellow
		Zone.ORANGE -> orange
		Zone.RED -> red
	}
}

@Composable
fun zonePalette(): ZonePalette = ZonePalette(SuccessGreen, ZoneYellow, ZoneOrange, MaterialTheme.colorScheme.error)

/**
 * Зоны за графиком: полосы от [bottom] до [top] по оси значений [y]. [all] — все зоны (с красной за их пределами),
 * иначе только норма: так на графике из нескольких линий зоны разных линий не перекрывают друг друга.
 * По границам нормы — тонкие линии.
 */
fun DrawScope.drawZones(
	zones: ReferenceZones,
	palette: ZonePalette,
	y: (Float) -> Float,
	left: Float,
	right: Float,
	top: Float,
	bottom: Float,
	all: Boolean,
) {
	if (zones.isEmpty) return
	zones.bands().filter { all || it.zone == Zone.GREEN }.forEach { band ->
		val upper = band.to?.let { y(it.toFloat()) }?.coerceIn(top, bottom) ?: top
		val lower = band.from?.let { y(it.toFloat()) }?.coerceIn(top, bottom) ?: bottom
		if (lower > upper) drawRect(palette.of(band.zone).copy(alpha = if (band.zone == Zone.GREEN) 0.16f else 0.12f), Offset(left, upper), Size(right - left, lower - upper))
	}
	listOfNotNull(zones.green.min, zones.green.max).forEach { bound ->
		val yy = y(bound.toFloat())
		if (yy in top..bottom) drawLine(palette.green.copy(alpha = 0.55f), Offset(left, yy), Offset(right, yy), strokeWidth = 1.dp.toPx())
	}
}
