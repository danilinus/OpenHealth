package com.example.openhealth.data.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Base64
import com.example.openhealth.App
import com.example.openhealth.data.sync.SyncCodec
import com.example.openhealth.data.sync.SyncDoc
import com.example.openhealth.domain.Sex
import com.example.openhealth.ui.settings.AppIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate

/**
 * Итог восстановления: сколько профилей затронуто, сколько создано заново и сколько записей добавлено; [settings] —
 * применены ли настройки, [secretsOmitted] — ключ ИИ-сервиса или токен сервера придётся ввести заново.
 */
data class RestoreResult(val profiles: Int, val created: Int, val added: Int, val settings: Boolean, val secretsOmitted: Boolean)

/**
 * Резервные копии файлом. Копия — выбранные пользователем профили (по умолчанию все) целиком (документы те же, что уходят на сервер, плюс картинки), по желанию с
 * паролем. Восстановление только добавляет: профиль, которого нет на устройстве, создаётся заново, а в существующий
 * вносится только то, чего в нём нет, — свежие правки на устройстве не затираются старой копией. Настройки
 * ([SettingsBackup]) — исключение: если пользователь их восстанавливает, они заменяют текущие.
 *
 * Автокопия раз в сутки пишет файл без пароля в выбранную папку (хранит семь последних); запускается страховочным
 * будильником напоминаний.
 */
class BackupManager(private val app: App) {
	private val prefs = app.getSharedPreferences("backup", Context.MODE_PRIVATE)
	private val mutex = Mutex()

	/** Собирает копию профилей [only] (id); `null` — всех. [settings] — вместе с настройками приложения. */
	private suspend fun build(only: Set<String>? = null, settings: Boolean = true): BackupFile {
		val profiles = backupSelection(app.registry.profiles.first(), only) { it.id }.map { profile ->
			val docs = app.sync.exportDocs(profile.id).map { BackupDoc(it.type, it.id, it.data) }
			val images = app.sync.imageFiles(profile.id).mapValues { (_, file) -> Base64.encodeToString(file.readBytes(), Base64.NO_WRAP) }
			BackupProfile(profile.id, profile.name, profile.sex.name, docs, images)
		}
		return BackupFile(
			createdAt = System.currentTimeMillis(),
			profiles = profiles,
			settings = if (settings) collectSettings(profiles.map { it.id }) else null,
		)
	}

	/** Настройки приложения и подключения профилей [profileIds]: чужие профили в копию не попадают даже настройками. */
	private suspend fun collectSettings(profileIds: List<String>): SettingsBackup {
		val configs = app.sync.configs.value
		return SettingsBackup(
			app = app.settings.export(),
			icon = AppIcons.exportName(app),
			health = profileIds.mapNotNull { id -> app.healthConnect.exportSettings(id)?.let { id to it } }.toMap(),
			ai = app.ai.config.value,
			servers = profileIds.mapNotNull { id -> configs[id]?.let { id to ServerLink(it.url, it.token) } }.toMap(),
		)
	}

	/** Применяет настройки копии, кроме значка: его меняет экран в самом конце (смена закрывает приложение). Подключения — только к профилям, которые есть на устройстве; уже подключённый не трогаем. */
	private suspend fun applySettings(settings: SettingsBackup) {
		app.settings.restore(settings.app)
		app.ai.save(settings.mergedAi(app.ai.config.value))
		val present = app.registry.profiles.first().map { it.id }.toSet()
		settings.health.forEach { (id, link) -> if (id in present) app.healthConnect.restoreSettings(id, link) }
		settings.servers.forEach { (id, link) -> if (id in present) app.sync.restoreLink(id, link.url, link.token) }
	}

	/**
	 * Пишет копию профилей [profileIds] (`null` — всех) и, если [settings], настроек в [uri] (выбранный пользователем файл).
	 * Возвращает число профилей.
	 */
	suspend fun export(uri: Uri, password: String?, profileIds: Set<String>? = null, settings: Boolean = true): Int = mutex.withLock {
		withContext(Dispatchers.IO) {
			val file = build(profileIds, settings)
			if (file.profiles.isEmpty() && file.settings == null) throw BackupException("Не выбрано ни одного профиля")
			val bytes = BackupCodec.encode(file, password)
			app.contentResolver.openOutputStream(uri, "wt")?.use { it.write(bytes) } ?: throw BackupException("Не удалось открыть файл для записи")
			file.profiles.size
		}
	}

	/** Читает файл [uri]; `true`, если нужен пароль. */
	suspend fun needsPassword(uri: Uri): Boolean = withContext(Dispatchers.IO) { BackupCodec.isEncrypted(read(uri)) }

	private fun read(uri: Uri): ByteArray =
		app.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: throw BackupException("Не удалось открыть файл")

	/** Читает копию из [uri], ничего не меняя: по ней видно, что внутри, до восстановления. */
	suspend fun open(uri: Uri, password: String?): BackupFile = withContext(Dispatchers.IO) { BackupCodec.decode(read(uri), password) }

	/** Восстанавливает прочитанную копию; [withSettings] — вместе с настройками, если они в ней есть. См. описание класса. */
	suspend fun restore(file: BackupFile, withSettings: Boolean): RestoreResult = mutex.withLock {
		withContext(Dispatchers.IO) {
			val settings = file.settings.takeIf { withSettings }
			var created = 0
			var added = 0
			for (profile in file.profiles) {
				val existing = app.registry.profiles.first().any { it.id == profile.id }
				if (!existing) {
					app.registry.createAs(profile.id, profile.name, Sex.entries.firstOrNull { it.name == profile.sex } ?: Sex.UNSPECIFIED)
					created++
				}
				// Только недостающее: у существующего профиля свои, возможно более свежие, документы остаются
				val have = if (existing) app.sync.exportDocs(profile.id).map { it.key }.toSet() else emptySet()
				val missing = profile.docs.map { SyncDoc(it.type, it.id, it.data) }.filter { it.key !in have }
				profile.images.forEach { (key, data) -> app.sync.restoreImage(key, Base64.decode(data, Base64.NO_WRAP)) }
				// Настройки профиля заменяют текущие только вместе с настройками приложения; для нового профиля они и так в missing
				val replaced = if (settings == null) emptyList() else profile.docs
					.filter { it.type == SyncCodec.SETTINGS }.map { SyncDoc(it.type, it.id, it.data) }.filter { it.key in have }
				app.sync.importDocs(profile.id, missing + replaced)
				added += missing.size
			}
			settings?.let { applySettings(it) }
			RestoreResult(file.profiles.size, created, added, settings != null, settings?.secretsOmitted == true)
		}
	}

	// --- Автокопия ---

	/** Папка автокопии (дерево документов, выданное пользователем); `null` — не выбрана. */
	val autoFolder: Uri? get() = prefs.getString(KEY_FOLDER, null)?.let(Uri::parse)

	val autoEnabled: Boolean get() = prefs.getBoolean(KEY_AUTO, false) && autoFolder != null

	/** Момент последней автокопии (epoch millis); 0 — ещё не было. */
	val lastAuto: Long get() = prefs.getLong(KEY_LAST, 0L)

	/** Папка выбрана: разрешение на неё сохраняется до отключения, иначе система заберёт его после перезапуска. */
	fun setAutoFolder(uri: Uri) {
		app.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
		prefs.edit().putString(KEY_FOLDER, uri.toString()).putBoolean(KEY_AUTO, true).apply()
	}

	fun disableAuto() {
		prefs.edit().putBoolean(KEY_AUTO, false).apply()
	}

	/** Делает автокопию, если включена и с прошлой прошло больше суток. Сбой не опасен: попытка повторится при следующей сверке. */
	suspend fun runAutoIfDue() {
		val folder = autoFolder ?: return
		if (!autoEnabled || System.currentTimeMillis() - lastAuto < DAY_MILLIS) return
		try {
			mutex.withLock {
				withContext(Dispatchers.IO) {
					val bytes = BackupCodec.encode(build(), null)
					val tree = DocumentsContract.buildDocumentUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))
					val name = "openhealth-${LocalDate.now()}$EXTENSION"
					val target = DocumentsContract.createDocument(app.contentResolver, tree, "application/octet-stream", name)
						?: throw BackupException("Не удалось создать файл в папке")
					app.contentResolver.openOutputStream(target, "wt")?.use { it.write(bytes) }
					pruneOld(folder)
				}
			}
			prefs.edit().putLong(KEY_LAST, System.currentTimeMillis()).apply()
		} catch (e: Exception) {
			android.util.Log.w("Backup", "Автокопия не удалась", e)
		}
	}

	/** Оставляет в папке семь последних автокопий. */
	private fun pruneOld(folder: Uri) {
		val children = DocumentsContract.buildChildDocumentsUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))
		val files = mutableListOf<Pair<String, String>>()
		app.contentResolver.query(
			children, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null,
		)?.use { cursor ->
			while (cursor.moveToNext()) {
				val name = cursor.getString(1)
				if (name.startsWith("openhealth-") && name.endsWith(EXTENSION)) files += name to cursor.getString(0)
			}
		}
		files.sortedByDescending { it.first }.drop(KEEP).forEach { (_, id) ->
			runCatching { DocumentsContract.deleteDocument(app.contentResolver, DocumentsContract.buildDocumentUriUsingTree(folder, id)) }
		}
	}

	companion object {
		const val EXTENSION = ".ohbackup"
		private const val KEY_FOLDER = "folder"
		private const val KEY_AUTO = "auto"
		private const val KEY_LAST = "last_auto"
		private const val KEEP = 7
		private const val DAY_MILLIS = 24 * 60 * 60_000L
	}
}
