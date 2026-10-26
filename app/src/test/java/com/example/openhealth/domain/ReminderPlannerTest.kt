package com.example.openhealth.domain

import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ReminderPlannerTest {
	private val zone: ZoneId = ZoneId.of("UTC")

	// 2026-01-30 — пятница; часовой пояс UTC, чтобы миллисекунды были предсказуемы
	private fun millis(day: Int, hour: Int, minute: Int = 0): Long =
		LocalDateTime.of(2026, 1, 30, hour, minute).plusDays((day - 30).toLong()).atZone(zone).toInstant().toEpochMilli()

	private fun schedule(
		id: String = "s1",
		times: List<LocalTime> = listOf(LocalTime.of(8, 0), LocalTime.of(20, 0)),
		remindersEnabled: Boolean = true,
	) = Schedule(
		id = id, medicationId = "m1", dosage = BigDecimal("1"), times = times, periodType = PeriodType.DAILY,
		startDate = LocalDate.of(2026, 1, 30), remindersEnabled = remindersEnabled,
	)

	private fun alarm(scheduleId: String, atMillis: Long, profileId: String = "p1") = ReminderAlarm(profileId, scheduleId, atMillis)

	@Test
	fun freshScheduleGetsNextMomentAndNothingToCancel() {
		val now = millis(30, 9)
		val changes = ReminderPlanner.changes(emptyList(), listOf(ProfiledSchedule("p1", schedule())), now, zone)
		assertEquals(listOf(alarm("s1", millis(30, 20))), changes.toSet)
		assertTrue(changes.toCancel.isEmpty())
	}

	@Test
	fun changedTimeCancelsOldAlarmAndSetsNew() {
		val now = millis(30, 9)
		val old = alarm("s1", millis(30, 20))
		val moved = schedule(times = listOf(LocalTime.of(21, 0)))
		val changes = ReminderPlanner.changes(listOf(old), listOf(ProfiledSchedule("p1", moved)), now, zone)
		assertEquals(listOf(old), changes.toCancel)
		assertEquals(listOf(alarm("s1", millis(30, 21))), changes.toSet)
	}

	@Test
	fun unchangedFutureAlarmIsSetAgainWithoutCancel() {
		val now = millis(30, 9)
		val stored = alarm("s1", millis(30, 20))
		val changes = ReminderPlanner.changes(listOf(stored), listOf(ProfiledSchedule("p1", schedule())), now, zone)
		assertTrue(changes.toCancel.isEmpty())
		assertEquals(listOf(stored), changes.toSet)
	}

	@Test
	fun removedScheduleIsCancelled() {
		val stored = alarm("s1", millis(30, 20))
		val changes = ReminderPlanner.changes(listOf(stored), emptyList(), millis(30, 9), zone)
		assertEquals(listOf(stored), changes.toCancel)
		assertTrue(changes.toSet.isEmpty())
	}

	@Test
	fun disabledRemindersCancelAndSetNothing() {
		val stored = alarm("s1", millis(30, 20))
		val changes = ReminderPlanner.changes(
			listOf(stored), listOf(ProfiledSchedule("p1", schedule(remindersEnabled = false))), millis(30, 9), zone,
		)
		assertEquals(listOf(stored), changes.toCancel)
		assertTrue(changes.toSet.isEmpty())
	}

	@Test
	fun alarmInFlightIsLeftAlone() {
		// Момент 8:00 уже наступил, приёмник ещё не обработал его: перепланирование не должно его трогать
		val inFlight = alarm("s1", millis(30, 8))
		val now = millis(30, 8) + 5_000
		val changes = ReminderPlanner.changes(listOf(inFlight), listOf(ProfiledSchedule("p1", schedule())), now, zone)
		assertTrue(changes.toCancel.isEmpty())
		// следующий момент для графика ставит приёмник срабатывания, а не перепланирование
		assertTrue(changes.toSet.isEmpty())
	}

	@Test
	fun staleAlarmIsReplacedWithNextMoment() {
		// 8:00 прошло давно, а будильник так и висит в состоянии: его потеряла система (например, после force-stop)
		val stale = alarm("s1", millis(30, 8))
		val now = millis(30, 8) + ReminderPlanner.STALE_MILLIS + 1_000
		val changes = ReminderPlanner.changes(listOf(stale), listOf(ProfiledSchedule("p1", schedule())), now, zone)
		assertEquals(listOf(stale), changes.toCancel)
		assertEquals(listOf(alarm("s1", millis(30, 20))), changes.toSet)
	}

	@Test
	fun firedAlarmIsReplacedByNextMomentWithoutCancelling() {
		val fired = alarm("s1", millis(30, 8))
		val now = millis(30, 8) + 200
		val changes = ReminderPlanner.changes(listOf(fired), listOf(ProfiledSchedule("p1", schedule())), now, zone, fired = fired)
		assertTrue(changes.toCancel.isEmpty())
		assertEquals(listOf(alarm("s1", millis(30, 20))), changes.toSet)
	}

	@Test
	fun otherSchedulesAreNotTouchedByFiredAlarm() {
		val fired = alarm("s1", millis(30, 8))
		val other = alarm("s2", millis(30, 8))
		val now = millis(30, 8) + 200
		val wanted = listOf(ProfiledSchedule("p1", schedule("s1")), ProfiledSchedule("p1", schedule("s2")))
		val changes = ReminderPlanner.changes(listOf(fired, other), wanted, now, zone, fired = fired)
		assertTrue(changes.toCancel.none { it.scheduleId == "s2" })
		assertTrue(changes.toSet.none { it.scheduleId == "s2" })
	}

	@Test
	fun schedulesOfDifferentProfilesAreSeparate() {
		val now = millis(30, 9)
		val stored = alarm("s1", millis(30, 20), profileId = "p2")
		val changes = ReminderPlanner.changes(listOf(stored), listOf(ProfiledSchedule("p1", schedule())), now, zone)
		assertEquals(listOf(stored), changes.toCancel)
		assertEquals(listOf(alarm("s1", millis(30, 20), profileId = "p1")), changes.toSet)
	}

	@Test
	fun finishedScheduleGivesNoAlarm() {
		val ended = Schedule(
			id = "s1", medicationId = "m1", dosage = BigDecimal("1"), times = listOf(LocalTime.of(8, 0)),
			periodType = PeriodType.DAILY, startDate = LocalDate.of(2026, 1, 1), endDate = LocalDate.of(2026, 1, 10),
		)
		val changes = ReminderPlanner.changes(emptyList(), listOf(ProfiledSchedule("p1", ended)), millis(30, 9), zone)
		assertTrue(changes.toSet.isEmpty())
	}

	@Test
	fun keyRoundTrips() {
		val a = alarm("s1", millis(30, 8))
		assertEquals(a, ReminderAlarm.fromKey(a.key))
		assertEquals("p1|s1", a.scheduleKey)
	}

	@Test
	fun noticesOfRemovedOrSilencedSchedulesAreOrphaned() {
		val kept = alarm("s1", millis(30, 8))
		val removed = alarm("s2", millis(30, 8))
		val silenced = alarm("s3", millis(30, 8))
		val active = listOf(
			ProfiledSchedule("p1", schedule("s1")),
			ProfiledSchedule("p1", schedule("s3", remindersEnabled = false)),
		)
		assertEquals(listOf(removed, silenced), ReminderPlanner.orphanedNotices(listOf(kept, removed, silenced), active))
	}
}
