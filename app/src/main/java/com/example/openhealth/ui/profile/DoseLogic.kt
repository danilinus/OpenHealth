package com.example.openhealth.ui.profile

import com.example.openhealth.domain.DoseEvent
import com.example.openhealth.domain.DoseStatus
import com.example.openhealth.domain.DoseUnitOptions
import com.example.openhealth.domain.Medication
import com.example.openhealth.domain.Schedule
import com.example.openhealth.domain.ScheduleCalculator
import com.example.openhealth.domain.StockCalculator
import java.math.BigDecimal
import com.example.openhealth.domain.DoseAttribution
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** Плановый приём на день: график, препарат и отметка, если она уже есть. */
data class PlannedDose(
	val schedule: Schedule,
	val medication: Medication,
	/** Плановый момент, epoch millis. */
	val plannedAt: Long,
	val event: DoseEvent?,
)

/**
 * Что показать на карточке приёма. UPCOMING — время ещё не наступило, DUE — пора принять, SNOOZED — отложен,
 * MISSED — порог ночи прошёл без отметки (или отмечен автоматически), TAKEN и SKIPPED — отмечены пользователем.
 */
enum class DoseState { UPCOMING, DUE, SNOOZED, TAKEN, SKIPPED, MISSED }

/** Чистая логика экрана «Сегодня» и остатков: без Compose и Room, покрыта юнит-тестами. */
object DoseLogic {
	/**
	 * Состояние приёма с отметкой [event] и плановым моментом [planned] на момент [now].
	 * Без итоговой отметки приём пропущен, только когда прошёл порог [cutoff] (см. [DoseAttribution.deadline]).
	 * Отложенный приём, срок отсрочки которого наступил, снова «пора принять».
	 */
	fun state(
		event: DoseEvent?,
		planned: LocalDateTime,
		now: LocalDateTime,
		cutoff: LocalTime,
		zone: ZoneId = ZoneId.systemDefault(),
	): DoseState = when (event?.status) {
		DoseStatus.TAKEN -> DoseState.TAKEN
		DoseStatus.SKIPPED -> DoseState.SKIPPED
		DoseStatus.MISSED -> DoseState.MISSED
		null, DoseStatus.PLANNED, DoseStatus.SNOOZED -> when {
			!now.isBefore(DoseAttribution.deadline(planned, cutoff)) -> DoseState.MISSED
			event?.status == DoseStatus.SNOOZED && event.snoozedUntil != null &&
				now.atZone(zone).toInstant().toEpochMilli() < event.snoozedUntil -> DoseState.SNOOZED
			planned.isAfter(now) -> DoseState.UPCOMING
			else -> DoseState.DUE
		}
	}

	/**
	 * Ключ объединения карточек в «Дневнике»: все наступившие (пора принять) — одна группа, потому что отмечаются они,
	 * скорее всего, разом; отложенные — по времени, на которое отложены; остальные — по плановому времени.
	 */
	fun groupKey(state: DoseState, plannedAt: Long, snoozedUntil: Long?): String = when (state) {
		DoseState.DUE -> "due"
		DoseState.SNOOZED -> "snz-${(snoozedUntil ?: plannedAt) / 60_000}"
		else -> "at-${plannedAt / 60_000}"
	}

	/** Приём ещё ждёт действия пользователя: его можно принять, пропустить или отложить. */
	fun isOpen(state: DoseState): Boolean = state == DoseState.UPCOMING || state == DoseState.DUE || state == DoseState.SNOOZED

	/** День, приёмы которого показываются как «сегодня»: до ночного порога — ещё вчерашний. */
	fun logicalDay(now: LocalDateTime, cutoff: LocalTime): LocalDate = DoseAttribution.plannedDay(now, cutoff)

	/**
	 * Плановые приёмы на [day] по графикам. Отметка сопоставляется по паре (график, плановый момент).
	 * Графики удалённых препаратов отбрасываются.
	 */
	fun plan(
		day: LocalDate,
		schedules: List<Schedule>,
		medications: Map<String, Medication>,
		events: List<DoseEvent>,
		zone: ZoneId,
	): List<PlannedDose> {
		val marks = events.filter { it.scheduleId != null && it.plannedAt != null }.associateBy { it.scheduleId to it.plannedAt }
		return schedules.flatMap { schedule ->
			val medication = medications[schedule.medicationId]?.takeUnless { it.deleted } ?: return@flatMap emptyList()
			ScheduleCalculator.plannedMoments(schedule, day, day).map { moment ->
				val at = moment.atZone(zone).toInstant().toEpochMilli()
				PlannedDose(schedule, medication, at, marks[schedule.id to at])
			}
		}.sortedBy { it.plannedAt }
	}

	/**
	 * Отметка планового приёма на [status]. [previous] — уже сохранённая отметка этого приёма, `null` — новая.
	 * Доза берётся из прежней отметки, а если её нет — из графика. Общая для экрана и уведомлений.
	 */
	fun plannedMark(
		previous: DoseEvent?,
		status: DoseStatus,
		medicationId: String,
		schedule: Schedule,
		plannedAt: Long,
		now: Long,
		newId: String,
	): DoseEvent =
		(previous ?: DoseEvent(id = newId, medicationId = medicationId, scheduleId = schedule.id, plannedAt = plannedAt, takenAt = now))
			.copy(status = status, takenAt = now, dosage = previous?.dosage ?: schedule.dosage, deleted = false)

	/**
	 * Отметка приёма [dose] для окна правки. Принятый — как есть; иначе (нет отметки, пропущен, отложен) — заготовка в
	 * статусе PLANNED с дозой графика и плановым временем (не позже [now]).
	 */
	fun slotDraft(dose: PlannedDose, now: Long, newId: String): DoseEvent {
		val event = dose.event
		if (event?.status == DoseStatus.TAKEN) return if (event.dosage == null) event.copy(dosage = dose.schedule.dosage) else event
		return (event ?: DoseEvent(id = newId, medicationId = dose.medication.id, scheduleId = dose.schedule.id, plannedAt = dose.plannedAt, takenAt = now))
			.copy(status = DoseStatus.PLANNED, takenAt = minOf(dose.plannedAt, now), dosage = event?.dosage ?: dose.schedule.dosage, snoozedUntil = null)
	}

	/**
	 * Остаток препарата при переходе отметки из [previous] в [next] (`null` — отметки нет).
	 * Сначала возвращается то, что списала прежняя отметка TAKEN, затем списывается новая. Остаток не уходит ниже нуля.
	 */
	fun stockAfter(medication: Medication, previous: DoseEvent?, next: DoseEvent?, schedules: Collection<Schedule> = emptyList()): Medication {
		var stock = medication.stockAmount
		if (previous != null && previous.status == DoseStatus.TAKEN && countsAgainstStock(medication, previous, schedules)) {
			previous.dosage?.let { stock = stock?.add(it) }
		}
		if (next != null && next.status == DoseStatus.TAKEN && countsAgainstStock(medication, next, schedules)) {
			next.dosage?.let { stock = StockCalculator.afterDose(stock, it) }
		}
		return medication.copy(stockAmount = stock)
	}

	/** Списывает ли отметка остаток: приём по графику с другой единицей дозы (например «применение») — нет. */
	private fun countsAgainstStock(medication: Medication, event: DoseEvent, schedules: Collection<Schedule>): Boolean {
		val schedule = event.scheduleId?.let { id -> schedules.firstOrNull { it.id == id } } ?: return true
		return DoseUnitOptions.countsAgainstStock(schedule.dosageUnit, medication.stockUnit)
	}

	/** Совпадают ли два остатка по значению (`compareTo`, а не `equals`: `1.0` и `1.00` — одно и то же). */
	fun sameAmount(a: BigDecimal?, b: BigDecimal?): Boolean =
		if (a == null || b == null) a == b else a.compareTo(b) == 0
}
