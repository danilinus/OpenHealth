package com.example.openhealth.data.health

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals

class MergeIntervalsTest {
	private fun at(h: Int, m: Int = 0) = Instant.parse("2026-01-01T00:00:00Z").plusSeconds(h * 3600L + m * 60L)

	@Test
	fun nestedAndRepeatedIntervalsCollapse() {
		val merged = mergeIntervals(
			listOf(at(2, 42) to at(10, 23), at(2, 42) to at(11, 34), at(15, 2) to at(15, 32), at(15, 2) to at(16, 0)),
		)
		assertEquals(listOf(at(2, 42) to at(11, 34), at(15, 2) to at(16, 0)), merged)
	}

	@Test
	fun overlappingChainMergesAndGapsStay() {
		val merged = mergeIntervals(listOf(at(5) to at(7), at(1) to at(3), at(2) to at(4)))
		assertEquals(listOf(at(1) to at(4), at(5) to at(7)), merged)
	}

	@Test
	fun emptyIntervalsAreDropped() {
		assertEquals(emptyList(), mergeIntervals(listOf(at(1) to at(1))))
	}
}
