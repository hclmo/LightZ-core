package com.lightz.core.gms

/**
 * 研究生教务会话 Cookie 的纯解析。
 *
 * 移植自 ZZULIpocket 083df79 `GmsCookie`（MIT，Copyright (c) 2026 3beuml）。
 * OkHttp `GmsCookieJar` 依赖 Android/OkHttp，不进 commonMain；宿主用自己的 Cookie 存储。
 */
object GmsCookie {

    const val SESSION_COOKIE = "cn_com_southsoft_gmis_stu"

    private val GUID_VALUE_RE = Regex(
        "^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$",
        RegexOption.IGNORE_CASE,
    )

    fun parse(header: String?): Map<String, String> {
        if (header.isNullOrBlank()) return emptyMap()
        return header.split(';')
            .mapNotNull { part ->
                val trimmed = part.trim()
                if (trimmed.isEmpty()) return@mapNotNull null
                val eq = trimmed.indexOf('=')
                if (eq <= 0) return@mapNotNull null
                val name = trimmed.substring(0, eq).trim()
                val value = trimmed.substring(eq + 1).trim()
                if (name.isEmpty() || value.isEmpty()) null else name to value
            }
            .toMap()
    }

    fun join(cookies: Map<String, String>): String =
        cookies.entries.joinToString("; ") { "${it.key}=${it.value}" }

    fun guidOf(cookies: Map<String, String>): String? =
        cookies[SESSION_COOKIE]?.takeIf { GUID_VALUE_RE.matches(it) }
}
