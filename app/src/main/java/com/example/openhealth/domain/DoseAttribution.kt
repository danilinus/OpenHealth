package com.example.openhealth.domain

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Ночные приёмы. Отметка раньше порога [threshold] (по умолчанию 05:00) относится к плановому приёму предыдущего дня:
 * лекарство по графику в 18:00, принято в 02:00 — засчитывается на 18:00 вчера, а дата отметки остаётся новой.
 * Если до порога приём не отмечен, он становится пропущенным (см. [overdue]).
 */
object DoseAttribution {
	val DEFAULT_THRESHOLD: LocalTime = LocalTime.of(5, 0)

	/** День, которому принадлежит отметка в [takenAt]: до порога — предыдущий. Ровно в порог — уже новый день. */
	fun plannedDay(takenAt: LocalDateTime, threshold: LocalTime = DEFAULT_THRESHOLD): LocalDate =
		if (takenAt.toLocalTime().isBefore(threshold)) takenAt.toLocalDate().minusDays(1) else takenAt.toLocalDate()

	/**
	 * Плановый приём, на который засчитывается отметка [takenAt]: из приёмов нужного дня (см. [plannedDay])
	 * берётся ближайший по времени. `null`, если в этот день приёмов нет.
	 */
	fun plannedFor(takenAt: LocalDateTime, planned: List<LocalDateTime>, threshold: LocalTime = DEFAULT_THRESHOLD): LocalDateTime? {
		val day = plannedDay(takenAt, threshold)
		return planned
			.filter { it.toLocalDate() == day }
			.minByOrNull { Duration.between(it, takenAt).abs() }
	}

	/**
	 * Срок, после которого непринятый приём помечается пропущенным: порог следующего дня, если приём не раньше порога,
	 * иначе порог того же дня. Ровно в срок приём уже просрочен.
	 */
	fun deadline(planned: LocalDateTime, threshold: LocalTime = DEFAULT_THRESHOLD): LocalDateTime =
		if (planned.toLocalTime().isBefore(threshold)) planned.toLocalDate().atTime(threshold)
		else planned.toLocalDate().plusDays(1).atTime(threshold)

	/**
	 * Приёмы, которые пора пометить пропущенными: срок прошёл ([now] не раньше [deadline]), а отметки нет
	 * или она ещё PLANNED. [statusOf] возвращает статус приёма или `null`, если записи нет.
	 */
	fun overdue(
		planned: List<LocalDateTime>,
		statusOf: (LocalDateTime) -> DoseStatus?,
		now: LocalDateTime,
		threshold: LocalTime = DEFAULT_THRESHOLD,
	): List<LocalDateTime> = planned.filter { moment ->
		val status = statusOf(moment)
		(status == null || status == DoseStatus.PLANNED || status == DoseStatus.SNOOZED) && !now.isBefore(deadline(moment, threshold))
	}
}
