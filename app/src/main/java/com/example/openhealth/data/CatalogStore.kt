package com.example.openhealth.data

import android.content.Context
import com.example.openhealth.data.sync.HttpRemote
import com.example.openhealth.domain.ReferenceCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Справочник референсов приложения: встроенный файл (assets `references.json`) или его более новая версия, скачанная с
 * сервера и сохранённая в filesDir. Действует та, у которой версия выше: обновление приложения со свежим встроенным
 * файлом не откатывается к старой скачанной копии.
 */
class CatalogStore(private val context: Context) {
	private val cache = File(context.filesDir, "references_catalog.json")
	private val mutex = Mutex()
	private val _catalog = MutableStateFlow(ReferenceCatalog())
	private var loaded = false

	/** Текущий справочник; до первой загрузки — пустой. */
	val catalog: StateFlow<ReferenceCatalog> = _catalog

	/** Читает встроенный и скачанный файлы (один раз); возвращает действующий справочник. */
	suspend fun load(): ReferenceCatalog = mutex.withLock {
		if (!loaded) {
			withContext(Dispatchers.IO) {
				val bundled = runCatching { context.assets.open(ASSET).bufferedReader(Charsets.UTF_8).use { it.readText() } }.getOrNull()
				val candidates = listOfNotNull(CatalogCodec.decode(bundled), CatalogCodec.decode(cache.takeIf { it.exists() }?.readText(Charsets.UTF_8)))
				candidates.maxByOrNull { it.version }?.let { _catalog.value = it }
			}
			loaded = true
		}
		_catalog.value
	}

	/**
	 * Спрашивает у сервера справочник новее текущего. `true` — пришла и сохранена новая версия, `false` — новее нет.
	 * Ошибки связи — [com.example.openhealth.data.sync.SyncException].
	 */
	suspend fun update(url: String, token: String): Boolean {
		val current = load()
		val text = HttpRemote(url, token).catalog(current.version) ?: return false
		val next = CatalogCodec.decode(text)?.takeIf { it.version > current.version } ?: return false
		mutex.withLock {
			withContext(Dispatchers.IO) { cache.writeText(text, Charsets.UTF_8) }
			_catalog.value = next
		}
		return true
	}

	companion object {
		const val ASSET = "references.json"
	}
}
