package com.example.openhealth.domain

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CycleTest {
	private fun days(vararg offsets: Int): Set<LocalDate> = offsets.map { LocalDate.of(2026, 1, 1).plusDays(it.toLong()) }.toSet()

	@Test
	fun noPeriodsMeansNoCycle() {
		assertNull(Cycle.info(emptySet(), LocalDate.of(2026, 3, 1)))
	}

	@Test
	fun consecutiveDaysFormOnePeriodAndSmallGapsAreBridged() {
		// дни 0-3, перерыв в 1 день, день 5 — одни месячные; день 30 — следующие
		val periods = Cycle.periods(days(0, 1, 2, 3, 5, 30, 31))
		assertEquals(2, periods.size)
		assertEquals(5, periods[0].size)
		assertEquals(LocalDate.of(2026, 1, 31), periods[1].first())
	}

	@Test
	fun cycleLengthIsAveragedFromStartsAndNextPeriodIsPredicted() {
		// начала на днях 0, 28, 58: циклы 28 и 30 → в среднем 29
		val flow = days(0, 1, 2, 28, 29, 30, 58, 59, 60)
		val today = LocalDate.of(2026, 1, 1).plusDays(62)
		val info = Cycle.info(flow, today)!!
		assertEquals(29, info.cycleLength)
		assertEquals(3, info.periodLength)
		assertEquals(5, info.day)
		assertEquals(LocalDate.of(2026, 1, 1).plusDays(58 + 29), info.nextStart)
		assertEquals(CyclePhase.FOLLICULAR, info.phase)
	}

	@Test
	fun phaseFollowsDayOfCycleAndDelayIsNegative() {
		val flow = days(0, 1, 2, 3, 4)
		val start = LocalDate.of(2026, 1, 1)
		assertEquals(CyclePhase.MENSTRUATION, Cycle.info(flow, start.plusDays(2))!!.phase)
		// овуляция около 14-го дня до конца цикла из 28: день 14, окно с 9-го
		assertEquals(CyclePhase.FERTILE, Cycle.info(flow, start.plusDays(11))!!.phase)
		assertEquals(CyclePhase.LUTEAL, Cycle.info(flow, start.plusDays(20))!!.phase)
		val late = Cycle.info(flow, start.plusDays(31))!!
		assertTrue(late.daysUntilNext < 0)
	}

	@Test
	fun futureFlowDaysAreIgnored() {
		assertNull(Cycle.info(days(10), LocalDate.of(2026, 1, 1)))
	}


	@Test
	fun dayOfCycleCountsFromLastStartAndNeverWraps() {
		val start = LocalDate.of(2026, 1, 1)
		val starts = Cycle.starts(days(0, 1, 28, 29))
		// внутри отмеченного цикла — счёт от его начала; после последнего начала цикл сам не начинается заново
		assertEquals(1, Cycle.dayOf(start, starts))
		assertEquals(28, Cycle.dayOf(start.plusDays(27), starts))
		assertEquals(1, Cycle.dayOf(start.plusDays(28), starts))
		assertEquals(3, Cycle.dayOf(start.plusDays(30), starts))
		assertEquals(29, Cycle.dayOf(start.plusDays(56), starts))
		assertEquals(60, Cycle.dayOf(start.plusDays(87), starts))
		assertNull(Cycle.dayOf(start.plusDays(88), starts))
		assertNull(Cycle.dayOf(start.minusDays(1), starts))
	}
}
