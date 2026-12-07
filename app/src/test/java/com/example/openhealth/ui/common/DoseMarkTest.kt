package com.example.openhealth.ui.common

import com.example.openhealth.domain.DoseStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DoseMarkTest {
	@Test
	fun takenAndSkippedKeepTheirMark() {
		assertEquals(DoseMark.TAKEN, DoseMark.of(DoseStatus.TAKEN))
		assertEquals(DoseMark.SKIPPED, DoseMark.of(DoseStatus.SKIPPED))
	}

	@Test
	fun everythingElseIsUnknown() {
		assertEquals(DoseMark.UNKNOWN, DoseMark.of(null))
		assertEquals(DoseMark.UNKNOWN, DoseMark.of(DoseStatus.MISSED))
		assertEquals(DoseMark.UNKNOWN, DoseMark.of(DoseStatus.PLANNED))
		assertEquals(DoseMark.UNKNOWN, DoseMark.of(DoseStatus.SNOOZED))
	}

	@Test
	fun markMapsBackToEventStatus() {
		assertEquals(DoseStatus.TAKEN, DoseMark.TAKEN.status)
		assertEquals(DoseStatus.SKIPPED, DoseMark.SKIPPED.status)
		assertNull(DoseMark.UNKNOWN.status)
	}
}
