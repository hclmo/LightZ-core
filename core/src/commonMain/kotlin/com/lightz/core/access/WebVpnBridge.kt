package com.lightz.core.access

import com.lightz.core.school.SchoolProfile
import com.lightz.core.storage.NetworkClient
import com.lightz.core.net.MemoryCookieJar

/**
 * 用已经完成的 CAS 会话打开 WebVPN，不再要求第二次登录。
 *
 * 观察自 zzuli-grade-monitor：入口是 `/login?cas_login=true`，成功落在门户。
 * 若响应仍停在登录页，说明票据不够，调用方应展示官方页让用户补一次授权，
 * 不能把「打开了页面」当成已登录。
 */
class WebVpnBridge(
    private val network: NetworkClient,
    private val jar: MemoryCookieJar = MemoryCookieJar(),
) {
    data class Result(val state: WebVpnState, val finalUrl: String, val needsUser: Boolean)

    suspend fun openWithCas(casCookies: String): Result {
        val entry = SchoolProfile.WEBVPN_BASE + SchoolProfile.WEBVPN_LOGIN_PATH
        val response = network.get(
            entry,
            mapOf(
                "Cookie" to casCookies,
                "User-Agent" to "Mozilla/5.0 LightZCore",
            ),
        )
        response.headers.forEach { (name, value) ->
            if (name.equals("Set-Cookie", true)) jar.saveHeader("webvpn.zzuli.edu.cn", value)
        }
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
        return Result(state, landed, state == WebVpnState.WAITING_USER)
    }

    fun cookieHeader(): String = jar.headerFor("webvpn.zzuli.edu.cn")
}
