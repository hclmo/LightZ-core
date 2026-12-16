package com.lightz.core.access

import com.lightz.core.net.MemoryCookieJar
import com.lightz.core.school.SchoolProfile
import com.lightz.core.storage.NetworkClient

/**
 * 一网通办扫码登录。
 *
 * 对齐 ZZULIpocket KysQrLogin：uuid → openAuth 二维码 → 轮询
 * casSweepCodeLoginQueryController → GET cas/login?service=教务。
 * 教务域出现 JSESSIONID 才算换到会话。
 */
class KysQrLogin(
    private val network: NetworkClient,
    private val jar: MemoryCookieJar = MemoryCookieJar(),
    private val random: () -> String = { syntheticUuid() },
) {
    data class Poll(val code: String, val token: String?)

    fun qrContent(uuid: String): String = "${SchoolProfile.SSO_BASE}/cas/openAuth?uuid=$uuid"

    suspend fun start(): String {
        jar.clear()
        val response = network.get(loginUrl(), mapOf("User-Agent" to UA))
        absorb("kys.zzuli.edu.cn", response.headers)
        return random()
    }

    suspend fun poll(uuid: String, token: String): Poll {
        val body = "uuid=${encode(uuid)}&token=${encode(token)}"
        val response = network.post(
            "${SchoolProfile.SSO_BASE}/cas/casSweepCodeLoginQueryController",
            body,
            mapOf(
                "User-Agent" to UA,
                "Content-Type" to "application/x-www-form-urlencoded",
                "Cookie" to jar.headerFor("kys.zzuli.edu.cn"),
                "X-Requested-With" to "XMLHttpRequest",
            ),
        )
        absorb("kys.zzuli.edu.cn", response.headers)
        val obj = response.body
        val code = Regex(""""code"\s*:\s*"([^"]+)"""").find(obj)?.groupValues?.get(1).orEmpty()
        val next = Regex(""""token"\s*:\s*"([^"]+)"""").find(obj)?.groupValues?.get(1)
        return Poll(code, next)
    }

    suspend fun complete(): Boolean {
        val response = network.get(
            loginUrl(),
            mapOf("User-Agent" to UA, "Cookie" to jar.headerFor("kys.zzuli.edu.cn")),
        )
        absorb("jwgl.zzuli.edu.cn", response.headers)
        response.headers.entries.firstOrNull { it.key.equals("X-Final-Url", true) }?.value
        return jar.has("jwgl.zzuli.edu.cn", "JSESSIONID")
    }

    fun jwglCookie(): String = jar.headerFor("jwgl.zzuli.edu.cn")

    private fun loginUrl(): String =
        "${SchoolProfile.SSO_BASE}/cas/login?service=${encode(SchoolProfile.SSO_SERVICE)}"

    private fun absorb(host: String, headers: Map<String, String>) {
        headers.forEach { (name, value) ->
            if (name.equals("Set-Cookie", true)) value.split('\n').forEach { jar.saveHeader(host, it) }
        }
    }

    private fun encode(value: String): String = buildString {
        value.encodeToByteArray().forEach { byte ->
            val code = byte.toInt() and 0xFF
            val ch = code.toChar()
            if (ch.isLetterOrDigit() || ch in "-_.~") append(ch) else append("%${code.toString(16).uppercase().padStart(2, '0')}")
        }
    }

    companion object {
        private const val UA = "Mozilla/5.0 LightZCore"
        private fun syntheticUuid(): String = "00000000-0000-4000-8000-000000000000".replace("-", "").take(16)
    }
}
