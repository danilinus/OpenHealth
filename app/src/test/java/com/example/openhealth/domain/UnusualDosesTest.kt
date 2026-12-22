package com.example.openhealth.domain

import java.math.BigDecimal
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class UnusualDosesTest {
	private fun day(n: Int) = LocalDate.of(2026, 10, n)
	private fun dose(n: Int, amount: String, planned: String = "1", schedule: String = "s1") =
		SlotDose(day(n), schedule, BigDecimal(amount), BigDecimal(planned))

	@Test
	fun changedDayIsMarked() {
		val doses = (1..10).map { dose(it, if (it == 4) "2" else "1") }
		assertEquals(mapOf(day(4) to BigDecimal("2")), UnusualDoses.byDay(doses))
	}

	@Test
	fun sameAmountWrittenDifferentlyIsNotMarked() {
		assertTrue(UnusualDoses.byDay(listOf(dose(1, "1.0"), dose(2, "1"), dose(3, "1.00"))).isEmpty())
	}

	@Test
	fun changedScheduleDoesNotMarkThePast() {
		// В графике уже 3, но почти весь месяц принимали по 1
		val doses = (1..9).map { dose(it, "1", planned = "3") } + dose(10, "3", planned = "3")
		assertEquals(setOf(day(10)), UnusualDoses.byDay(doses).keys)
	}

	@Test
	fun tieGoesToSchedule() {
		assertEquals(setOf(day(1)), UnusualDoses.byDay(listOf(dose(1, "2"), dose(2, "1"))).keys)
	}

	@Test
	fun schedulesAreComparedSeparately() {
		val doses = (1..3).flatMap { listOf(dose(it, "1"), dose(it, "2", planned = "2", schedule = "s2")) }
		assertTrue(UnusualDoses.byDay(doses).isEmpty())
		assertTrue(UnusualDoses.byDay(emptyList()).isEmpty())
	}
}
