package oh.server

import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import java.io.File
import kotlin.system.exitProcess

/**
 * Запуск: переменные окружения `OH_TOKEN` (обязательно — длинная случайная строка), `OH_DATA` (папка данных, по умолчанию `data`),
 * `OH_PORT` (по умолчанию 8080), `OH_BACKUP_KEEP` (сколько автоматических копий базы хранить в `<OH_DATA>/backups`, по умолчанию 7; `0` — выключить), `OH_WEB` (папка с собранной веб-версией — отдаётся по `/`),
 * `OH_TRUST_LAN=1` (запросы из домашней сети принимаются без токена; см. LanTrust — адрес самой машины и запросы через прокси не доверяются).
 * Обновлённый справочник референсов можно положить в `<OH_DATA>/references.json` (см. [Catalog]). TLS — на обратном прокси (nginx/Caddy): токен без него по сети отправлять нельзя.
 */
fun main() {
	val token = System.getenv("OH_TOKEN")?.takeIf { it.length >= 16 } ?: run {
		System.err.println("Задайте OH_TOKEN — случайную строку не короче 16 символов")
		exitProcess(1)
	}
	val dir = File(System.getenv("OH_DATA") ?: "data").also { it.mkdirs() }
	val port = System.getenv("OH_PORT")?.toIntOrNull() ?: 8080
	val store = Store(File(dir, "openhealth.db").path)
	val web = System.getenv("OH_WEB")?.let(::File)
	val backups = Backups(store, File(dir, "backups"), System.getenv("OH_BACKUP_KEEP")?.toIntOrNull()?.coerceAtLeast(0) ?: Backups.DEFAULT_KEEP)
	if (backups.enabled) {
		// через полминуты после старта и затем каждые 3 часа: снимок делается, только если пора (раз в ~20 часов) и данные менялись
		val timer = java.util.Timer("backups", true)
		timer.schedule(object : java.util.TimerTask() {
			override fun run() { try { backups.run() } catch (e: Exception) { System.err.println("Копия базы не сделана: ${e.message}") } }
		}, 30_000L, 3L * 60 * 60 * 1000)
	}
	embeddedServer(Netty, port = port, host = "0.0.0.0") { ohModule(store, token, web, trustLan = System.getenv("OH_TRUST_LAN") in setOf("1", "true", "yes"), backups = backups, catalog = Catalog(File(dir, "references.json"))) }.start(wait = true)
}
