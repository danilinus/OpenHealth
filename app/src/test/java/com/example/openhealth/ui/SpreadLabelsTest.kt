package com.example.openhealth.ui

import com.example.openhealth.ui.labs.spreadLabels
import org.junit.Assert.assertEquals
import org.junit.Test

class SpreadLabelsTest {
	@Test
	fun farApartLabelsStayCentered() {
		assertEquals(listOf(5f, 95f), spreadLabels(listOf(10f, 100f), listOf(10f, 10f), 0f, 200f))
	}

	@Test
	fun closeLabelsArePushedApartInOrder() {
		// Узкая норма: границы и значение почти в одной точке
		val tops = spreadLabels(listOf(52f, 50f, 51f), listOf(10f, 10f, 10f), 0f, 200f)
		assertEquals(listOf(65f, 45f, 55f), tops)
	}

	@Test
	fun labelsAtBottomAreLiftedInside() {
		val tops = spreadLabels(listOf(98f, 99f), listOf(10f, 10f), 0f, 100f)
		assertEquals(listOf(80f, 90f), tops)
	}
}
