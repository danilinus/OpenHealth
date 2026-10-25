package com.example.openhealth.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ProfileTabsTest {
	@Test
	fun defaultOrderIsDeclarationOrderIncludingLabsAndSummary() {
		assertEquals(
			listOf(ProfileTab.TODAY, ProfileTab.MEDICATIONS, ProfileTab.SCHEDULES, ProfileTab.RECORDS, ProfileTab.LABS, ProfileTab.SUMMARY),
			ProfileTabs.DEFAULT,
		)
	}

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
	fun encodeDecodeRoundTripKeepsHiddenTabsHidden() {
		val tabs = listOf(ProfileTab.LABS, ProfileTab.TODAY)
		assertEquals("v2|LABS,TODAY", ProfileTabs.encode(tabs))
		assertEquals(tabs, ProfileTabs.decode(ProfileTabs.encode(tabs)))
	}

	@Test
	fun oldListReadsWithNewTabsAppendedAtEnd() {
		// старое сохранение: до появления анализов и сводки
		assertEquals(
			listOf(ProfileTab.RECORDS, ProfileTab.TODAY, ProfileTab.MEDICATIONS, ProfileTab.SCHEDULES, ProfileTab.LABS, ProfileTab.SUMMARY),
			ProfileTabs.decode("RECORDS,TODAY"),
		)
	}

	@Test
	fun oldListWithUnknownNamesStillReads() {
		assertEquals(
			listOf(ProfileTab.TODAY, ProfileTab.RECORDS, ProfileTab.MEDICATIONS, ProfileTab.SCHEDULES, ProfileTab.LABS, ProfileTab.SUMMARY),
			ProfileTabs.decode("TODAY,NOPE,RECORDS"),
		)
	}

	@Test
	fun newFormatDoesNotResurrectHiddenTabs() {
		assertEquals(listOf(ProfileTab.TODAY, ProfileTab.SUMMARY), ProfileTabs.decode("v2|TODAY,SUMMARY"))
	}

	@Test
	fun brokenOrEmptyValueFallsBackToDefault() {
		assertEquals(ProfileTabs.DEFAULT, ProfileTabs.decode(null))
		assertEquals(ProfileTabs.DEFAULT, ProfileTabs.decode(""))
		assertEquals(ProfileTabs.DEFAULT, ProfileTabs.decode("TODAY"))
		assertEquals(ProfileTabs.DEFAULT, ProfileTabs.decode("TODAY,NOPE"))
		assertEquals(ProfileTabs.DEFAULT, ProfileTabs.decode("v2|NOPE"))
	}
}
