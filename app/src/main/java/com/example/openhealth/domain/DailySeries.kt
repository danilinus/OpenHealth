package com.example.openhealth.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/**
 * Ряд по дням для длинных периодов: при двух-трёх измерениях в день линия иначе скачет «утро — вечер». Каждый день
 * сводится к среднему, точка ставится на полдень этого дня. Среднее — [BigDecimal] с точностью самого точного значения дня.
 */
object DailySeries {
	/** Сводить ли по дням: период длиннее [minDays] дней и в среднем больше одного измерения на день с измерениями. */
	fun needed(points: List<SeriesPoint>, periodDays: Int, zone: ZoneId, minDays: Int = 10): Boolean {
		if (periodDays < minDays || points.isEmpty()) return false
		val days = points.map { Instant.ofEpochMilli(it.at).atZone(zone).toLocalDate() }.distinct().size
		return points.size > days
	}

	/** Среднее за каждый день: точка в полдень, дни по порядку. */
	fun average(points: List<SeriesPoint>, zone: ZoneId): List<SeriesPoint> =
		points.groupBy { Instant.ofEpochMilli(it.at).atZone(zone).toLocalDate() }.toSortedMap().map { (day, list) ->
			val scale = list.maxOf { it.value.scale().coerceAtLeast(0) }
			val sum = list.fold(BigDecimal.ZERO) { acc, p -> acc + p.value }
			SeriesPoint(day.atTime(LocalTime.NOON).atZone(zone).toInstant().toEpochMilli(), sum.divide(BigDecimal(list.size), scale, RoundingMode.HALF_UP))
		}
}
