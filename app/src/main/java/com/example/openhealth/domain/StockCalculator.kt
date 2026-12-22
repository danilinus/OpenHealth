package com.example.openhealth.domain

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/** Остаток препарата: списание при приёме, прогноз «на сколько дней хватит», признак низкого остатка. */
object StockCalculator {
	/** Остаток после приёма дозы [dosage]; не уходит ниже нуля. `null` — остаток не ведётся. */
	fun afterDose(stock: BigDecimal?, dosage: BigDecimal): BigDecimal? {
		if (stock == null) return null
		val left = stock.subtract(dosage)
		return if (left.signum() < 0) BigDecimal.ZERO else left
	}

	/**
	 * Средний суточный расход графика: доза × приёмов в день × доля дней, в которые график действует.
	 * Для CYCLE доля — takeDays / (takeDays + pauseDays), для WEEKDAYS — число выбранных дней / 7.
	 */
	fun dailyUsage(schedule: Schedule): BigDecimal {
		if (schedule.deleted) return BigDecimal.ZERO
		if (schedule.periodType == PeriodType.ROTATION) {
			// Чередование: в среднем приёмов за день цикла
			val total = schedule.rotation.sumOf { it.distinct().size }
			return schedule.dosage.multiply(BigDecimal(total)).divide(BigDecimal(schedule.rotation.size), MathContext.DECIMAL64)
		}
		val perDay = schedule.dosage.multiply(BigDecimal(schedule.times.distinct().size))
		val (numerator, denominator) = when (schedule.periodType) {
			PeriodType.DAILY -> 1 to 1
			PeriodType.EVERY_N_DAYS -> 1 to schedule.periodN!!
			PeriodType.WEEKDAYS -> Integer.bitCount(schedule.weekdayMask!!) to 7
			PeriodType.CYCLE -> schedule.takeDays!! to (schedule.takeDays + schedule.pauseDays!!)
			PeriodType.ROTATION -> 1 to 1
		}
		return perDay.multiply(BigDecimal(numerator)).divide(BigDecimal(denominator), MathContext.DECIMAL64)
	}

	/**
	 * Суточный расход всех графиков препарата. Графики с дозой в другой единице ([stockUnit] — единица остатка),
	 * например «применение» при остатке в каплях, остаток не расходуют и не учитываются.
	 */
	fun dailyUsage(schedules: Collection<Schedule>, stockUnit: DoseUnit? = null): BigDecimal =
		schedules.filter { stockUnit == null || DoseUnitOptions.countsAgainstStock(it.dosageUnit, stockUnit) }
			.fold(BigDecimal.ZERO) { sum, schedule -> sum.add(dailyUsage(schedule)) }

	/**
	 * Полных дней, на которые хватит [stock] при суточном расходе [usage]. `null` — расхода нет, хватит «всегда».
	 */
	fun daysLeft(stock: BigDecimal, usage: BigDecimal): Int? {
		if (usage.signum() <= 0) return null
		if (stock.signum() <= 0) return 0
		return stock.divide(usage, 0, RoundingMode.FLOOR).min(BigDecimal(Int.MAX_VALUE)).toInt()
	}

	/**
	 * На сколько дней хватит [stock], если принимать по [schedules] с момента [now]: приёмы идут по реальному графику,
	 * а не по среднему расходу (при курсе «30 дней приём, 60 пауза» среднее занизило бы расход втрое). Считаются дни
	 * до первого приёма, на который остатка уже не хватает: с сегодняшнего, если сегодня ещё есть приём, иначе с
	 * завтрашнего (сегодняшние приёмы позади — при 25 таблетках по одной в день хватит на 25 дней, а не на 26).
	 * `null` — расхода нет или остатка хватает дольше [HORIZON_DAYS].
	 */
	fun daysLeft(stock: BigDecimal, schedules: Collection<Schedule>, stockUnit: DoseUnit?, now: java.time.LocalDateTime): Int? {
		val counted = schedules.filter { !it.deleted && (stockUnit == null || DoseUnitOptions.countsAgainstStock(it.dosageUnit, stockUnit)) }
		if (counted.isEmpty()) return null
		val today = now.toLocalDate()
		val moments = counted.flatMap { schedule ->
			ScheduleCalculator.plannedMoments(schedule, today, today.plusDays(HORIZON_DAYS)).filter { it.isAfter(now) }.map { it to schedule.dosage }
		}.sortedBy { it.first }
		var left = stock
		val firstDay = if (moments.firstOrNull()?.first?.toLocalDate() == today) today else today.plusDays(1)
		for ((moment, dosage) in moments) {
			if (left < dosage) return java.time.temporal.ChronoUnit.DAYS.between(firstDay, moment.toLocalDate()).toInt()
			left = left.subtract(dosage)
		}
		return null
	}

	/**
	 * Через сколько дней начнётся приём, если сейчас пауза (сегодня приёмов нет): 1 — завтра, 2 — послезавтра. `null` — сегодня
	 * приём есть или он больше не предвидится.
	 */
	fun daysUntilResume(schedules: Collection<Schedule>, stockUnit: DoseUnit?, now: java.time.LocalDateTime): Int? {
		val counted = schedules.filter { !it.deleted && (stockUnit == null || DoseUnitOptions.countsAgainstStock(it.dosageUnit, stockUnit)) }
		if (counted.isEmpty()) return null
		val today = now.toLocalDate()
		if (counted.any { ScheduleCalculator.occursOn(it, today) }) return null
		val next = counted.flatMap { ScheduleCalculator.plannedMoments(it, today.plusDays(1), today.plusDays(HORIZON_DAYS)) }.minOrNull() ?: return null
		return java.time.temporal.ChronoUnit.DAYS.between(today, next.toLocalDate()).toInt()
	}

	private const val HORIZON_DAYS = 400L

	/** Остаток после пополнения на [amount]: к нынешнему [stock] (не велся — от нуля). */
	fun afterRefill(stock: BigDecimal?, amount: BigDecimal): BigDecimal = (stock ?: BigDecimal.ZERO).add(amount)

	/** Пора уведомить о низком остатке: остаток не выше порога и пользователь включил уведомление. */
	fun needsLowStockNotice(medication: Medication, schedules: Collection<Schedule> = emptyList(), now: java.time.LocalDateTime = java.time.LocalDateTime.now()): Boolean =
		belowThreshold(medication) || daysRunningOut(medication, schedules, now) != null

	/** Остаток не выше порога по количеству. */
	fun belowThreshold(medication: Medication): Boolean {
		if (!medication.lowStockNotify || medication.deleted) return false
		val stock = medication.stockAmount ?: return false
		val threshold = medication.lowStockThreshold ?: return false
		return stock.compareTo(threshold) <= 0
	}

	/**
	 * Дней, на которые хватит остатка, если их не больше заданных в препарате ([Medication.lowStockDays]): пора докупить
	 * заранее, пока есть что принимать. `null` — уведомление по дням не нужно или времени ещё достаточно.
	 */
	fun daysRunningOut(medication: Medication, schedules: Collection<Schedule>, now: java.time.LocalDateTime): Int? {
		if (!medication.lowStockNotify || medication.deleted) return null
		val limit = medication.lowStockDays ?: return null
		val stock = medication.stockAmount ?: return null
		val left = daysLeft(stock, schedules, medication.stockUnit, now) ?: return null
		return left.takeIf { it <= limit }
	}
}
