package oh.server

import kotlinx.serialization.Serializable
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

@Serializable
data class BackupFile(val name: String, val size: Long, val modified: Long)

@Serializable
data class BackupsInfo(val enabled: Boolean, val keep: Int, val items: List<BackupFile>)

/** [made] — создан новый снимок [name]; иначе [unchanged] (данные не менялись) или копия не нужна по времени. */
@Serializable
data class BackupRun(val made: Boolean, val name: String? = null, val unchanged: Boolean = false)

/**
 * Автоматические копии базы сервера: целый файл SQLite (`VACUUM INTO` — согласованный снимок без остановки сервера) в папке [dir].
 * Новый снимок делается не чаще раза в [IntervalMs] и только если данные изменились с прошлого; хранятся [keep] последних.
 * Вернуть данные: остановить сервер и заменить `openhealth.db` выбранным снимком (docs/SYNC.md).
 */
class Backups(
	private val store: Store,
	val dir: File,
	val keep: Int = DEFAULT_KEEP,
	private val now: () -> LocalDateTime = { LocalDateTime.now() },
	private val nowMillis: () -> Long = System::currentTimeMillis,
) {
	val enabled: Boolean get() = keep > 0
	private val marker = File(dir, ".last")

	@Synchronized
	fun list(): List<BackupFile> =
		dir.listFiles().orEmpty().filter { it.isFile && it.name.startsWith(PREFIX) && it.name.endsWith(SUFFIX) }
			.map { BackupFile(it.name, it.length(), it.lastModified()) }
			.sortedByDescending { it.name }

	fun info() = BackupsInfo(enabled, keep, list())

	/** Делает снимок, если он нужен: [force] обходит ограничение по времени, но не «данные не менялись». */
	@Synchronized
	fun run(force: Boolean = false): BackupRun {
		if (!enabled) return BackupRun(made = false)
		dir.mkdirs()
		val newest = list().firstOrNull()
		if (!force && newest != null && nowMillis() - newest.modified < IntervalMs) return BackupRun(made = false)
		val fingerprint = store.fingerprint()
		if (newest != null && marker.isFile && marker.readText() == fingerprint) return BackupRun(made = false, unchanged = true)
		val name = "$PREFIX${STAMP.format(now())}$SUFFIX"
		val tmp = File(dir, "$name.tmp")
		tmp.delete()
		store.snapshotTo(tmp)
		// сначала целиком во временный файл: оборванный снимок не должен выглядеть как копия
		Files.move(tmp.toPath(), File(dir, name).toPath(), StandardCopyOption.REPLACE_EXISTING)
		marker.writeText(fingerprint)
		list().drop(keep).forEach { File(dir, it.name).delete() }
		return BackupRun(made = true, name = name)
	}

	companion object {
		const val DEFAULT_KEEP = 7
		const val PREFIX = "openhealth-"
		const val SUFFIX = ".db"
		/** Не чаще раза в ~20 часов: с запасом на «раз в сутки» при проверке каждые несколько часов. */
		const val IntervalMs = 20L * 60 * 60 * 1000
		private val STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss")
	}
}

internal fun sha256(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

internal fun sha256(text: String) = MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
