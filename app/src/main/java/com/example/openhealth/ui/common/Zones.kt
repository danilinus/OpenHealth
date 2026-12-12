package com.example.openhealth.ui.common

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import com.example.openhealth.domain.ReferenceZones
import com.example.openhealth.domain.Zone
import com.example.openhealth.ui.theme.SuccessGreen
import com.example.openhealth.ui.theme.ZoneYellow

/**
 * Цвета зон референса: зелёная — норма; настораживающие и красная — плавно от жёлтого к красному (`error` темы) по
 * номеру зоны ([Zone.heat]): между жёлтым и красным может быть сколько угодно зон, и у каждой свой оттенок.
 */
class ZonePalette(val green: Color, val yellow: Color, val red: Color) {
	fun of(zone: Zone): Color = if (zone.isGreen) green else lerp(yellow, red, zone.heat)

	/** Цвет [level]-й настораживающей зоны из [outer] (за последней — красная). */
	fun outer(level: Int, outer: Int): Color = of(Zone(level, outer))
}

@Composable
fun zonePalette(): ZonePalette = ZonePalette(SuccessGreen, ZoneYellow, MaterialTheme.colorScheme.error)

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
	zones.bands().filter { all || it.zone.isGreen }.forEach { band ->
		val upper = band.to?.let { y(it.toFloat()) }?.coerceIn(top, bottom) ?: top
		val lower = band.from?.let { y(it.toFloat()) }?.coerceIn(top, bottom) ?: bottom
		if (lower > upper) drawRect(palette.of(band.zone).copy(alpha = if (band.zone.isGreen) 0.16f else 0.12f), Offset(left, upper), Size(right - left, lower - upper))
	}
	listOfNotNull(zones.green.min, zones.green.max).forEach { bound ->
		val yy = y(bound.toFloat())
		if (yy in top..bottom) drawLine(palette.green.copy(alpha = 0.55f), Offset(left, yy), Offset(right, yy), strokeWidth = 1.dp.toPx())
	}
}
