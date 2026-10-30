package com.example.openhealth.ui.theme

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/** Схема из выбранного цвета строится тем же алгоритмом, что Monet: разные цвета и темы дают разные, но согласованные роли. */
class SeedSchemeTest {
	private val blue = 0xFF1E88E5.toInt()
	private val red = 0xFFE53935.toInt()

	@Test
	fun differentSeedsGiveDifferentPrimaries() {
		assertNotEquals(seedColorScheme(blue, dark = false).primary, seedColorScheme(red, dark = false).primary)
	}

	@Test
	fun darkAndLightSchemesDiffer() {
		val light = seedColorScheme(blue, dark = false)
		val dark = seedColorScheme(blue, dark = true)
		assertNotEquals(light.background, dark.background)
		assertNotEquals(light.primary, dark.primary)
	}

	@Test
	fun sameSeedIsDeterministic() {
		val a = seedColorScheme(blue, dark = true)
		val b = seedColorScheme(blue, dark = true)
		// ColorScheme сравнивается по состояниям, а не по цветам: сверяем сами цвета
		assertEquals(listOf(a.primary, a.surface, a.tertiaryContainer, a.outline), listOf(b.primary, b.surface, b.tertiaryContainer, b.outline))
	}

	@Test
	fun paletteHasDistinctColors() {
		assertEquals(ProfileSeedPalette.size, ProfileSeedPalette.toSet().size)
	}
}
