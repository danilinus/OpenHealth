package oh.server

import java.io.File
import java.nio.file.Files
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class BackupsTest {
	private fun withBackups(keep: Int = 3, block: (Store, Backups, File) -> Unit) {
		val dir = Files.createTempDirectory("fa-backups").toFile()
		val store = Store(File(dir, "openhealth.db").path)
		var clock = LocalDateTime.of(2026, 3, 1, 9, 0, 0)
		val backups = Backups(store, File(dir, "backups"), keep, now = { clock.also { clock = clock.plusSeconds(1) } }, nowMillis = { Long.MAX_VALUE / 2 })
		try { block(store, backups, dir) } finally { store.close(); dir.deleteRecursively() }
	}

	@Test
	fun makesSnapshotOnlyWhenDataChanged() = withBackups { store, backups, _ ->
		store.putProfile("a", ProfileMeta("Первая"))
		assertTrue(backups.run(force = true).made)
		// ничего не менялось — второй снимок не нужен, даже по кнопке
		val again = backups.run(force = true)
		assertFalse(again.made)
		assertTrue(again.unchanged)
		assertEquals(1, backups.list().size)
		store.putProfile("b", ProfileMeta("Вторая"))
		assertTrue(backups.run(force = true).made)
		assertEquals(2, backups.list().size)
	}

	@Test
	fun snapshotIsAWorkingDatabaseWithTheSameData() = withBackups { store, backups, _ ->
		store.putProfile("a", ProfileMeta("Первая", "📒"))
		val name = assertNotNull(backups.run(force = true).name)
		val copy = Store(File(backups.dir, name).path)
		try {
			assertEquals(listOf(ProfileInfo("a", "Первая", "📒", 0)), copy.profiles())
		} finally { copy.close() }
	}

	@Test
	fun keepsOnlyTheLatest() = withBackups(keep = 2) { store, backups, _ ->
		repeat(4) { i ->
			store.putProfile("l$i", ProfileMeta("Бухгалтерия $i"))
			assertTrue(backups.run(force = true).made)
		}
		val names = backups.list().map { it.name }
		assertEquals(2, names.size)
		// остались два последних по времени
		assertEquals(names.sortedDescending(), names)
	}

	@Test
	fun intervalSkipsAutomaticRunButNotTheButton() {
		val dir = Files.createTempDirectory("fa-backups").toFile()
		val store = Store(File(dir, "openhealth.db").path)
		var millis = 1_000_000_000_000L
		val backups = Backups(store, File(dir, "backups"), 3, nowMillis = { millis })
		try {
			store.putProfile("a", ProfileMeta("A"))
			assertTrue(backups.run().made)
			store.putProfile("b", ProfileMeta("B"))
			// файл только что создан (по часам файловой системы), а «сейчас» — вымышленное: ставим его впритык к времени файла
			millis = backups.list().first().modified + 1_000
			assertFalse(backups.run().made)
			assertTrue(backups.run(force = true).made)
		} finally { store.close(); dir.deleteRecursively() }
	}

	@Test
	fun disabledWhenKeepIsZero() = withBackups(keep = 0) { store, backups, _ ->
		store.putProfile("a", ProfileMeta("A"))
		assertFalse(backups.enabled)
		assertFalse(backups.run(force = true).made)
		assertTrue(backups.list().isEmpty())
	}
}
