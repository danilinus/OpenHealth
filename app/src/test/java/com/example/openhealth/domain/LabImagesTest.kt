package com.example.openhealth.domain

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LabImagesTest {
	private val panels = listOf(
		LabPanel("a", LocalDate.of(2026, 1, 1), "", laboratory = "Лаборатория «Пример»", imagePath = "/old.png"),
		LabPanel("b", LocalDate.of(2026, 5, 1), "", laboratory = "лаборатория пример", imagePath = "/new.png"),
		LabPanel("c", LocalDate.of(2026, 6, 1), "", laboratory = "Другая", imagePath = null),
	)

	@Test
	fun latestPanelOfSameLaboratory() {
		assertEquals("/new.png", LabImages.forLaboratory("  Лаборатория  Пример ", panels, emptyMap()))
		assertEquals("/old.png", LabImages.forLaboratory("Лаборатория Пример", panels, emptyMap()) { it != "/new.png" })
		assertNull(LabImages.forLaboratory("Другая", panels, emptyMap()))
		assertNull(LabImages.forLaboratory("", panels, emptyMap()))
	}

	@Test
	fun namesOfImageWinOverPanels() {
		val names = mapOf("/logo.png" to listOf("Пример", "Лаборатория Пример"))
		assertEquals("/logo.png", LabImages.forLaboratory("лаборатория пример", panels, names))
		assertEquals("/logo.png", LabImages.forLaboratory("Пример", panels, names))
		assertEquals(listOf("Пример", "Вторая"), LabImages.parseNames("Пример, пример;\nВторая, "))
	}
}
