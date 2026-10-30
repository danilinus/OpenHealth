package oh.server

import io.ktor.http.Headers
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress

/**
 * Доверие домашней сети (необязательное, `OH_TRUST_LAN=1`): запросы с частных адресов (192.168.x.x, 10.x.x.x, 172.16–31.x.x, link-local и ULA)
 * принимаются без токена. Намеренно строже, чем «любой локальный адрес»:
 *  - адрес самой машины (127.0.0.1, ::1) НЕ доверенный — так выглядят запросы от обратного прокси или туннеля (Cloudflare Tunnel, Caddy, nginx),
 *    через которые сервер может быть открыт в интернет;
 *  - запрос с заголовками прокси (`X-Forwarded-For`, `Forwarded`, `CF-Connecting-IP`…) НЕ доверенный, даже если пришёл с частного адреса
 *    (прокси в Docker-сети);
 *  - адреса из публичных диапазонов, в том числе CGNAT 100.64/10 (Tailscale), не доверенные.
 */
object LanTrust {
	private val proxyHeaders = listOf(
		"X-Forwarded-For", "X-Forwarded-Host", "X-Forwarded-Proto", "Forwarded", "X-Real-IP", "CF-Connecting-IP", "True-Client-IP", "Via",
	)

	fun isTrusted(remote: String?, headers: Headers): Boolean {
		if (remote.isNullOrBlank()) return false
		if (proxyHeaders.any { headers.contains(it) }) return false
		return isPrivate(remote)
	}

	/** Частный (не loopback) адрес из числового вида; имена не разрешаются (DNS не используется). */
	fun isPrivate(address: String): Boolean {
		val literal = address.substringBefore('%').trim('[', ']')
		if (!Regex("^[0-9a-fA-F:.]+$").matches(literal)) return false
		val ip = try { InetAddress.getByName(literal) } catch (e: Exception) { return false }
		if (ip.isLoopbackAddress || ip.isAnyLocalAddress || ip.isMulticastAddress) return false
		return when (ip) {
			is Inet4Address -> ip.isSiteLocalAddress || ip.isLinkLocalAddress
			is Inet6Address -> ip.isLinkLocalAddress || (ip.address[0].toInt() and 0xFE) == 0xFC // fe80::/10 и fc00::/7
			else -> false
		}
	}
}
