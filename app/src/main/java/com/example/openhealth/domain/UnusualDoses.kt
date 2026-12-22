package com.example.openhealth.domain

import java.math.BigDecimal
import java.time.LocalDate

/** Доза приёма по графику: [dosage] — какой она была (или будет), [planned] — какая стоит в графике. */
data class SlotDose(val day: LocalDate, val scheduleId: String, val dosage: BigDecimal, val planned: BigDecimal)

/** Дни, в которые доза отличается от обычной: их выделяет календарь препарата. */
object UnusualDoses {
	/**
	 * День → отличающаяся доза (если таких приёмов несколько — наибольшая). Обычная доза графика — та, что встречается среди
	 * [doses] чаще всего, поэтому смена дозы в графике не помечает все прошлые дни; поровну — та, что стоит в графике.
	 */
	fun byDay(doses: List<SlotDose>): Map<LocalDate, BigDecimal> {
		val result = mutableMapOf<LocalDate, BigDecimal>()
		for (own in doses.groupBy { it.scheduleId }.values) {
			val counts = own.groupingBy { it.dosage.stripTrailingZeros() }.eachCount()
			val planned = own.first().planned.stripTrailingZeros()
			val most = counts.values.max()
			val usual = if (counts[planned] == most) planned else counts.entries.first { it.value == most }.key
			for (dose in own) {
				if (dose.dosage.compareTo(usual) != 0) result[dose.day] = result[dose.day]?.max(dose.dosage) ?: dose.dosage
			}
		}
		return result
	}
}
