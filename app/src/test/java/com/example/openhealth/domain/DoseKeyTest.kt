package com.example.openhealth.domain

import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class DoseKeyTest {
	private val utc = ZoneId.of("UTC")

	@Test
	fun sameSlotGetsSameIdOnEveryDevice() {
		val a = DoseKey("s1", "m1", 1_000_000_000_000L)
		val b = DoseKey("s1", "m1", 1_000_000_000_000L)
		assertEquals(a.eventId(utc), b.eventId(utc))
	}

	@Test
	fun differentSlotsGetDifferentIds() {
		val a = DoseKey("s1", "m1", 1_000_000_000_000L)
		assertNotEquals(a.eventId(utc), DoseKey("s2", "m1", 1_000_000_000_000L).eventId(utc))
		assertNotEquals(a.eventId(utc), DoseKey("s1", "m1", 1_000_000_000_000L + 60_000L).eventId(utc))
	}

	@Test
	fun slotIsLocalTimeSoTimeZoneOfTheDeviceDoesNotMatterForTheSameWallClock() {
		// 21:00 по местному времени в разных поясах — один и тот же слот графика
		val msk = ZoneId.of("Europe/Moscow")
		val at21Utc = DoseKey("s1", "m1", java.time.LocalDateTime.of(2026, 3, 1, 21, 0).atZone(utc).toInstant().toEpochMilli())
		val at21Msk = DoseKey("s1", "m1", java.time.LocalDateTime.of(2026, 3, 1, 21, 0).atZone(msk).toInstant().toEpochMilli())
		assertEquals(at21Utc.eventId(utc), at21Msk.eventId(msk))
	}
}
