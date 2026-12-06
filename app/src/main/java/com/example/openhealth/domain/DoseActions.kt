package com.example.openhealth.domain

import java.math.BigDecimal

/** Ключ приёма по графику: одна запись на пару (график, плановый момент в epoch millis). */
data class DoseKey(val scheduleId: String, val medicationId: String, val plannedAt: Long) {
	/**
	 * Постоянный id отметки этого слота: один и тот же на всех устройствах. Если два устройства отметят один приём, на
	 * сервере это один документ (а не два дубля), и спор решается как обычный конфликт версий.
	 */
	fun eventId(zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): String =
		java.util.UUID.nameUUIDFromBytes("dose|$scheduleId|${java.time.Instant.ofEpochMilli(plannedAt).atZone(zone).toLocalDateTime()}".toByteArray()).toString()
}

/**
 * Переходы статусов приёма. Каждая функция принимает текущую запись ([existing], `null` если её нет) и возвращает
 * новую запись для сохранения. Время — epoch millis: [nowMillis] — момент действия, [takenAt] — фактическое время приёма
 * (может быть задним числом). Ночное правило по [takenAt] применяется отдельно (см. [DoseAttribution]).
 *
 * Правила:
 * - отложить можно ожидающий приём (нет записи, PLANNED, SNOOZED), отложенный до момента после now;
 * - «принял» и «пропустил» снимают SNOOZED и любой итоговый статус заменяют новым;
 * - снять отсрочку — вернуть PLANNED, плановое время снова главное.
 */
object DoseActions {
	fun snooze(existing: DoseEvent?, key: DoseKey, untilMillis: Long, nowMillis: Long, newId: String): DoseEvent {
		require(existing == null || existing.status == DoseStatus.PLANNED || existing.status == DoseStatus.SNOOZED) {
			"Приём уже отмечен, отложить нельзя"
		}
		require(untilMillis > nowMillis) { "Отложить можно только на момент в будущем" }
		return base(existing, key, newId, nowMillis).copy(status = DoseStatus.SNOOZED, snoozedUntil = untilMillis)
	}

	fun take(
		existing: DoseEvent?,
		key: DoseKey,
		takenAt: Long,
		dosage: BigDecimal?,
		note: String,
		nowMillis: Long,
		newId: String,
	): DoseEvent = base(existing, key, newId, nowMillis).copy(
		status = DoseStatus.TAKEN, takenAt = takenAt, dosage = dosage, note = note, snoozedUntil = null,
	)

	fun skip(existing: DoseEvent?, key: DoseKey, note: String, nowMillis: Long, newId: String): DoseEvent =
		base(existing, key, newId, nowMillis).copy(status = DoseStatus.SKIPPED, takenAt = nowMillis, note = note, snoozedUntil = null)

	/** Снимает отсрочку. Если приём не отложен, запись не меняется (или `null`, если её нет). */
	fun clearSnooze(existing: DoseEvent?, nowMillis: Long): DoseEvent? {
		if (existing == null || existing.status != DoseStatus.SNOOZED) return existing
		return existing.copy(status = DoseStatus.PLANNED, snoozedUntil = null, updatedAt = nowMillis)
	}

	/** Время, которое показываем для приёма: отложенное, если есть, иначе плановое. */
	fun displayAt(plannedAt: Long, snoozedUntil: Long?): Long = snoozedUntil ?: plannedAt

	/**
	 * Следующий момент напоминания о приёме: для ожидающего (нет статуса, PLANNED, SNOOZED) — [displayAt],
	 * то есть с учётом отсрочки. Для итогового (TAKEN, SKIPPED, MISSED) напоминаний нет — `null`.
	 */
	fun nextReminder(plannedAt: Long, status: DoseStatus?, snoozedUntil: Long?): Long? = when (status) {
		null, DoseStatus.PLANNED, DoseStatus.SNOOZED -> displayAt(plannedAt, if (status == DoseStatus.SNOOZED) snoozedUntil else null)
		DoseStatus.TAKEN, DoseStatus.SKIPPED, DoseStatus.MISSED -> null
	}

	/**
	 * Принятые приёмы, которых нет в плане [schedules]: ручные «выпил», приёмы по удалённым графикам и приёмы, чей плановый
	 * момент график больше не даёт (его время, период или даты изменили уже после приёма). Принятое не пропадает ни при
	 * удалении, ни при правке графика: оно остаётся в истории как приём без графика. [schedules] — живые графики
	 * (в том числе завершённые).
	 */
	fun unscheduledTaken(events: List<DoseEvent>, schedules: Collection<Schedule>, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): List<DoseEvent> {
		val byId = schedules.associateBy { it.id }
		val timesCache = HashMap<Pair<String, java.time.LocalDate>, Set<java.time.LocalTime>>()
		return events.filter { event ->
			if (event.status != DoseStatus.TAKEN || event.deleted) return@filter false
			val schedule = event.scheduleId?.let { byId[it] } ?: return@filter true
			val planned = event.plannedAt?.let { java.time.Instant.ofEpochMilli(it).atZone(zone).toLocalDateTime() } ?: return@filter true
			val times = timesCache.getOrPut(schedule.id to planned.toLocalDate()) { ScheduleCalculator.timesOn(schedule, planned.toLocalDate()).toSet() }
			planned.toLocalTime() !in times
		}
	}

	private fun base(existing: DoseEvent?, key: DoseKey, newId: String, nowMillis: Long): DoseEvent =
		existing?.copy(updatedAt = nowMillis) ?: DoseEvent(
			id = newId, medicationId = key.medicationId, scheduleId = key.scheduleId, plannedAt = key.plannedAt,
			takenAt = nowMillis, status = DoseStatus.PLANNED, createdAt = nowMillis, updatedAt = nowMillis,
		)
}
