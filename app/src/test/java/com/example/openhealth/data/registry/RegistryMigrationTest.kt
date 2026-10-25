package com.example.openhealth.data.registry

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.example.openhealth.data.SchemaTestUtil
import kotlin.test.Test
import kotlin.test.assertEquals

/** Миграция 1→2 реестра профилей на настоящем SQLite. */
class RegistryMigrationTest {
	private val schemaName = "com.example.openhealth.data.registry.RegistryDatabase"

	@Test
	fun migrate1to2AddsAvatarAndLastOpenedAndKeepsProfiles() {
		val conn = BundledSQLiteDriver().open(":memory:")
		try {
			SchemaTestUtil.createSchema(conn, schemaName, 1)
			conn.execSQL("INSERT INTO profiles (id, name, storageMode, serverUrl, createdAt, updatedAt, deleted) VALUES ('p1', 'Мама', 'LOCAL', NULL, 10, 10, 0)")

			RegistryDatabase.MIGRATION_1_2.migrate(conn)

			conn.prepare("SELECT name, avatarPath, lastOpenedAt FROM profiles WHERE id = 'p1'").use { st ->
				assertEquals(true, st.step())
				assertEquals("Мама", st.getText(0))
				assertEquals(true, st.isNull(1))
				assertEquals(true, st.isNull(2))
			}

			val expected = BundledSQLiteDriver().open(":memory:")
			try {
				SchemaTestUtil.createSchema(expected, schemaName, 2)
				assertEquals(SchemaTestUtil.columns(expected, "profiles"), SchemaTestUtil.columns(conn, "profiles"))
			} finally {
				expected.close()
			}
		} finally {
			conn.close()
		}
	}
}
