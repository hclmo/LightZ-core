package com.lightz.core.access

import com.lightz.core.school.SchoolProfile
import com.lightz.core.storage.AuthenticatedPage
import com.lightz.core.storage.NetworkClient
import com.lightz.core.storage.NetworkResponse

/**
 * 把已保存的会话 Cookie 交给 [NetworkClient] 读取教务页面。
 *
 * 原生登录后宿主把会话保存在加密存储里，再用本类驱动同一套页面解析。
 * 只发送请求、携带 Cookie 并返回响应正文；登录判定与解析仍由 upper 层负责。
 */
class NetworkAuthenticatedPage(
    private val network: NetworkClient,
    private val route: AccessRoute,
    private val cookieHeader: () -> String,
    private val baseUrl: String = when (route) {
        AccessRoute.CAMPUS -> SchoolProfile.JWGL_BASE
        AccessRoute.WEBVPN -> SchoolProfile.WEBVPN_BASE
    },
) : AuthenticatedPage {

    private val host = baseUrl.removePrefix("https://").substringBefore('/')

    override suspend fun fetch(path: String): String? {
        val response = network.get(absolute(path), headers())
        if (response.status !in 200..299) return authOrNull(response)
        return response.body
    }

    override suspend fun post(path: String, form: Map<String, String>): String? {
        val body = form.entries.joinToString("&") { (key, value) -> "$key=${encode(value)}" }
        val response = network.post(
            absolute(path),
            body,
            headers() + ("Content-Type" to "application/x-www-form-urlencoded"),
        )
        if (response.status !in 200..299) return authOrNull(response)
        return response.body
    }

    /** 401/403 或跳转到统一认证登录页时返回登录页标记，让上层报授权失效而不是网络错误。 */
    private fun authOrNull(response: NetworkResponse): String? {
        if (response.status == 401 || response.status == 403) return LOGIN_MARKER
        if (response.status in 300..399) {
            val location = response.headers.entries.firstOrNull { it.key.equals("Location", true) }?.value.orEmpty()
            if (location.contains("login", ignoreCase = true) || location.contains("cas", ignoreCase = true)) {
                return LOGIN_MARKER
            }
        }
        return null
    }

    override fun landedOnHost(host: String): Boolean = host.equals(this.host, ignoreCase = true)

    private fun headers(): Map<String, String> = buildMap {
        put("User-Agent", "Mozilla/5.0 LightZCore")
        val cookie = cookieHeader().trim()
        if (cookie.isNotEmpty()) put("Cookie", cookie)
    }

    private fun absolute(path: String): String =
        if (path.startsWith("http")) path else "$baseUrl/${path.trimStart('/')}"

    private fun encode(value: String): String = buildString {
        value.encodeToByteArray().forEach { byte ->
            val code = byte.toInt() and 0xFF
            val ch = code.toChar()
            if (ch.isLetterOrDigit() || ch in "-_.~") append(ch) else append("%${code.toString(16).uppercase().padStart(2, '0')}")
        }
    }

    private companion object {
        const val LOGIN_MARKER = "<input type=\"password\">"
    }
}
