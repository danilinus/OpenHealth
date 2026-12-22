package com.example.openhealth.domain

import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Курс по количеству приёмов: длится, пока не принято заданное количество; затем пауза. Данные выдуманные. */
class CourseByAmountTest {
	private val start = LocalDate.of(2026, 1, 1)

	private fun course(amount: Int = 30, pause: Int = 60, perDay: Int = 1) = Schedule(
		id = "s", medicationId = "m", dosage = BigDecimal.ONE,
		times = List(perDay) { LocalTime.of(9 + it, 0) },
		periodType = PeriodType.CYCLE, takeDays = amount / perDay, pauseDays = pause, takeAmount = BigDecimal(amount), startDate = start,
	)

	@Test
	fun withoutHistoryTheCourseFollowsThePlan() {
		val resolved = ScheduleCalculator.resolveCourse(course(), emptyMap(), start)
		assertTrue(ScheduleCalculator.occursOn(resolved, start.plusDays(29)))
		assertFalse(ScheduleCalculator.occursOn(resolved, start.plusDays(30)))
		assertFalse(ScheduleCalculator.occursOn(resolved, start.plusDays(89)))
		assertTrue(ScheduleCalculator.occursOn(resolved, start.plusDays(90)), "следующий курс после паузы в 60 дней")
	}

	@Test
	fun twoTabletsInOneDayShortenTheCourseByOneDay() {
		val taken = (0..28).associate { start.plusDays(it.toLong()) to if (it == 5) BigDecimal(2) else BigDecimal.ONE }
		val resolved = ScheduleCalculator.resolveCourse(course(), taken, start.plusDays(40))
		assertTrue(ScheduleCalculator.occursOn(resolved, start.plusDays(28)), "29-й день последний")
		assertFalse(ScheduleCalculator.occursOn(resolved, start.plusDays(29)))
		// Пауза считается от последнего дня приёма: следующий курс на день раньше планового
		assertTrue(ScheduleCalculator.occursOn(resolved, start.plusDays(89)))
		assertFalse(ScheduleCalculator.occursOn(resolved, start.plusDays(88)))
	}

	@Test
	fun skippedDayExtendsTheCourse() {
		val taken = (0..30).filter { it != 3 }.associate { start.plusDays(it.toLong()) to BigDecimal.ONE }
		val resolved = ScheduleCalculator.resolveCourse(course(), taken, start.plusDays(45))
		assertTrue(ScheduleCalculator.occursOn(resolved, start.plusDays(30)), "пропущенный день удлиняет курс")
		assertFalse(ScheduleCalculator.occursOn(resolved, start.plusDays(31)))
	}

	@Test
	fun scheduleWithoutAmountIsLeftAsIs() {
		val plain = course().copy(takeAmount = null)
		assertEquals(plain, ScheduleCalculator.resolveCourse(plain, emptyMap(), start))
	}

	@Test
	fun resumeIsReportedOnlyDuringPause() {
		val resolved = ScheduleCalculator.resolveCourse(course(), emptyMap(), start)
		val inPause = LocalDateTime.of(start.plusDays(88), LocalTime.NOON)
		assertEquals(2, StockCalculator.daysUntilResume(listOf(resolved), DoseUnit.TABLET, inPause))
		assertEquals(1, StockCalculator.daysUntilResume(listOf(resolved), DoseUnit.TABLET, inPause.plusDays(1)))
		assertNull(StockCalculator.daysUntilResume(listOf(resolved), DoseUnit.TABLET, LocalDateTime.of(start.plusDays(10), LocalTime.NOON)))
	}

	@Test
	fun emptyStockInPauseWarnsOnlyWhenTheNextCourseIsNear() {
		val resolved = ScheduleCalculator.resolveCourse(course(), emptyMap(), start)
		val medication = Medication(id = "m", name = "Тестовый", stockAmount = BigDecimal.ZERO, lowStockNotify = true, lowStockDays = 30)
		val far = LocalDateTime.of(start.plusDays(43), LocalTime.NOON) // до курса 47 дней
		// Приём через 47 дней: с завтрашнего до него 46
		assertEquals(46, StockCalculator.daysLeft(BigDecimal.ZERO, listOf(resolved), DoseUnit.TABLET, far))
		assertFalse(StockCalculator.needsLowStockNotice(medication, listOf(resolved), far), "курс через 47 дней, порог 30")
		val near = LocalDateTime.of(start.plusDays(70), LocalTime.NOON) // до курса 20 дней
		assertTrue(StockCalculator.needsLowStockNotice(medication, listOf(resolved), near), "курс через 20 дней, порог 30")
	}
}
