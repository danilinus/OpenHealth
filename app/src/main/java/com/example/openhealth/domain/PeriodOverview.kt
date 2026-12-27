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
 * Отметка дня в сводке препарата. NONE — по графику в этот день приёмов нет; TAKEN — всё принято; SKIPPED — пользователь
 * сам пропустил все приёмы дня (приёма точно не было); MISSED — ничего не принято и не пропущено нажатием, а срок прошёл
 * (был приём или нет — неизвестно); PARTIAL — принята часть; PENDING — день ещё идёт (или впереди), пропусков пока нет.
 */
enum class DayMark { NONE, TAKEN, PARTIAL, MISSED, SKIPPED, PENDING }

/** Сводка препарата за период: отметка на каждый день [days] (по порядку дат) и счётчики приёмов. */
data class MedicationOverview(
	val medicationId: String,
	val days: List<Pair<LocalDate, DayMark>>,
	val planned: Int,
	val taken: Int,
	val failed: Int,
	/** По дням: сколько запланировано и сколько выполнено (для числа в клетке календаря). */
	val counts: Map<LocalDate, DayCount> = emptyMap(),
)

/**
 * Сколько приёмов (измерений) запланировано на день, сколько из них выполнено и сколько сверх плана ([extra]: записи без
 * планового измерения и разовые приёмы).
 */
data class DayCount(val planned: Int, val done: Int, val extra: Int = 0) {
	/**
	 * Сколько раз сделано за день, если плана на несколько приёмов нет (тогда «выполнено/всего» не пишется): «×2» рядом с
	 * галочкой. 0 — число не нужно: приём один либо день расписан на несколько, и там «выполнено/всего».
	 */
	val repeats: Int get() = if (planned <= 1) (done + extra).takeIf { it > 1 } ?: 0 else 0

	/** Доля выполненного от плана, 0..1 — только для рисунка дня; без плана 0. */
	val share: Float get() = if (planned > 0) (done.toFloat() / planned).coerceIn(0f, 1f) else 0f
}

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
			val counts = LinkedHashMap<LocalDate, DayCount>()
			val days = dates.map { date ->
				val day = byDay[date].orEmpty()
				val t = day.count { it.status == DoseStatus.TAKEN }
				val f = day.count { isFailed(it, now, cutoff) }
				val s = day.count { it.status == DoseStatus.SKIPPED }
				taken += t
				failed += f
				counts[date] = DayCount(day.size, t)
				date to mark(day.size, t, f, s)
			}
			MedicationOverview(medicationId, days, planned = list.size, taken = taken, failed = failed, counts = counts)
		}
	}

	/**
	 * Сводка измерения [typeId] за [from]..[to]: плановые измерения по графикам [schedules] и записи [recordMoments]
	 * (моменты записей этого вида). Запись закрывает измерение дня по порядку; день без плана, но с записью — выполнен.
	 */
	fun measurement(
		typeId: String,
		schedules: List<MeasurementSchedule>,
		recordMoments: List<LocalDateTime>,
		from: LocalDate,
		to: LocalDate,
		now: LocalDateTime,
		cutoff: LocalTime,
	): MedicationOverview {
		val perDay = recordMoments.groupBy { it.toLocalDate() }
		var planned = 0
		var taken = 0
		var failed = 0
		val counts = LinkedHashMap<LocalDate, DayCount>()
		val days = generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }.map { date ->
			val records = perDay[date].orEmpty().size
			val slots = MeasurementPlan.slots(date, schedules, mapOf(typeId to records)).filter { it.typeId == typeId }
			val done = slots.count { it.done }
			// Пропущенное нажатием — несостоявшееся сразу, не дожидаясь срока
			val missed = slots.count { !it.done && (it.skipped || !now.isBefore(DoseAttribution.deadline(it.moment, cutoff))) }
			val skipped = slots.count { it.skipped }
			planned += slots.size
			taken += done
			failed += missed
			counts[date] = DayCount(slots.size, done, extra = maxOf(0, records - slots.size))
			date to when {
				slots.isEmpty() -> if (records > 0) DayMark.TAKEN else DayMark.NONE
				else -> mark(slots.size, done, missed, skipped)
			}
		}.toList()
		return MedicationOverview(typeId, days, planned = planned, taken = taken, failed = failed, counts = counts)
	}

	/**
	 * Добавляет к сводке препарата разовые приёмы вне графика [manual] (моменты отметок «выпил»): день без плана, но с таким
	 * приёмом, становится выполненным и входит в счётчики. Нет ни плана ([overview] = `null`), ни разовых приёмов в
	 * периоде [from]..[to] — `null`.
	 */
	fun withManual(overview: MedicationOverview?, medicationId: String, from: LocalDate, to: LocalDate, manual: List<LocalDateTime>): MedicationOverview? {
		val byDay = manual.filter { !it.toLocalDate().isBefore(from) && !it.toLocalDate().isAfter(to) }.groupBy { it.toLocalDate() }
		if (byDay.isEmpty()) return overview
		val base = overview ?: MedicationOverview(
			medicationId,
			generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }.map { it to DayMark.NONE }.toList(),
			planned = 0, taken = 0, failed = 0,
		)
		var extra = 0
		val counts = LinkedHashMap(base.counts)
		val days = base.days.map { (date, mark) ->
			val count = byDay[date]?.size ?: 0
			if (count > 0 && mark == DayMark.NONE) {
				extra += count
				counts[date] = DayCount(0, 0, extra = count)
				date to DayMark.TAKEN
			} else {
				date to mark
			}
		}
		return base.copy(days = days, planned = base.planned + extra, taken = base.taken + extra, counts = counts)
	}

	/**
	 * Серия: сколько последних дней подряд всё принято. Дни без плана серию не прерывают, ещё идущий день не считается;
	 * пропуск или частичный приём — обрывают.
	 */
	fun streak(days: List<Pair<LocalDate, DayMark>>): Int {
		var count = 0
		for ((_, mark) in days.asReversed()) {
			when (mark) {
				DayMark.TAKEN -> count++
				DayMark.NONE, DayMark.PENDING -> Unit
				DayMark.PARTIAL, DayMark.MISSED, DayMark.SKIPPED -> return count
			}
		}
		return count
	}

	/**
	 * Отметка дня по числу приёмов: всего [planned], принято [taken], не состоялось [failed] (в том числе [skipped] — пропущено
	 * самим пользователем), остальные ждут. Если пропущены нажатием все приёмы дня, это SKIPPED; если хоть про один ничего
	 * не известно, MISSED.
	 */
	fun mark(planned: Int, taken: Int, failed: Int, skipped: Int = 0): DayMark = when {
		planned == 0 -> DayMark.NONE
		taken == planned -> DayMark.TAKEN
		failed == planned -> if (skipped == planned) DayMark.SKIPPED else DayMark.MISSED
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
