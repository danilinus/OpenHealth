package oh.server

import kotlinx.serialization.Serializable

/**
 * Протокол синхронизации (docs/SYNC.md). Сервер ничего не знает о предметной области: бухгалтерия — набор «документов»
 * `(type, id)` с непрозрачным JSON-содержимым [Doc.data]; у каждого принятого изменения свой номер [Doc.rev] (по возрастанию
 * в пределах бухгалтерии), по нему клиенты запрашивают «что изменилось после N».
 */
@Serializable
data class ProfileInfo(val id: String, val name: String, val sex: String? = null, val rev: Long = 0)

@Serializable
data class ProfileMeta(val name: String, val sex: String? = null)

/** Изменение от клиента. [baseRev] — номер версии документа, с которой клиент начал правку (0 — документа не было). */
@Serializable
data class Push(val type: String, val id: String, val baseRev: Long = 0, val deleted: Boolean = false, val data: String = "")

@Serializable
data class Doc(val type: String, val id: String, val rev: Long, val deleted: Boolean, val data: String)

@Serializable
data class Accepted(val type: String, val id: String, val rev: Long)

@Serializable
data class SyncRequest(val since: Long = 0, val push: List<Push> = emptyList())

/**
 * [rev] — текущий номер бухгалтерии: клиент запоминает его как `since` для следующего обмена.
 * [conflicts] — документы, чья серверная версия новее той, с которой правил клиент: сервер оставляет свою, а актуальные
 * версии приходят в [changes] (вместе с остальными изменениями после `since`, кроме только что принятых).
 */
@Serializable
data class SyncResponse(val rev: Long, val accepted: List<Accepted>, val conflicts: List<Accepted>, val changes: List<Doc>)

/** Файл профиля (картинка): имя — отпечаток содержимого с расширением, см. [Store.putFile]. */
@Serializable
data class FileInfo(val name: String, val size: Long)

/** [files] — сервер хранит файлы профилей (картинки препаратов и аватар); у более старых серверов поля нет. */
@Serializable
data class Pong(val ok: Boolean = true, val protocol: Int = PROTOCOL, val open: Boolean = false, val files: Boolean = true)

const val PROTOCOL = 1
