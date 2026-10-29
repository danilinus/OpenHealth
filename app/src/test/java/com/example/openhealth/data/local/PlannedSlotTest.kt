package com.example.openhealth.data.local

import com.example.openhealth.domain.DoseEvent
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals

/** Слот приёма привязан к локальному времени: смена часового пояса не должна «терять» отметки. */
class PlannedSlotTest {
	private val moscow = ZoneId.of("Europe/Moscow")
	private val berlin = ZoneId.of("Europe/Berlin")
	private val slot = LocalDateTime.of(2026, 3, 10, 21, 0)

	@Test
	fun slotKeyIsTheSameInAnyZone() {
		val inMoscow = slot.atZone(moscow).toInstant().toEpochMilli()
		val inBerlin = slot.atZone(berlin).toInstant().toEpochMilli()
		assertEquals(millisToLocal(inMoscow, moscow), millisToLocal(inBerlin, berlin))
	}

	@Test
	fun eventSavedInOneZoneIsFoundInSlotOfAnotherZone() {
		val saved = DoseEvent(id = "d", medicationId = "m", scheduleId = "s", plannedAt = slot.atZone(moscow).toInstant().toEpochMilli(), takenAt = 1L)
		val entity = saved.toEntity(moscow)
		// телефон перевели в другой пояс: тот же слот графика (21:00) в новом поясе
		val read = entity.toDomain(berlin)
		assertEquals(slot.atZone(berlin).toInstant().toEpochMilli(), read.plannedAt)
	}

	@Test
	fun manualEventHasNoSlot() {
		val manual = DoseEvent(id = "d", medicationId = "m", takenAt = 5L).toEntity(moscow)
		assertEquals(null, manual.plannedLocal)
		assertEquals(null, manual.toDomain(berlin).plannedAt)
	}
}
