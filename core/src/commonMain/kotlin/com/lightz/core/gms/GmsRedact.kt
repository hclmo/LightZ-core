package com.lightz.core.gms

/**
 * 探针报告的统一脱敏。
 *
 * 移植自 ZZULIpocket 083df79 `GmsRedact`（MIT，Copyright (c) 2026 3beuml）。
 * URL-safe Base64 解码写在 commonMain，不依赖 JVM 专用库。
 * 敏感字段一律打成 `***`；路径里的路由段只保留模块路径，guid 打码。
 */
object GmsRedact {

    private const val APP_KEY = "MyHeartWillGoOn"

    private val GUID_RE = Regex(
        "^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$",
        RegexOption.IGNORE_CASE,
    )

    private val ROUTE_SEGMENT = Regex("^[A-Za-z0-9_-]{24,}$")

    private val JSON_FIELD = Regex(
        "\"([A-Za-z_][A-Za-z0-9_]*)\"\\s*:\\s*(\"[^\"]*\"|[0-9]+(?:\\.[0-9]+)?|true|false|null)",
    )

    private val FORM_PAIR = Regex("([A-Za-z_][A-Za-z0-9_.-]*)=([^&]*)")

    private val LONG_DIGITS = Regex("\\d{8,}")
    private val LONG_TOKEN = Regex("[A-Za-z0-9_-]{40,}")
    private val WHITESPACE = Regex("\\s+")

    private val SENSITIVE_KEYS = setOf(
        "password", "pwd", "passwd", "pass", "secret",
        "username", "user", "account", "loginname", "login", "xh", "studentid", "userid", "uid",
        "idcard", "cardno", "mobile", "phone", "email", "name", "realname",
        "token", "usertoken", "idtoken", "accesstoken", "refreshtoken", "ticket", "code",
        "guid", "sessionid", "sessionguid", "captcha", "smscode", "verifycode", "credential",
    )

    fun body(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val text = raw.trim()
        val masked = if (text.startsWith("{") || text.startsWith("[")) maskJson(text) else maskForm(text)
        return scrub(masked).replace(WHITESPACE, " ").take(300)
    }

    fun url(raw: String): String = runCatching {
        val noQuery = raw.substringBefore('?')
        val query = raw.substringAfter('?', "")
        val builder = StringBuilder()
        val schemeEnd = noQuery.indexOf("://")
        val hostEnd = if (schemeEnd >= 0) noQuery.indexOf('/', schemeEnd + 3) else -1
        if (hostEnd < 0) {
            builder.append(noQuery)
        } else {
            builder.append(noQuery, 0, hostEnd)
            builder.append(maskSegments(noQuery.substring(hostEnd)))
        }
        if (query.isNotBlank()) {
            builder.append('?')
            builder.append(query.split('&').joinToString("&") { it.substringBefore('=') + "=*" })
        }
        builder.toString()
    }.getOrDefault("***")

    fun path(raw: String): String = runCatching {
        val noQuery = raw.substringBefore('?')
        val scheme = noQuery.indexOf("://")
        val pathOnly = if (scheme < 0) noQuery else noQuery.substring(noQuery.indexOf('/', scheme + 3))
        maskSegments(pathOnly).take(120)
    }.getOrDefault("/***")

    private fun maskJson(text: String): String =
        JSON_FIELD.replace(text) { match ->
            val key = match.groupValues[1]
            if (isSensitive(key)) "\"$key\":\"***\"" else match.value
        }

    private fun maskForm(text: String): String =
        FORM_PAIR.replace(text) { match ->
            val key = match.groupValues[1]
            if (isSensitive(key)) "$key=***" else match.value
        }

    private fun scrub(text: String): String = text
        .replace(LONG_DIGITS, "***")
        .replace(LONG_TOKEN, "***")

    private fun isSensitive(key: String): Boolean {
        val normalized = key.lowercase().replace("_", "").replace("-", "")
        return normalized in SENSITIVE_KEYS
    }

    private fun maskSegments(path: String): String =
        path.split('/').joinToString("/") { redactSegment(it) }

    private fun redactSegment(segment: String): String {
        if (!ROUTE_SEGMENT.matches(segment)) return segment
        val module = decodeRoute(segment) ?: return "***"
        return "{${module.ifBlank { "?" }}#***}"
    }

    private fun decodeRoute(segment: String): String? {
        for (candidate in routeCandidates(segment)) {
            val bytes = decodeBase64Url(candidate) ?: continue
            val text = bytes.decodeToString()
            if (text.isEmpty() || text.any { it.code !in 0x20..0x7e }) continue
            val hash = text.lastIndexOf('#')
            if (hash <= 0) continue
            if (!GUID_RE.matches(text.substring(hash + 1))) continue
            return text.substring(0, hash).removePrefix(APP_KEY).trim()
        }
        return null
    }

    private fun routeCandidates(segment: String): List<String> {
        val out = mutableListOf(segment)
        val trimmed = segment.trimEnd('_')
        val padCount = segment.length - trimmed.length
        if (padCount in 1..2) out += trimmed + "=".repeat(padCount)
        return out
    }

    private fun decodeBase64Url(raw: String): ByteArray? {
        val normalized = raw.replace('-', '+').replace('_', '/')
        val padded = normalized + "=".repeat((4 - normalized.length % 4) % 4)
        if (padded.any { it !in BASE64_CHARS && it != '=' }) return null
        val out = ArrayList<Byte>(padded.length * 3 / 4)
        var buffer = 0
        var bits = 0
        for (char in padded) {
            if (char == '=') break
            val value = BASE64_CHARS.indexOf(char)
            if (value < 0) return null
            buffer = (buffer shl 6) or value
            bits += 6
            if (bits >= 8) {
                bits -= 8
                out += ((buffer shr bits) and 0xFF).toByte()
            }
        }
        return out.toByteArray()
    }

    private const val BASE64_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
}
