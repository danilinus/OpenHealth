package com.example.openhealth.data.sync

import com.example.openhealth.R
import android.content.Context
import com.example.openhealth.app
import com.example.openhealth.data.registry.ProfileRegistry
import com.example.openhealth.domain.ProfileTabs
import com.example.openhealth.domain.Sex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.time.LocalDate

/** Подключение профиля к серверу и состояние обмена (токен лежит только в закрытой папке приложения, в бэкап Android не попадает). */
@Serializable
data class SyncConfig(val url: String, val token: String, val state: SyncState = SyncState())

data class SyncStatus(val running: Boolean = false, val lastOk: Long? = null, val error: String? = null)

/**
 * Синхронизация профилей с сервером (docs/SYNC.md): подключение, обмен «сейчас», а для подключённых — фоновый обмен
 * через пару секунд после любого локального изменения и раз в две минуты (получение чужих правок), пока приложение живо.
 * Локальная база остаётся главной: без сети всё работает, обмен догоняет позже.
 */
@OptIn(FlowPreview::class)
class SyncManager(private val context: Context, private val registry: ProfileRegistry) {
	private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
	private val dir = File(context.filesDir, "sync").also { it.mkdirs() }
	private val locks = HashMap<String, Mutex>()
	private val images = ImageSync(context)

	/** Какие файлы уже лежат на сервере у профиля: чтобы не загружать одно и то же при каждом обмене. */
	private val serverFiles = HashMap<String, MutableSet<String>>()
	private val jobs = HashMap<String, Job>()

	private val _configs = MutableStateFlow(load())
	val configs: StateFlow<Map<String, SyncConfig>> = _configs

	private val _status = MutableStateFlow<Map<String, SyncStatus>>(emptyMap())
	val status: StateFlow<Map<String, SyncStatus>> = _status

	private fun load(): Map<String, SyncConfig> = dir.listFiles { f -> f.extension == "json" }.orEmpty().mapNotNull { f ->
		runCatching { f.nameWithoutExtension to json.decodeFromString(SyncConfig.serializer(), f.readText()) }.getOrNull()
	}.toMap()

	@Synchronized
	private fun save(id: String, config: SyncConfig?) {
		val file = File(dir, "$id.json")
		if (config == null) file.delete() else file.writeText(json.encodeToString(SyncConfig.serializer(), config))
		_configs.update { if (config == null) it - id else it + (id to config) }
	}

	@Synchronized
	private fun lock(id: String) = locks.getOrPut(id) { Mutex() }

	/** Запускает наблюдение за подключёнными профилями: вызвать один раз при старте приложения. */
	fun start(scope: CoroutineScope) {
		scope.launch {
			_configs.collect { configs ->
				synchronized(jobs) {
					jobs.keys.filter { it !in configs }.forEach { jobs.remove(it)?.cancel() }
					configs.keys.filter { it !in jobs }.forEach { id -> jobs[id] = scope.launch { watch(id) } }
				}
			}
		}
	}

	private suspend fun watch(id: String) {
		val repo = registry.repository(id)
		val changes: Flow<Unit> = merge(
			repo.observeLastChange().map { },
			registry.profile(id).map { },
			flow { while (true) { emit(Unit); delay(POLL_MS) } },
		)
		changes.debounce(DEBOUNCE_MS).collect { syncNow(id) }
	}

	/** Проверяет адрес и токен и возвращает профили сервера. */
	suspend fun remoteProfiles(url: String, token: String): List<RemoteProfile> {
		val remote = HttpRemote(url, token.trim())
		remote.ping()
		return remote.profiles()
	}

	/** Подключает локальный профиль: создаёт его на сервере (или находит с тем же id) и сразу обменивается. */
	suspend fun link(profileId: String, url: String, token: String) {
		val normalized = HttpRemote.normalizeUrl(url)
		val remote = HttpRemote(normalized, token.trim())
		remote.ping()
		val profile = registry.profile(profileId).first() ?: throw SyncException(R.string.sync_error_profile_missing)
		remote.putProfile(profileId, profile.name, profile.sex.name)
		save(profileId, SyncConfig(normalized, token.trim()))
		syncNow(profileId)
	}

	/** Создаёт на устройстве профиль, существующий на сервере, и подтягивает его данные. Возвращает id. */
	suspend fun attach(remote: RemoteProfile, url: String, token: String): String {
		val sex = Sex.entries.firstOrNull { it.name == remote.sex } ?: Sex.UNSPECIFIED
		val id = registry.createAs(remote.id, remote.name, sex)
		save(id, SyncConfig(HttpRemote.normalizeUrl(url), token.trim()))
		syncNow(id)
		return id
	}

	/** Возвращает подключение из резервной копии: обмен начинается заново и идёт сам, как только есть сеть. Подключённый профиль не меняется. */
	fun restoreLink(profileId: String, url: String, token: String) {
		if (profileId !in _configs.value) save(profileId, SyncConfig(url, token))
	}

	/** Отключает профиль от сервера; данные остаются и на устройстве, и на сервере. */
	fun unlink(profileId: String) {
		save(profileId, null)
		_status.update { it - profileId }
	}

	/** Все документы профиля в текущем виде: то же содержимое, что уходит на сервер. Нужно резервной копии. */
	suspend fun exportDocs(profileId: String): List<SyncDoc> = Local(profileId, null).docs()

	/** Вносит документы копии в профиль (без сервера): картинки должны быть уже на месте, см. [restoreImage]. [onApplied] — после каждого документа. */
	suspend fun importDocs(profileId: String, docs: List<SyncDoc>, onApplied: () -> Unit = {}) = Local(profileId, null, onApplied).apply(docs, emptyList())

	/** Картинки профиля (аватар и фото препаратов): ключ «папка/имя файла» → файл. Имя — отпечаток содержимого. */
	suspend fun imageFiles(profileId: String): Map<String, File> {
		val files = LinkedHashMap<String, File>()
		registry.profile(profileId).first()?.avatarPath?.let { path -> images.nameOf(path)?.let { files["avatars/$it"] = File(path) } }
		registry.repository(profileId).observeMedications().first().forEach { med ->
			med.imagePath?.let { path -> images.nameOf(path)?.let { files["medications/$it"] = File(path) } }
		}
		registry.repository(profileId).observeLabPanels().first().forEach { panel ->
			panel.imagePath?.let { path -> images.nameOf(path)?.let { files["labs/$it"] = File(path) } }
		}
		registry.repository(profileId).observeLabFiles().first().forEach { file ->
			file.path?.let { path -> images.nameOf(path)?.let { files["$LAB_FILES_FOLDER/$it"] = File(path) } }
		}
		return files
	}

	/** Кладёт картинку из копии на своё место: документ профиля или препарата найдёт её по имени. */
	fun restoreImage(key: String, bytes: ByteArray) {
		val folder = key.substringBefore('/')
		val name = key.substringAfter('/')
		if (folder !in setOf("avatars", "medications", "labs", LAB_FILES_FOLDER) || '/' in name || name.startsWith(".")) return
		images.fileFor(folder, name).takeIf { !it.isFile }?.writeBytes(bytes)
	}

	/** Один обмен с сервером; одновременно для профиля идёт не более одного. */
	suspend fun syncNow(profileId: String) {
		val config = _configs.value[profileId] ?: return
		lock(profileId).withLock {
			setStatus(profileId) { it.copy(running = true) }
			try {
				val remote = HttpRemote(config.url, config.token)
				val result = withContext(Dispatchers.Default) {
					// Картинки уходят раньше документов, которые на них ссылаются: другое устройство найдёт их на сервере
					uploadImages(profileId, remote)
					SyncEngine(remote, Local(profileId, remote), profileId).sync(_configs.value[profileId]?.state ?: config.state)
				}
				_configs.value[profileId]?.let { save(profileId, it.copy(state = result.state)) }
				setStatus(profileId) { SyncStatus(false, System.currentTimeMillis(), null) }
			} catch (e: SyncException) {
				setStatus(profileId) { it.copy(running = false, error = e.text(context)) }
			} catch (e: kotlinx.coroutines.CancellationException) {
				throw e
			} catch (e: Exception) {
				setStatus(profileId) { it.copy(running = false, error = context.getString(R.string.sync_error_other, e.message.orEmpty())) }
			}
		}
	}

	/**
	 * Загружает на сервер картинки профиля (аватар и фото препаратов), которых там ещё нет. Сервер без поддержки файлов или
	 * сбой сети картинки не останавливают: документы всё равно обменяются, а картинки уйдут при следующем обмене.
	 */
	private suspend fun uploadImages(profileId: String, remote: HttpRemote) {
		val files = HashMap<String, File>()
		registry.profile(profileId).first()?.avatarPath?.let { path -> images.nameOf(path)?.let { files[it] = File(path) } }
		registry.repository(profileId).observeMedications().first().forEach { med ->
			med.imagePath?.let { path -> images.nameOf(path)?.let { files[it] = File(path) } }
		}
		registry.repository(profileId).observeLabPanels().first().forEach { panel ->
			panel.imagePath?.let { path -> images.nameOf(path)?.let { files[it] = File(path) } }
		}
		// Файлы наборов больше предела сервера остаются только на устройстве (и в резервной копии)
		registry.repository(profileId).observeLabFiles().first().forEach { file ->
			file.path?.let(::File)?.takeIf { it.length() <= MAX_FILE_BYTES }?.let { f -> images.nameOf(f.path)?.let { files[it] = f } }
		}
		if (files.isEmpty()) return
		try {
			val onServer = serverFiles.getOrPut(profileId) { remote.fileNames(profileId).toMutableSet() }
			for ((name, file) in files) {
				if (name in onServer) continue
				if (remote.putFile(profileId, name, file.readBytes())) onServer += name
			}
		} catch (e: SyncException) {
			serverFiles.remove(profileId)
		}
	}

	/**
	 * Файл картинки для папки [folder] по имени [name] из документа: `null` в документе — картинки нет. Если такой файл уже
	 * есть на устройстве, берётся он, иначе скачивается с сервера; не удалось скачать — остаётся [current].
	 */
	private suspend fun resolveImage(remote: HttpRemote?, profileId: String, folder: String, name: String?, current: String?): String? {
		if (name == null) return null
		if (current != null && images.nameOf(current) == name) return current
		val target = images.fileFor(folder, name)
		if (target.isFile) return target.path
		return try {
			val bytes = remote?.getFile(profileId, name) ?: return current
			target.writeBytes(bytes)
			target.path
		} catch (e: SyncException) {
			current
		}
	}

	private fun setStatus(id: String, block: (SyncStatus) -> SyncStatus) = _status.update { it + (id to block(it[id] ?: SyncStatus())) }

	/** Локальная сторона обмена: база профиля и его запись в реестре. */
	private inner class Local(private val id: String, private val remote: HttpRemote?, private val onApplied: () -> Unit = {}) : LocalSide {
		private val repo get() = registry.repository(id)

		override suspend fun docs(): List<SyncDoc> {
			val profile = registry.profile(id).first() ?: throw SyncException(R.string.sync_error_profile_missing)
			val medications = repo.observeMedications().first()
			val labPanels = repo.observeLabPanels().first()
			val labFiles = repo.observeLabFiles().first()
			val snapshot = SyncCodec.Snapshot(
				avatar = images.nameOf(profile.avatarPath),
				medicationImages = medications.mapNotNull { med -> images.nameOf(med.imagePath)?.let { med.id to it } }.toMap(),
				labImages = labPanels.mapNotNull { panel -> images.nameOf(panel.imagePath)?.let { panel.id to it } }.toMap(),
				name = profile.name,
				sex = profile.sex,
				kind = profile.kind,
				colorMode = profile.colorMode,
				colorSeed = profile.colorSeed,
				birthDate = profile.birthDate,
				pregnancyDue = profile.pregnancyDue,
				settings = SyncCodec.Settings(
					nightThreshold = repo.observeNightThreshold().first(),
					visibleTabs = repo.observeVisibleTabs().first(),
					summaryPeriods = repo.observeSummaryPeriods().first(),
					favoriteSymptoms = repo.observeFavoriteSymptoms().first(),
					skippedMeasurements = repo.observeSkippedMeasurements().first().toList(),
					references = com.example.openhealth.data.ReferenceCodec.encode(repo.observeReferences().first()),
					labStaleMonths = repo.observeLabStaleMonths().first(),
				),
				medications = medications,
				schedules = repo.observeSchedules().first(),
				doseEvents = repo.allDoseEvents(),
				recordTypes = repo.observeRecordTypes().first(),
				records = repo.observeRecords().first(),
				measurementSchedules = repo.observeMeasurementSchedules().first(),
				symptoms = repo.observeSymptoms(LocalDate.of(1970, 1, 1), LocalDate.of(2200, 1, 1)).first(),
				labPanels = labPanels,
				labValues = repo.observeLabValues().first(),
				labFiles = labFiles,
				labFileNames = labFiles.mapNotNull { file ->
					file.path?.let(::File)?.takeIf { it.length() <= MAX_FILE_BYTES }?.let { images.nameOf(it.path) }?.let { file.id to it }
				}.toMap(),
			)
			return SyncCodec.toDocs(snapshot)
		}

		override suspend fun apply(upserts: List<SyncDoc>, deletes: List<SyncDoc>) {
			for (doc in upserts) {
				when (doc.type) {
					SyncCodec.META -> SyncCodec.meta(doc)?.let { meta ->
						registry.rename(id, meta.name)
						registry.setSex(id, Sex.entries.firstOrNull { it.name == meta.sex } ?: Sex.UNSPECIFIED)
						registry.setKind(id, com.example.openhealth.domain.ProfileKind.entries.firstOrNull { it.name == meta.kind } ?: com.example.openhealth.domain.ProfileKind.HUMAN)
						fun date(text: String?) = text?.let { runCatching { java.time.LocalDate.parse(it) }.getOrNull() }
						registry.setBody(id, date(meta.birthDate), date(meta.pregnancyDue))
						registry.setColors(id, com.example.openhealth.domain.ProfileColorMode.entries.firstOrNull { it.name == meta.colorMode } ?: com.example.openhealth.domain.ProfileColorMode.APP, meta.colorSeed)
						val currentAvatar = registry.profile(id).first()?.avatarPath
						val avatar = resolveImage(remote, id, "avatars", meta.avatar, currentAvatar)
						if (avatar != currentAvatar) registry.setAvatar(id, avatar)
					}
					SyncCodec.SETTINGS -> SyncCodec.settings(doc)?.let { settings ->
						repo.saveNightThreshold(settings.nightThreshold)
						if (settings.visibleTabs.isNotEmpty()) repo.saveVisibleTabs(ProfileTabs.validate(settings.visibleTabs))
						settings.summaryPeriods.forEach { (itemId, days) -> repo.saveSummaryPeriod(itemId, days) }
						repo.saveFavoriteSymptoms(settings.favoriteSymptoms)
						repo.saveSkippedMeasurements(settings.skippedMeasurements.toSet())
						settings.references?.let { repo.saveReferences(com.example.openhealth.data.ReferenceCodec.decode(it)) }
						settings.labStaleMonths?.let { repo.saveLabStaleMonths(it) }
					}
					SyncCodec.MEDICATIONS -> SyncCodec.medication(doc)?.let { medication ->
						// Картинка лежит рядом с документом, а не в нём: без неё сохранение стёрло бы картинку этого устройства
						val current = repo.observeMedications().first().firstOrNull { it.id == medication.id }?.imagePath
						val path = resolveImage(remote, id, "medications", SyncCodec.medicationImage(doc), current)
						repo.saveMedication(medication.copy(imagePath = path))
					}
					SyncCodec.SCHEDULES -> SyncCodec.schedule(doc)?.let { repo.saveSchedule(it) }
					SyncCodec.DOSE_EVENTS -> SyncCodec.doseEvent(doc)?.let { repo.saveDoseEvent(it) }
					SyncCodec.RECORD_TYPES -> SyncCodec.recordType(doc)?.let { repo.saveRecordType(it) }
					SyncCodec.RECORDS -> SyncCodec.record(doc)?.let { repo.saveRecord(it) }
					SyncCodec.MEASUREMENT_SCHEDULES -> SyncCodec.measurementSchedule(doc)?.let { repo.saveMeasurementSchedule(it) }
					SyncCodec.SYMPTOMS -> SyncCodec.symptom(doc)?.let { repo.setSymptom(it.day, it.key, it.count) }
					SyncCodec.LAB_PANELS -> SyncCodec.labPanel(doc)?.let { panel ->
						// Как у препарата: картинка лежит рядом с документом, а без неё сохранение стёрло бы картинку этого устройства
						val current = repo.observeLabPanels().first().firstOrNull { it.id == panel.id }?.imagePath
						val path = resolveImage(remote, id, "labs", SyncCodec.labPanelImage(doc), current)
						repo.saveLabPanel(panel.copy(imagePath = path))
					}
					SyncCodec.LAB_VALUES -> SyncCodec.labValue(doc)?.let { repo.saveLabValue(it) }
					SyncCodec.LAB_FILES -> SyncCodec.labFile(doc)?.let { file ->
						val current = repo.observeLabFiles().first().firstOrNull { it.id == file.id }?.path
						// Байтов на сервере нет (файл больше предела) — остаётся свой файл, если он есть
						val name = SyncCodec.labFileName(doc)
						val path = if (name == null) current else resolveImage(remote, id, LAB_FILES_FOLDER, name, current)
						repo.saveLabFile(file.copy(path = path))
					}
				}
				onApplied()
			}
			for (doc in deletes) {
				when (doc.type) {
					SyncCodec.MEDICATIONS -> repo.deleteMedication(doc.id)
					SyncCodec.SCHEDULES -> repo.deleteSchedule(doc.id)
					SyncCodec.DOSE_EVENTS -> repo.deleteDoseEvent(doc.id)
					SyncCodec.RECORD_TYPES -> repo.deleteRecordType(doc.id)
					SyncCodec.RECORDS -> repo.deleteRecord(doc.id)
					SyncCodec.MEASUREMENT_SCHEDULES -> repo.deleteMeasurementSchedule(doc.id)
					SyncCodec.SYMPTOMS -> SyncCodec.symptomKey(doc.id)?.let { (day, key) -> repo.setSymptom(day, key, 0) }
					SyncCodec.LAB_PANELS -> repo.deleteLabPanel(doc.id)
					SyncCodec.LAB_VALUES -> repo.deleteLabValue(doc.id)
					SyncCodec.LAB_FILES -> {
						repo.observeLabFiles().first().firstOrNull { it.id == doc.id }?.path?.let { File(it).delete() }
						repo.deleteLabFile(doc.id)
					}
				}
			}
			// График, отметки и виды могли измениться: напоминания переставляются по новым данным
			context.app.reminders.rescheduleAll()
		}
	}

	companion object {
		private const val DEBOUNCE_MS = 2_000L
		private const val POLL_MS = 120_000L

		/** Папка файлов наборов анализов во внутренней памяти и на сервере. */
		const val LAB_FILES_FOLDER = "labfiles"

		/** Предел размера файла на сервере (как `MAX_FILE_BYTES` в `:server`). */
		private const val MAX_FILE_BYTES = 10L * 1024 * 1024
	}
}
