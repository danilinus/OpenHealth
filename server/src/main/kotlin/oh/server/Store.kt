package oh.server

import java.sql.Connection
import java.sql.DriverManager

/** Хранилище на SQLite: один файл, все бухгалтерии сервера. Доступ последовательный: нагрузка — один владелец. */
class Store(path: String) : AutoCloseable {
	private val conn: Connection = DriverManager.getConnection("jdbc:sqlite:$path").also { c ->
		c.createStatement().use { s ->
			s.execute("PRAGMA journal_mode=WAL")
			s.execute("PRAGMA synchronous=NORMAL")
			s.execute("CREATE TABLE IF NOT EXISTS profiles (id TEXT PRIMARY KEY, name TEXT NOT NULL, sex TEXT, rev INTEGER NOT NULL DEFAULT 0, deleted INTEGER NOT NULL DEFAULT 0)")
			s.execute(
				"CREATE TABLE IF NOT EXISTS docs (profile TEXT NOT NULL, type TEXT NOT NULL, id TEXT NOT NULL, rev INTEGER NOT NULL, " +
					"deleted INTEGER NOT NULL, data TEXT NOT NULL, PRIMARY KEY (profile, type, id))",
			)
			s.execute("CREATE INDEX IF NOT EXISTS docs_by_rev ON docs (profile, rev)")
				// файлы профилей (картинки): лежат в той же базе, поэтому попадают в её копии
				s.execute(
					"CREATE TABLE IF NOT EXISTS files (profile TEXT NOT NULL, name TEXT NOT NULL, mime TEXT NOT NULL, size INTEGER NOT NULL, " +
						"data BLOB NOT NULL, PRIMARY KEY (profile, name))",
				)
		}
	}

	@Synchronized
	fun profiles(): List<ProfileInfo> = conn.prepareStatement("SELECT id, name, sex, rev FROM profiles WHERE deleted = 0 ORDER BY name").use { st ->
		st.executeQuery().use { rs ->
			buildList { while (rs.next()) add(ProfileInfo(rs.getString(1), rs.getString(2), rs.getString(3), rs.getLong(4))) }
		}
	}

	@Synchronized
	fun putProfile(id: String, meta: ProfileMeta) {
		conn.prepareStatement(
			"INSERT INTO profiles (id, name, sex) VALUES (?, ?, ?) ON CONFLICT(id) DO UPDATE SET name = excluded.name, sex = excluded.sex, deleted = 0",
		).use { st ->
			st.setString(1, id); st.setString(2, meta.name); st.setString(3, meta.sex)
			st.executeUpdate()
		}
	}

	/** Бухгалтерию не стирают физически: она скрывается из списка, а данные остаются (снова `PUT` вернёт её). */
	@Synchronized
	fun deleteProfile(id: String): Boolean =
		conn.prepareStatement("UPDATE profiles SET deleted = 1 WHERE id = ? AND deleted = 0").use { st ->
			st.setString(1, id)
			st.executeUpdate() > 0
		}

	/** `null` — такой бухгалтерии нет. Принимает изменения клиента и отдаёт всё, что изменилось после [SyncRequest.since]. */
	@Synchronized
	fun sync(profile: String, request: SyncRequest): SyncResponse? {
		conn.autoCommit = false
		try {
			var rev = conn.prepareStatement("SELECT rev FROM profiles WHERE id = ? AND deleted = 0").use { st ->
				st.setString(1, profile)
				st.executeQuery().use { rs -> if (rs.next()) rs.getLong(1) else return null }
			}
			val accepted = ArrayList<Accepted>()
			val conflicts = ArrayList<Accepted>()
			val current = conn.prepareStatement("SELECT rev FROM docs WHERE profile = ? AND type = ? AND id = ?")
			val upsert = conn.prepareStatement(
				"INSERT INTO docs (profile, type, id, rev, deleted, data) VALUES (?, ?, ?, ?, ?, ?) " +
					"ON CONFLICT(profile, type, id) DO UPDATE SET rev = excluded.rev, deleted = excluded.deleted, data = excluded.data",
			)
			for (p in request.push) {
				current.setString(1, profile); current.setString(2, p.type); current.setString(3, p.id)
				val stored = current.executeQuery().use { rs -> if (rs.next()) rs.getLong(1) else 0L }
				if (stored != p.baseRev) {
					conflicts += Accepted(p.type, p.id, stored)
					continue
				}
				rev += 1
				upsert.setString(1, profile); upsert.setString(2, p.type); upsert.setString(3, p.id)
				upsert.setLong(4, rev); upsert.setInt(5, if (p.deleted) 1 else 0); upsert.setString(6, p.data)
				upsert.executeUpdate()
				accepted += Accepted(p.type, p.id, rev)
			}
			current.close(); upsert.close()
			if (accepted.isNotEmpty()) {
				conn.prepareStatement("UPDATE profiles SET rev = ? WHERE id = ?").use { st -> st.setLong(1, rev); st.setString(2, profile); st.executeUpdate() }
			}
			val own = accepted.map { it.type to it.id }.toSet()
			val wanted = conflicts.map { it.type to it.id }.toSet()
			val changes = ArrayList<Doc>()
			conn.prepareStatement("SELECT type, id, rev, deleted, data FROM docs WHERE profile = ? ORDER BY rev").use { st ->
				st.setString(1, profile)
				st.executeQuery().use { rs ->
					while (rs.next()) {
						val key = rs.getString(1) to rs.getString(2)
						val docRev = rs.getLong(3)
						if (key in own) continue
						if (docRev > request.since || key in wanted) changes += Doc(key.first, key.second, docRev, rs.getInt(4) != 0, rs.getString(5))
					}
				}
			}
			conn.commit()
			return SyncResponse(rev, accepted, conflicts, changes)
		} catch (e: Throwable) {
			conn.rollback()
			throw e
		} finally {
			conn.autoCommit = true
		}
	}

	/**
	 * Сохраняет файл профиля [profile]. Имя — SHA-256 содержимого (hex) с расширением: файл неизменяем, повторная загрузка
	 * того же содержимого ничего не меняет, а подмену по чужому имени сервер не примет. `null` — профиля нет, `false` — имя
	 * не совпало с содержимым.
	 */
	@Synchronized
	fun putFile(profile: String, name: String, mime: String, data: ByteArray): Boolean? {
		if (!profileExists(profile)) return null
		if (name.substringBefore('.') != sha256(data)) return false
		conn.prepareStatement("INSERT OR IGNORE INTO files (profile, name, mime, size, data) VALUES (?, ?, ?, ?, ?)").use { st ->
			st.setString(1, profile); st.setString(2, name); st.setString(3, mime); st.setLong(4, data.size.toLong()); st.setBytes(5, data)
			st.executeUpdate()
		}
		return true
	}

	/** Файл профиля: тип и содержимое; `null` — такого нет. */
	@Synchronized
	fun file(profile: String, name: String): Pair<String, ByteArray>? =
		conn.prepareStatement("SELECT mime, data FROM files WHERE profile = ? AND name = ?").use { st ->
			st.setString(1, profile); st.setString(2, name)
			st.executeQuery().use { rs -> if (rs.next()) rs.getString(1) to rs.getBytes(2) else null }
		}

	@Synchronized
	fun files(profile: String): List<FileInfo> =
		conn.prepareStatement("SELECT name, size FROM files WHERE profile = ? ORDER BY name").use { st ->
			st.setString(1, profile)
			st.executeQuery().use { rs -> buildList { while (rs.next()) add(FileInfo(rs.getString(1), rs.getLong(2))) } }
		}

	private fun profileExists(profile: String): Boolean =
		conn.prepareStatement("SELECT 1 FROM profiles WHERE id = ? AND deleted = 0").use { st ->
			st.setString(1, profile)
			st.executeQuery().use { it.next() }
		}

	/** Отпечаток содержимого: меняется при любой принятой правке (номера версий бухгалтерий), создании, переименовании и удалении. */
	@Synchronized
	fun fingerprint(): String = sha256(
		filesPart() + conn.prepareStatement("SELECT id, name, sex, rev, deleted FROM profiles ORDER BY id").use { st ->
			st.executeQuery().use { rs -> buildString { while (rs.next()) append(rs.getString(1)).append('|').append(rs.getString(2)).append('|').append(rs.getString(3)).append('|').append(rs.getLong(4)).append('|').append(rs.getInt(5)).append('\n') } }
		},
	)

	/** Сводка по файлам: новая картинка не меняет номер версии профиля, но копию базы сделать пора. */
	private fun filesPart(): String =
		conn.prepareStatement("SELECT profile, COUNT(*), COALESCE(SUM(size), 0) FROM files GROUP BY profile ORDER BY profile").use { st ->
			st.executeQuery().use { rs -> buildString { while (rs.next()) append("f|").append(rs.getString(1)).append('|').append(rs.getLong(2)).append('|').append(rs.getLong(3)).append('\n') } }
		}

	/** Целостный снимок всей базы в новый файл [target] (`VACUUM INTO`), не останавливая сервер. */
	@Synchronized
	fun snapshotTo(target: java.io.File) {
		require(!target.exists()) { "файл уже есть" }
		conn.createStatement().use { it.execute("VACUUM INTO '${target.path.replace("'", "''")}'") }
	}

	override fun close() = conn.close()
}
