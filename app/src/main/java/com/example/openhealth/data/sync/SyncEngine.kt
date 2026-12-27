package com.example.openhealth.data.sync

import com.example.openhealth.data.UserException
import androidx.annotation.StringRes
import kotlinx.serialization.Serializable
import java.security.MessageDigest

/** Протокол обмена с сервером (docs/SYNC.md); те же структуры — в модуле `:server`. */
@Serializable
data class RemoteProfile(val id: String, val name: String, val sex: String? = null, val rev: Long = 0)

@Serializable
data class RemotePush(val type: String, val id: String, val baseRev: Long = 0, val deleted: Boolean = false, val data: String = "")

@Serializable
data class RemoteDoc(val type: String, val id: String, val rev: Long, val deleted: Boolean, val data: String)

@Serializable
data class RemoteAccepted(val type: String, val id: String, val rev: Long)

/** Файл профиля на сервере: имя (отпечаток содержимого) и размер. */
@Serializable
data class RemoteFile(val name: String, val size: Long)

@Serializable
data class SyncRequest(val since: Long = 0, val push: List<RemotePush> = emptyList())

@Serializable
data class SyncResponse(val rev: Long, val accepted: List<RemoteAccepted>, val conflicts: List<RemoteAccepted>, val changes: List<RemoteDoc>)

/** Сервер. Ошибки сети и ответы не-2xx — исключения [SyncException] с понятным текстом. */
interface RemoteApi {
	suspend fun sync(profileId: String, request: SyncRequest): SyncResponse
	suspend fun putProfile(profileId: String, name: String, sex: String?)
}

class SyncException(@StringRes textRes: Int, args: List<Any?> = emptyList(), cause: Throwable? = null) : UserException(textRes, args, cause)

/** Документ профиля: одна сущность (`type`, `id`) с содержимым в JSON. Сервер хранит его, не разбирая. */
data class SyncDoc(val type: String, val id: String, val data: String) {
	val key: String get() = "$type|$id"
}

/** Локальная сторона: документы профиля и применение того, что пришло с сервера. */
interface LocalSide {
	/** Все документы профиля в его текущем виде. */
	suspend fun docs(): List<SyncDoc>

	/** Записывает [upserts] и удаляет документы [deletes] (содержимое пустое). */
	suspend fun apply(upserts: List<SyncDoc>, deletes: List<SyncDoc>)
}

/** Что известно о документе на момент последнего обмена: номер версии на сервере и отпечаток локального содержимого. */
@Serializable
data class DocState(val rev: Long, val hash: String, val deleted: Boolean = false)

@Serializable
data class SyncState(val rev: Long = 0, val docs: Map<String, DocState> = emptyMap())

data class SyncResult(val state: SyncState, val pushed: Int, val pulled: Int, val conflicts: Int)

/**
 * Обмен с сервером по документам. Что изменено локально — определяется сравнением отпечатков текущих документов с теми, что
 * были при прошлом обмене (в базе ничего дополнительно хранить не нужно); исчезнувший документ — удаление.
 * Конфликт (кто-то успел изменить документ на сервере) решается в пользу сервера: локальная версия заменяется серверной.
 */
class SyncEngine(private val api: RemoteApi, private val local: LocalSide, private val profileId: String) {

	suspend fun sync(state: SyncState): SyncResult {
		val current = local.docs()
		val currentByKey = current.associateBy { it.key }

		val pushes = ArrayList<RemotePush>()
		val pushedHash = HashMap<String, String>()
		for (doc in current) {
			val known = state.docs[doc.key]
			val hash = hashOf(doc.data)
			if (known == null || known.deleted || known.hash != hash) {
				pushes += RemotePush(doc.type, doc.id, known?.rev ?: 0, false, doc.data)
				pushedHash[doc.key] = hash
			}
		}
		for ((key, known) in state.docs) {
			if (known.deleted || key in currentByKey) continue
			pushes += RemotePush(key.substringBefore('|'), key.substringAfter('|'), known.rev, true, "")
		}

		val response = api.sync(profileId, SyncRequest(state.rev, pushes))

		val docs = state.docs.toMutableMap()
		val pushByKey = pushes.associateBy { "${it.type}|${it.id}" }
		for (a in response.accepted) {
			val key = "${a.type}|${a.id}"
			val deleted = pushByKey[key]?.deleted == true
			docs[key] = DocState(a.rev, if (deleted) "" else pushedHash[key].orEmpty(), deleted)
		}

		val upserts = response.changes.filter { !it.deleted }
		val deletes = response.changes.filter { it.deleted }
		if (response.changes.isNotEmpty()) {
			local.apply(upserts.map { SyncDoc(it.type, it.id, it.data) }, deletes.map { SyncDoc(it.type, it.id, "") })
			// отпечаток считаем от того, как документ выглядит локально после записи: так «пришло с сервера» не станет «изменено нами»
			val after = local.docs().associateBy { it.key }
			for (c in upserts) {
				val key = "${c.type}|${c.id}"
				docs[key] = DocState(c.rev, hashOf(after[key]?.data ?: c.data))
			}
			for (c in deletes) docs["${c.type}|${c.id}"] = DocState(c.rev, "", true)
		}
		for (c in response.conflicts) docs.putIfAbsent("${c.type}|${c.id}", DocState(c.rev, ""))

		return SyncResult(SyncState(response.rev, docs), pushes.size - response.conflicts.size, response.changes.size, response.conflicts.size)
	}

	private fun hashOf(text: String): String =
		MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
}
