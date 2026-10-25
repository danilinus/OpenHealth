package com.example.openhealth.domain

import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Плановый приём и его текущий статус: `null` — отметки ещё нет. */
data class PlannedDose(
	val scheduleId: String,
	val medicationId: String,
	val moment: LocalDateTime,
	val status: DoseStatus?,
)

/**
 * Отметка дня в сводке препарата. NONE — по графику в этот день приёмов нет; TAKEN — всё принято; MISSED — ничего
 * не принято, а срок прошёл; PARTIAL — принята часть; PENDING — день ещё идёт (или впереди), пропусков пока нет.
 */
enum class DayMark { NONE, TAKEN, PARTIAL, MISSED, PENDING }

/** Сводка препарата за период: отметка на каждый день [days] (по порядку дат) и счётчики приёмов. */
data class MedicationOverview(
	val medicationId: String,
	val days: List<Pair<LocalDate, DayMark>>,
	val planned: Int,
	val taken: Int,
	val failed: Int,
)

/** Точка числового ряда записи: момент (epoch millis) и значение. */
data class SeriesPoint(val at: Long, val value: BigDecimal)

/** Ряд одного числового поля вида записи. */
data class FieldSeries(val field: RecordField, val points: List<SeriesPoint>)

/**
 * Сводка за период: какие дни приёма выполнены у каждого препарата и как менялись числовые записи (вес, давление…).
 * Чистые функции без Android; время и порог ночи передаются явно.
 */
object PeriodOverview {
	/** Даты периода из [length] дней, который кончается [end] включительно. */
	fun range(end: LocalDate, length: Int): Pair<LocalDate, LocalDate> = end.minusDays(length - 1L) to end

	/**
	 * Отметки по дням [from]..[to] для каждого препарата из [doses]. Приём без итоговой отметки считается
	 * несостоявшимся, только когда прошёл его срок ([DoseAttribution.deadline] от [cutoff]) — до этого он «ждёт».
	 * Препараты — в порядке первого появления в [doses].
	 */
	fun medications(
		doses: List<PlannedDose>,
		from: LocalDate,
		to: LocalDate,
		now: LocalDateTime,
		cutoff: LocalTime,
	): List<MedicationOverview> {
		val inRange = doses.filter { !it.moment.toLocalDate().isBefore(from) && !it.moment.toLocalDate().isAfter(to) }
		val dates = generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }.toList()
		return inRange.groupBy { it.medicationId }.map { (medicationId, list) ->
			val byDay = list.groupBy { it.moment.toLocalDate() }
			var taken = 0
			var failed = 0
			val days = dates.map { date ->
				val day = byDay[date].orEmpty()
				val t = day.count { it.status == DoseStatus.TAKEN }
				val f = day.count { isFailed(it, now, cutoff) }
				taken += t
				failed += f
				date to mark(day.size, t, f)
			}
			MedicationOverview(medicationId, days, planned = list.size, taken = taken, failed = failed)
		}
	}

	/** Отметка дня по числу приёмов: всего [planned], принято [taken], не состоялось [failed], остальные ждут. */
	fun mark(planned: Int, taken: Int, failed: Int): DayMark = when {
		planned == 0 -> DayMark.NONE
		taken == planned -> DayMark.TAKEN
		failed == planned -> DayMark.MISSED
		failed == 0 -> DayMark.PENDING
		else -> DayMark.PARTIAL
	}

	private fun isFailed(dose: PlannedDose, now: LocalDateTime, cutoff: LocalTime): Boolean = when (dose.status) {
		DoseStatus.SKIPPED, DoseStatus.MISSED -> true
		DoseStatus.TAKEN -> false
		null, DoseStatus.PLANNED, DoseStatus.SNOOZED -> !now.isBefore(DoseAttribution.deadline(dose.moment, cutoff))
	}

	/**
	 * Числовые ряды вида [type] по записям [records]: по ряду на каждое поле NUMBER или SCALE, точки — по времени.
	 * Поля без единого значения не попадают. Нечисловые значения пропускаются.
	 */
	fun series(type: RecordType, records: List<RecordEntry>): List<FieldSeries> {
		val own = records.filter { it.typeId == type.id && !it.deleted }.sortedBy { it.recordedAt }
		return type.fields
			.filter { it.kind == FieldKind.NUMBER || it.kind == FieldKind.SCALE }
			.map { field ->
				FieldSeries(field, own.mapNotNull { r -> r.values[field.key]?.toBigDecimalOrNull()?.let { SeriesPoint(r.recordedAt, it) } })
			}
			.filter { it.points.isNotEmpty() }
	}
}
