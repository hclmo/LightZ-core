package com.lightz.core.access

import com.lightz.core.school.SchoolProfile
import com.lightz.core.storage.NetworkClient
import com.lightz.core.storage.NetworkResponse
import com.lightz.core.net.MemoryCookieJar

/**
 * 用已经完成的 CAS 会话打开 WebVPN，不再要求第二次登录。
 *
 * 入口是 `/login?cas_login=true`，成功落在门户。若响应仍停在登录页，
 * 说明票据不够，调用方应展示官方页让用户补一次授权，不能把「打开了页面」当成已登录。
 * 成功后可从门户 HTML 解析教务系统的 WebVPN 前缀，让同一份 CAS 会话继续读取教务页面。
 */
class WebVpnBridge(
    private val network: NetworkClient,
    private val jar: MemoryCookieJar = MemoryCookieJar(),
) {
    data class Result(val state: WebVpnState, val finalUrl: String, val needsUser: Boolean)

    private var portalHtml: String = ""
    private var finalUrl: String = ""
    private var opened: Boolean = false

    suspend fun openWithCas(casCookies: String): Result {
        opened = false
        portalHtml = ""
        finalUrl = ""
        val entry = SchoolProfile.WEBVPN_BASE + SchoolProfile.WEBVPN_LOGIN_PATH
        val response = network.get(
            entry,
            mapOf(
                "Cookie" to casCookies,
                "User-Agent" to "Mozilla/5.0 LightZCore",
            ),
        )
        absorb(response)
        val landed = response.headers.entries.firstOrNull { it.key.equals("Location", true) }?.value
            ?: response.headers.entries.firstOrNull { it.key.equals("X-Final-Url", true) }?.value
            ?: entry
        val state = when {
            WebVpnFlow.isPortalHome(landed) || response.body.contains(WebVpnFlow.PORTAL_HOME_KEYWORD) ->
                WebVpnState.AUTHENTICATED
            WebVpnFlow.isLoginPage(landed) || response.body.contains("cas_login") -> WebVpnState.WAITING_USER
            response.status in 200..399 -> WebVpnState.REDIRECTING
            else -> WebVpnState.FAILED
        }
        var html = response.body
        if (state == WebVpnState.AUTHENTICATED && html.isBlank() && landed.startsWith("https://")) {
            val follow = runCatching {
                network.get(landed, mapOf("Cookie" to listOf(casCookies, cookieHeader()).filter { it.isNotBlank() }.joinToString("; "), "User-Agent" to "Mozilla/5.0 LightZCore"))
            }.getOrNull()
            if (follow != null) {
                absorb(follow)
                html = follow.body
            }
        }
        if (state == WebVpnState.AUTHENTICATED) {
            portalHtml = html
            finalUrl = landed
            opened = true
        }
        return Result(state, landed, state == WebVpnState.WAITING_USER)
    }

    fun cookieHeader(): String = jar.headerFor("webvpn.zzuli.edu.cn")

    /**
     * 门户里「教务系统」链接对应的 WebVPN 前缀，例如 `/https/xxxx`。
     * 未认证、页面结构变化或找不到教务入口时返回 null；调用方必须提示补官方登录，不能猜测。
     */
    fun academicPrefix(): String? {
        if (!opened) return null
        val html = portalHtml
        if (html.isBlank()) return null
        val anchor = Regex("""(?is)<a\b[^>]*?href\s*=\s*["']([^"']+)["'][^>]*>(.*?)</a>""")
        val keywords = listOf("本科教务", "教务系统", "教务管理", "教务") + WebVpnFlow.EAS_KEYWORDS
        anchor.findAll(html).forEach { match ->
            val href = match.groupValues[1].replace("&amp;", "&").trim()
            val text = match.groupValues[2].replace(Regex("(?is)<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim()
            if (keywords.any { text.contains(it) } || href.contains("student", ignoreCase = true) || href.contains("jwgl", ignoreCase = true)) {
                prefixOf(href)?.let { return it }
            }
        }
        Regex("""(?i)href\s*=\s*["']([^"']*(?:/student/|/frame/)[^"']*)["']""").findAll(html).forEach { match ->
            prefixOf(match.groupValues[1].replace("&amp;", "&").trim())?.let { return it }
        }
        return null
    }

    private fun prefixOf(rawHref: String): String? {
        if (rawHref.isBlank() || rawHref.startsWith("#") || rawHref.startsWith("javascript", ignoreCase = true)) return null
        val path = when {
            rawHref.startsWith("https://") -> {
                if (!rawHref.contains("webvpn.zzuli.edu.cn", ignoreCase = true)) return null
                "/" + rawHref.substringAfter("webvpn.zzuli.edu.cn").trimStart('/')
            }
            rawHref.startsWith("http://") -> return null
            rawHref.startsWith("/") -> rawHref
            else -> "/$rawHref"
        }.substringBefore('?').substringBefore('#')
        val match = Regex("/(?:student|frame)/[^/]+$").find(path) ?: return null
        val prefix = path.substring(0, match.range.first)
        if (prefix == SchoolProfile.SSO_BASE.removePrefix("https://")) return null
        return prefix.takeIf { Regex("/[A-Za-z0-9_-]+(?:/[A-Za-z0-9_-]+)*").matches(it) }
    }

    private fun absorb(response: NetworkResponse) {
        response.headers.forEach { (name, value) ->
            if (name.equals("Set-Cookie", true)) jar.saveHeader("webvpn.zzuli.edu.cn", value)
        }
    }
}
