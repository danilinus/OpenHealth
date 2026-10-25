package com.example.openhealth.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ProfileTabsTest {
	@Test
	fun validateKeepsOrderAndDropsRepeats() {
		val tabs = listOf(ProfileTab.RECORDS, ProfileTab.TODAY, ProfileTab.RECORDS)
		assertEquals(listOf(ProfileTab.RECORDS, ProfileTab.TODAY), ProfileTabs.validate(tabs))
	}

	@Test
	fun atLeastTwoTabsAreRequired() {
		assertFailsWith<IllegalArgumentException> { ProfileTabs.validate(listOf(ProfileTab.TODAY)) }
		assertFailsWith<IllegalArgumentException> { ProfileTabs.validate(listOf(ProfileTab.TODAY, ProfileTab.TODAY)) }
	}

	@Test
	fun encodeDecodeRoundTrip() {
		val tabs = listOf(ProfileTab.SCHEDULES, ProfileTab.TODAY)
		assertEquals("SCHEDULES,TODAY", ProfileTabs.encode(tabs))
		assertEquals(tabs, ProfileTabs.decode(ProfileTabs.encode(tabs)))
	}

	@Test
	fun brokenStoredValueFallsBackToDefault() {
		assertEquals(ProfileTabs.DEFAULT, ProfileTabs.decode(null))
		assertEquals(ProfileTabs.DEFAULT, ProfileTabs.decode("TODAY"))
		assertEquals(ProfileTabs.DEFAULT, ProfileTabs.decode("TODAY,NOPE"))
		assertEquals(listOf(ProfileTab.TODAY, ProfileTab.RECORDS), ProfileTabs.decode("TODAY,NOPE,RECORDS"))
	}
}
