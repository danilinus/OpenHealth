package com.example.openhealth.domain

import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class DoseActionsTest {
	private val day = LocalDate.of(2026, 3, 10)
	private val plannedLocal = day.atTime(18, 0)
	private val planned = plannedLocal.toInstant(ZoneOffset.UTC).toEpochMilli()
	private val key = DoseKey(scheduleId = "s1", medicationId = "m1", plannedAt = planned)
	private fun millis(local: LocalDateTime) = local.toInstant(ZoneOffset.UTC).toEpochMilli()

	@Test
	fun snoozeMovesDisplayTimeAndKeepsReminderOnSnoozedMoment() {
		val now = millis(plannedLocal.plusMinutes(1))
		val until = millis(plannedLocal.plusMinutes(30))
		val snoozed = DoseActions.snooze(null, key, untilMillis = until, nowMillis = now, newId = "d1")

		assertEquals(DoseStatus.SNOOZED, snoozed.status)
		assertEquals(until, snoozed.snoozedUntil)
		assertEquals(until, DoseActions.displayAt(planned, snoozed.snoozedUntil))
		assertEquals(until, DoseActions.nextReminder(planned, snoozed.status, snoozed.snoozedUntil))
	}

	@Test
	fun snoozeIsRefusedForFinalStatusAndPastMoment() {
		val now = millis(plannedLocal)
		val taken = DoseActions.take(null, key, takenAt = now, dosage = null, note = "", nowMillis = now, newId = "d1")
		assertFailsWith<IllegalArgumentException> { DoseActions.snooze(taken, key, untilMillis = now + 60_000, nowMillis = now, newId = "d1") }
			.also { assertEquals("Приём уже отмечен, отложить нельзя", it.message) }
		assertFailsWith<IllegalArgumentException> { DoseActions.snooze(null, key, untilMillis = now, nowMillis = now, newId = "d1") }
	}

	@Test
	fun takingAfterSnoozeEndsSnoozeAndStopsReminders() {
		val now = millis(plannedLocal.plusMinutes(5))
		val snoozed = DoseActions.snooze(null, key, untilMillis = now + 600_000, nowMillis = now, newId = "d1")
		val taken = DoseActions.take(snoozed, key, takenAt = now, dosage = BigDecimal("2"), note = "с едой", nowMillis = now, newId = "x")

		assertEquals(DoseStatus.TAKEN, taken.status)
		assertNull(taken.snoozedUntil)
		assertEquals("d1", taken.id, "существующая запись обновляется, а не дублируется")
		assertEquals(BigDecimal("2"), taken.dosage)
		assertNull(DoseActions.nextReminder(planned, taken.status, taken.snoozedUntil))
	}

	@Test
	fun skipEndsSnooze() {
		val now = millis(plannedLocal.plusMinutes(5))
		val snoozed = DoseActions.snooze(null, key, untilMillis = now + 600_000, nowMillis = now, newId = "d1")
		val skipped = DoseActions.skip(snoozed, key, note = "", nowMillis = now, newId = "x")
		assertEquals(DoseStatus.SKIPPED, skipped.status)
		assertNull(skipped.snoozedUntil)
	}

	@Test
	fun clearSnoozeReturnsToPlannedAndIsNoOpWithoutSnooze() {
		val now = millis(plannedLocal)
		val snoozed = DoseActions.snooze(null, key, untilMillis = now + 60_000, nowMillis = now, newId = "d1")
		val cleared = DoseActions.clearSnooze(snoozed, nowMillis = now)
		assertEquals(DoseStatus.PLANNED, cleared?.status)
		assertNull(cleared?.snoozedUntil)
		assertEquals(planned, DoseActions.displayAt(planned, cleared?.snoozedUntil))

		assertNull(DoseActions.clearSnooze(null, now))
	}

	@Test
	fun ownTakenAtIsStoredNotNow() {
		// отметка задним числом: сейчас 12 марта, принял 10 марта в 18:30
		val now = millis(LocalDate.of(2026, 3, 12).atTime(9, 0))
		val takenAt = millis(plannedLocal.plusMinutes(30))
		val taken = DoseActions.take(null, key, takenAt = takenAt, dosage = null, note = "", nowMillis = now, newId = "d1")
		assertEquals(takenAt, taken.takenAt)
		assertEquals(now, taken.updatedAt)
	}

	@Test
	fun nightRuleUsesTakenAtNotNow() {
		// сейчас 05:05 следующего дня, отметка «10 минут назад» — 04:55: относится ещё к вчерашнему приёму
		val nowLocal = day.plusDays(1).atTime(5, 5)
		val takenLocal = nowLocal.minusMinutes(10)
		val planned = listOf(day.atTime(8, 0), day.atTime(18, 0))
		assertEquals(day.atTime(18, 0), DoseAttribution.plannedFor(takenLocal, planned))
		// а если бы использовали now, попали бы в утренний приём следующего дня
		assertEquals(day.plusDays(1).atTime(8, 0), DoseAttribution.plannedFor(nowLocal, listOf(day.plusDays(1).atTime(8, 0))))
	}

	@Test
	fun backdatedMarkGoesToItsOwnPlannedDose() {
		// сейчас 12 марта, принял вечером 10 марта: привязка к приёму 10 марта, а не к сегодняшнему дню
		val planned = listOf(day.atTime(8, 0), day.atTime(18, 0), LocalDate.of(2026, 3, 12).atTime(8, 0))
		assertEquals(day.atTime(18, 0), DoseAttribution.plannedFor(day.atTime(20, 0), planned))
	}

	@Test
	fun takenDoseIsNotOverdueAndSnoozedOneIs() {
		val deadlinePassed = day.plusDays(1).atTime(6, 0)
		val nowRef = deadlinePassed
		assertEquals(
			emptyList(),
			DoseAttribution.overdue(listOf(plannedLocal), { DoseStatus.TAKEN }, nowRef, LocalTime.of(5, 0)),
		)
		assertEquals(
			listOf(plannedLocal),
			DoseAttribution.overdue(listOf(plannedLocal), { DoseStatus.SNOOZED }, nowRef, LocalTime.of(5, 0)),
		)
	}

	private fun dailyAt(id: String, vararg hours: Int) = Schedule(
		id = id, medicationId = "m1", dosage = BigDecimal.ONE, times = hours.map { LocalTime.of(it, 0) }, periodType = PeriodType.DAILY, startDate = day.minusDays(5),
	)

	@Test
	fun takenDosesOfDeletedScheduleStayAsUnscheduled() {
		val events = listOf(
			DoseEvent(id = "live", medicationId = "m1", scheduleId = "s1", plannedAt = planned, takenAt = planned),
			DoseEvent(id = "gone", medicationId = "m1", scheduleId = "s2", plannedAt = planned, takenAt = planned),
			DoseEvent(id = "goneSkipped", medicationId = "m1", scheduleId = "s2", plannedAt = planned, takenAt = planned, status = DoseStatus.SKIPPED),
			DoseEvent(id = "manual", medicationId = "m1", takenAt = planned),
			DoseEvent(id = "removed", medicationId = "m1", takenAt = planned, deleted = true),
		)

		assertEquals(listOf("gone", "manual"), DoseActions.unscheduledTaken(events, listOf(dailyAt("s1", 18)), ZoneOffset.UTC).map { it.id })
	}

	@Test
	fun takenDoseStaysWhenScheduleTimeIsEditedAfterIt() {
		val events = listOf(DoseEvent(id = "was18", medicationId = "m1", scheduleId = "s1", plannedAt = planned, takenAt = planned))

		// Время приёма поменяли с 18:00 на 20:00 — принятое в 18:00 не должно пропасть
		assertEquals(listOf("was18"), DoseActions.unscheduledTaken(events, listOf(dailyAt("s1", 20)), ZoneOffset.UTC).map { it.id })
		// Время не менялось — это обычный плановый приём, отдельно показывать не нужно
		assertEquals(emptyList(), DoseActions.unscheduledTaken(events, listOf(dailyAt("s1", 18)), ZoneOffset.UTC).map { it.id })
	}
}
