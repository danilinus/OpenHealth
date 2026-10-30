package com.example.openhealth.domain

import java.time.LocalDate
import java.time.LocalDateTime

/** Запланированное измерение на день: [done] — по нему уже есть запись, [skipped] — его решили пропустить. */
data class MeasurementSlot(
	val scheduleId: String,
	val typeId: String,
	val moment: LocalDateTime,
	val done: Boolean,
	val skipped: Boolean = false,
) {
	/** Измерение закрыто и больше не ждёт ни записи, ни напоминания. */
	val closed: Boolean get() = done || skipped
}

/** Плановые измерения дня по графикам измерений. Чистые функции без Android. */
object MeasurementPlan {
	/**
	 * Измерения на [day]. [recordCounts] — сколько записей каждого вида уже есть за день: n записей закрывают
	 * n первых по времени измерений этого вида (запись не привязана к конкретному времени графика). Пропущенные
	 * ([skipped], ключи [slotKey]) записей не требуют и в счёт записей не входят.
	 */
	fun slots(day: LocalDate, schedules: List<MeasurementSchedule>, recordCounts: Map<String, Int>, skipped: Set<String> = emptySet()): List<MeasurementSlot> {
		val planned = schedules.filter { !it.deleted }.flatMap { schedule ->
			ScheduleCalculator.plannedMoments(schedule.asSchedule(), day, day).map { schedule to it }
		}
		return planned.groupBy { it.first.typeId }.flatMap { (typeId, list) ->
			val done = recordCounts[typeId] ?: 0
			var left = done
			list.sortedBy { it.second }.map { (schedule, moment) ->
				if (slotKey(schedule.id, moment) in skipped) {
					MeasurementSlot(schedule.id, typeId, moment, done = false, skipped = true)
				} else {
					MeasurementSlot(schedule.id, typeId, moment, done = left > 0).also { left-- }
				}
			}
		}.sortedBy { it.moment }
	}

	/** Ключ пропущенного измерения: график и плановый момент (локальное время, как у слота). */
	fun slotKey(scheduleId: String, moment: LocalDateTime): String = "$scheduleId@$moment"

	/** Оставляет пропуски не старше [keepDays] дней: старые уже ни на что не влияют. */
	fun prune(skipped: Set<String>, today: LocalDate, keepDays: Long = 90): Set<String> = skipped.filter { key ->
		val moment = runCatching { LocalDateTime.parse(key.substringAfterLast('@')) }.getOrNull()
		moment != null && !moment.toLocalDate().isBefore(today.minusDays(keepDays))
	}.toSet()
}
