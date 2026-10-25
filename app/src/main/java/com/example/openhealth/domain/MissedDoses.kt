package com.example.openhealth.domain

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * Чистые функции для уведомлений и автопропуска (без Android). Порог — ночной cutoff, по умолчанию 05:00
 * (см. [DoseAttribution]).
 */
object MissedDoses {
	/** Первый момент порога строго после плана: 18:00 → 05:00 следующего дня, 04:00 → 05:00 того же дня. */
	fun cutoffAfter(plannedAt: LocalDateTime, cutoff: LocalTime): LocalDateTime = DoseAttribution.deadline(plannedAt, cutoff)

	/** Приём ещё можно отметить: наступил плановый момент и порог не прошёл. */
	fun isPending(plannedAt: LocalDateTime, now: LocalDateTime, cutoff: LocalTime): Boolean =
		!plannedAt.isAfter(now) && now.isBefore(cutoffAfter(plannedAt, cutoff))

	/**
	 * Плановые моменты графика за [from]..[to], у которых порог уже прошёл ([now] не раньше [cutoffAfter]) и отметки нет.
	 * [markedPlannedMillis] — плановые моменты (epoch millis), по которым отметка уже есть. Результат — epoch millis по [zone].
	 */
	fun overdueSlots(
		schedule: Schedule,
		from: LocalDate,
		to: LocalDate,
		now: LocalDateTime,
		cutoff: LocalTime,
		markedPlannedMillis: Set<Long>,
		zone: ZoneId,
	): List<Long> = ScheduleCalculator.plannedMoments(schedule, from, to)
		.filter { !now.isBefore(cutoffAfter(it, cutoff)) }
		.map { it.atZone(zone).toInstant().toEpochMilli() }
		.filter { it !in markedPlannedMillis }

	/** День, которому принадлежит отметка: время до порога относится к предыдущему дню. */
	fun logicalDay(takenAt: LocalDateTime, cutoff: LocalTime): LocalDate = DoseAttribution.plannedDay(takenAt, cutoff)
}
