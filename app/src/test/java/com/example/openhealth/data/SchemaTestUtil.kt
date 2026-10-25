package com.example.openhealth.data

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File

/** Общие помощники для тестов миграций: создание схемы версии из app/schemas и сравнение колонок через PRAGMA. */
object SchemaTestUtil {
	/** Создаёт таблицы и индексы схемы [version] из `schemas/<schemaName>/<version>.json` (путь относительно модуля app). */
	fun createSchema(conn: SQLiteConnection, schemaName: String, version: Int) {
		val file = File("schemas/$schemaName/$version.json")
		val database = Json.parseToJsonElement(file.readText()).jsonObject["database"]!!.jsonObject
		for (entity in database["entities"]!!.jsonArray.map { it.jsonObject }) {
			val table = entity["tableName"]!!.jsonPrimitive.content
			conn.execSQL(entity["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", table))
			entity["indices"]?.jsonArray?.forEach {
				conn.execSQL(it.jsonObject["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", table))
			}
		}
	}

	/** Описание колонок таблицы: имя, тип, NOT NULL, значение по умолчанию, ключ. Порядок колонок не важен. */
	fun columns(conn: SQLiteConnection, table: String): List<String> {
		val out = ArrayList<String>()
		conn.prepare("PRAGMA table_info(`$table`)").use { st ->
			while (st.step()) {
				out += listOf(
					st.getText(1), st.getText(2), st.getLong(3).toString(),
					if (st.isNull(4)) "null" else st.getText(4), st.getLong(5).toString(),
				).joinToString("|")
			}
		}
		return out.sorted()
	}

	/** Индексы таблицы (созданные явно, без служебных по PRIMARY KEY): имя и колонки по порядку. */
	fun indexes(conn: SQLiteConnection, table: String): List<String> {
		val out = ArrayList<String>()
		conn.prepare("PRAGMA index_list(`$table`)").use { st ->
			while (st.step()) {
				if (st.getText(3) != "c") continue
				out += st.getText(1)
			}
		}
		return out.map { name ->
			val cols = ArrayList<String>()
			conn.prepare("PRAGMA index_info(`$name`)").use { st ->
				while (st.step()) cols += st.getText(2)
			}
			"$name(${cols.joinToString(",")})"
		}.sorted()
	}

	/** Имена таблиц пользовательской схемы, без служебных sqlite_*. */
	fun tables(conn: SQLiteConnection): List<String> {
		val out = ArrayList<String>()
		conn.prepare("SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%' AND name NOT LIKE 'room_%' ORDER BY name").use { st ->
			while (st.step()) out += st.getText(0)
		}
		return out
	}
}
