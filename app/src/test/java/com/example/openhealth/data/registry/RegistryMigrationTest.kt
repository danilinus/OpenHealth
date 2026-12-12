package com.example.openhealth.data.registry

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.example.openhealth.data.SchemaTestUtil
import kotlin.test.Test
import kotlin.test.assertEquals

/** Миграции реестра профилей на настоящем SQLite. */
class RegistryMigrationTest {
	private val schemaName = "com.example.openhealth.data.registry.RegistryDatabase"

	@Test
	fun migrate5to6AddsBirthDateAndPregnancyAndKeepsProfiles() {
		val conn = BundledSQLiteDriver().open(":memory:")
		try {
			SchemaTestUtil.createSchema(conn, schemaName, 5)
			conn.execSQL("INSERT INTO profiles (id, name, storageMode, serverUrl, createdAt, updatedAt, deleted, avatarPath, lastOpenedAt, sex, colorMode, colorSeed, kind) VALUES ('p1', '[test] Мама', 'LOCAL', NULL, 10, 10, 0, NULL, NULL, 'FEMALE', 'APP', NULL, 'HUMAN')")

			RegistryDatabase.MIGRATION_5_6.migrate(conn)

			conn.prepare("SELECT name, sex, birthDate, pregnancyDue FROM profiles WHERE id = 'p1'").use { st ->
				assertEquals(true, st.step())
				assertEquals("[test] Мама", st.getText(0))
				assertEquals("FEMALE", st.getText(1))
				assertEquals(true, st.isNull(2))
				assertEquals(true, st.isNull(3))
			}
			val expected = BundledSQLiteDriver().open(":memory:")
			try {
				SchemaTestUtil.createSchema(expected, schemaName, 6)
				assertEquals(SchemaTestUtil.columns(expected, "profiles"), SchemaTestUtil.columns(conn, "profiles"))
			} finally {
				expected.close()
			}
		} finally {
			conn.close()
		}
	}

	@Test
	fun migrate3to4AddsColorModeAndSeedAndKeepsProfiles() {
		val conn = BundledSQLiteDriver().open(":memory:")
		try {
			SchemaTestUtil.createSchema(conn, schemaName, 3)
			conn.execSQL("INSERT INTO profiles (id, name, storageMode, serverUrl, createdAt, updatedAt, deleted, avatarPath, lastOpenedAt, sex) VALUES ('p1', 'Мама', 'LOCAL', NULL, 10, 10, 0, NULL, NULL, 'FEMALE')")

			RegistryDatabase.MIGRATION_3_4.migrate(conn)

			conn.prepare("SELECT name, sex, colorMode, colorSeed FROM profiles WHERE id = 'p1'").use { st ->
				assertEquals(true, st.step())
				assertEquals("Мама", st.getText(0))
				assertEquals("FEMALE", st.getText(1))
				assertEquals("APP", st.getText(2))
				assertEquals(true, st.isNull(3))
			}
			val expected = BundledSQLiteDriver().open(":memory:")
			try {
				SchemaTestUtil.createSchema(expected, schemaName, 4)
				assertEquals(SchemaTestUtil.columns(expected, "profiles"), SchemaTestUtil.columns(conn, "profiles"))
			} finally {
				expected.close()
			}
		} finally {
			conn.close()
		}
	}

	@Test
	fun migrate2to3AddsSexAndKeepsProfiles() {
		val conn = BundledSQLiteDriver().open(":memory:")
		try {
			SchemaTestUtil.createSchema(conn, schemaName, 2)
			conn.execSQL("INSERT INTO profiles (id, name, storageMode, serverUrl, createdAt, updatedAt, deleted, avatarPath, lastOpenedAt) VALUES ('p1', 'Мама', 'LOCAL', NULL, 10, 10, 0, NULL, NULL)")

			RegistryDatabase.MIGRATION_2_3.migrate(conn)

			conn.prepare("SELECT name, sex FROM profiles WHERE id = 'p1'").use { st ->
				assertEquals(true, st.step())
				assertEquals("Мама", st.getText(0))
				assertEquals("UNSPECIFIED", st.getText(1))
			}
			val expected = BundledSQLiteDriver().open(":memory:")
			try {
				SchemaTestUtil.createSchema(expected, schemaName, 3)
				assertEquals(SchemaTestUtil.columns(expected, "profiles"), SchemaTestUtil.columns(conn, "profiles"))
			} finally {
				expected.close()
			}
		} finally {
			conn.close()
		}
	}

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
