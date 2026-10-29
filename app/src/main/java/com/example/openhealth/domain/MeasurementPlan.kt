package com.example.openhealth.domain

import java.time.LocalDate
import java.time.LocalDateTime

/** Запланированное измерение на день: [done] — по нему уже есть запись. */
data class MeasurementSlot(
	val scheduleId: String,
	val typeId: String,
	val moment: LocalDateTime,
	val done: Boolean,
)

/** Плановые измерения дня по графикам измерений. Чистые функции без Android. */
object MeasurementPlan {
	/**
	 * Измерения на [day]. [recordCounts] — сколько записей каждого вида уже есть за день: n записей закрывают
	 * n первых по времени измерений этого вида (запись не привязана к конкретному времени графика).
	 */
	fun slots(day: LocalDate, schedules: List<MeasurementSchedule>, recordCounts: Map<String, Int>): List<MeasurementSlot> {
		val planned = schedules.filter { !it.deleted }.flatMap { schedule ->
			ScheduleCalculator.plannedMoments(schedule.asSchedule(), day, day).map { schedule to it }
		}
		return planned.groupBy { it.first.typeId }.flatMap { (typeId, list) ->
			val done = recordCounts[typeId] ?: 0
			list.sortedBy { it.second }.mapIndexed { index, (schedule, moment) -> MeasurementSlot(schedule.id, typeId, moment, done = index < done) }
		}.sortedBy { it.moment }
	}
}
