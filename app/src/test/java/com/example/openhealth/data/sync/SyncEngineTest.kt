package com.example.openhealth.data.sync

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Обмен на выдуманных документах: сервер в памяти повторяет правила настоящего (версия бухгалтерии, конфликты по baseRev). */
class SyncEngineTest {
	private class FakeServer : RemoteApi {
		var rev = 0L
		val docs = LinkedHashMap<String, RemoteDoc>()

		override suspend fun putProfile(profileId: String, name: String, sex: String?) = Unit

		override suspend fun sync(profileId: String, request: SyncRequest): SyncResponse {
			val accepted = ArrayList<RemoteAccepted>()
			val conflicts = ArrayList<RemoteAccepted>()
			for (p in request.push) {
				val key = "${p.type}|${p.id}"
				val stored = docs[key]?.rev ?: 0L
				if (stored != p.baseRev) {
					conflicts += RemoteAccepted(p.type, p.id, stored)
					continue
				}
				rev++
				docs[key] = RemoteDoc(p.type, p.id, rev, p.deleted, p.data)
				accepted += RemoteAccepted(p.type, p.id, rev)
			}
			val own = accepted.map { "${it.type}|${it.id}" }.toSet()
			val wanted = conflicts.map { "${it.type}|${it.id}" }.toSet()
			val changes = docs.values.filter { "${it.type}|${it.id}" !in own && (it.rev > request.since || "${it.type}|${it.id}" in wanted) }
			return SyncResponse(rev, accepted, conflicts, changes.sortedBy { it.rev })
		}
	}

	private class FakeLocal(initial: List<SyncDoc> = emptyList()) : LocalSide {
		val docs = initial.associateBy { it.key }.toMutableMap()
		override suspend fun docs(): List<SyncDoc> = docs.values.toList()
		override suspend fun apply(upserts: List<SyncDoc>, deletes: List<SyncDoc>) {
			upserts.forEach { docs[it.key] = it }
			deletes.forEach { docs.remove(it.key) }
		}
	}

	private fun doc(type: String, id: String, data: String) = SyncDoc(type, id, data)

	@Test
	fun localDocumentsGoToTheServerAndBackToAnotherDevice() = runTest {
		val server = FakeServer()
		val phone = FakeLocal(listOf(doc("medications", "m1", """{"name":"Тест-А"}"""), doc("records", "r1", """{"v":1}""")))
		val phoneState = SyncEngine(server, phone, "p").sync(SyncState())

		assertEquals(2, phoneState.pushed)
		assertEquals(setOf("medications|m1", "records|r1"), server.docs.keys)

		val tablet = FakeLocal()
		val tabletState = SyncEngine(server, tablet, "p").sync(SyncState())
		assertEquals(2, tabletState.pulled)
		assertEquals("""{"name":"Тест-А"}""", tablet.docs["medications|m1"]?.data)
	}

	@Test
	fun unchangedDocumentsAreNotSentAgain() = runTest {
		val server = FakeServer()
		val local = FakeLocal(listOf(doc("medications", "m1", "a")))
		val first = SyncEngine(server, local, "p").sync(SyncState())
		val second = SyncEngine(server, local, "p").sync(first.state)
		assertEquals(0, second.pushed)
		assertEquals(0, second.pulled)
	}

	@Test
	fun editAndDeleteAreSynchronised() = runTest {
		val server = FakeServer()
		val phone = FakeLocal(listOf(doc("records", "r1", "v1"), doc("records", "r2", "x")))
		val tablet = FakeLocal()
		var phoneState = SyncEngine(server, phone, "p").sync(SyncState()).state
		var tabletState = SyncEngine(server, tablet, "p").sync(SyncState()).state

		phone.docs["records|r1"] = doc("records", "r1", "v2")
		phone.docs.remove("records|r2")
		phoneState = SyncEngine(server, phone, "p").sync(phoneState).state
		tabletState = SyncEngine(server, tablet, "p").sync(tabletState).state

		assertEquals("v2", tablet.docs["records|r1"]?.data)
		assertNull(tablet.docs["records|r2"])
	}

	@Test
	fun conflictIsResolvedInFavourOfTheServer() = runTest {
		val server = FakeServer()
		val phone = FakeLocal(listOf(doc("records", "r1", "v1")))
		val tablet = FakeLocal()
		val phoneBase = SyncEngine(server, phone, "p").sync(SyncState()).state
		val tabletBase = SyncEngine(server, tablet, "p").sync(SyncState()).state

		// оба правят один документ до обмена: на сервер первым попадает планшет
		tablet.docs["records|r1"] = doc("records", "r1", "tablet")
		SyncEngine(server, tablet, "p").sync(tabletBase)
		phone.docs["records|r1"] = doc("records", "r1", "phone")
		val result = SyncEngine(server, phone, "p").sync(phoneBase)

		assertEquals(1, result.conflicts)
		assertEquals("tablet", phone.docs["records|r1"]?.data)
	}
}
