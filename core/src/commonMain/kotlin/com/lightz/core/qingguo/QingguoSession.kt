package com.lightz.core.qingguo

import com.lightz.core.net.MemoryCookieJar
import com.lightz.core.school.SchoolProfile
import com.lightz.core.schedule.ScheduleText
import com.lightz.core.schedule.Session
import com.lightz.core.storage.NetworkClient
import com.lightz.core.storage.NetworkResponse

/** 教务会话失效。调用方应保留旧缓存并要求重新登录。 */
class QingguoAuthExpired(message: String = "教务会话已失效") : Exception(message)

/** 页面或响应无法解析。 */
class QingguoProtocolError(message: String) : Exception(message)

/**
 * 青果教务会话。
 *
 * HTTP 由 [NetworkClient] 注入。Cookie 按 host 保存在内存，不写日志。
 * 账密登录走 KingoDes；统一认证登录后由宿主把教务域 Cookie 交给 [adopt]。
 */
class QingguoSession(
    private val network: NetworkClient,
    private val jar: MemoryCookieJar = MemoryCookieJar(),
    private val baseUrl: String = SchoolProfile.JWGL_BASE,
) {
    var account: String? = null
        private set

    fun loggedIn(): Boolean = jar.has(host(), "JSESSIONID") && !account.isNullOrBlank()

    fun adopt(account: String, cookieHeader: String) {
        jar.clear(host())
        cookieHeader.split(';').forEach { part ->
            val index = part.indexOf('=')
            if (index > 0) jar.save(host(), part.substring(0, index).trim(), part.substring(index + 1).trim())
        }
        this.account = account.trim().ifBlank { null }
    }

    fun clear() {
        jar.clear()
        account = null
    }

    /** 供宿主加密保存的会话 Cookie；只包含教务域，不含密码。 */
    fun cookieHeader(): String = jar.headerFor(host())

    suspend fun login(account: String, password: String) {
        val acc = account.trim()
        if (acc.isEmpty() || password.isEmpty()) throw QingguoProtocolError("账号或密码为空")
        jar.clear(host())
        val page = get(SchoolProfile.LOGIN_PAGE, allowLoginPage = true)
        val sessionId = QingguoLoginCodec.sessionIdOf(page) ?: jar.names(host()).firstOrNull { it.equals("JSESSIONID", true) }
            ?: throw QingguoProtocolError("登录页缺少会话标识")
        val desKey = get(SchoolProfile.TEMP_DESKEY, allowLoginPage = true).trim()
        val nowTime = get(SchoolProfile.TEMP_NOWTIME, allowLoginPage = true).trim()
        if (desKey.isEmpty() || nowTime.isEmpty()) throw QingguoProtocolError("缺少临时密钥或服务器时间")
        val payload = QingguoLoginCodec.build(acc, password, sessionId, desKey, nowTime)
        val body = formBody(
            "params" to payload.params,
            "token" to payload.token,
            "timestamp" to payload.timestamp,
            "deskey" to payload.desKey,
            "ssessionid" to payload.sessionId,
        )
        val response = postRaw(SchoolProfile.LOGON_ACTION, body, referer = absolute(SchoolProfile.LOGIN_PAGE))
        val status = QingguoLoginCodec.statusOf(response.body)
        if (status != "200") {
            val message = QingguoLoginCodec.messageOf(response.body).ifBlank { "登录失败" }
            throw QingguoProtocolError(message)
        }
        QingguoLoginCodec.resultUrlOf(response.body)?.let { runCatching { get(it, allowLoginPage = true) } }
        this.account = acc
        if (!jar.has(host(), "JSESSIONID")) throw QingguoProtocolError("登录成功但没有建立教务会话")
    }

    suspend fun fetchTimetable(semesterId: Int): List<Session> {
        val term = QingguoTerm.fromId(semesterId)
        val query = encodeBase64("xn=${term.year}&xq=${term.term - 1}&xh=${account.orEmpty()}")
        val path = SchoolProfile.TIMETABLE_PATH + "?params=" + percentEncode(query)
        val html = get(path)
        if (QingguoLoginCodec.looksLikeLogin(html)) throw QingguoAuthExpired()
        return QingguoTimetableParser.parse(html).flatMap { course ->
            course.weeks.map { week ->
                val start = SchoolProfile.PERIODS.firstOrNull { it.indexNo == course.startUnit }
                val end = SchoolProfile.PERIODS.firstOrNull { it.indexNo == course.endUnit }
                Session(
                    id = "$semesterId:${course.name}:$week:${course.weekday}:${course.startUnit}",
                    semesterId = semesterId,
                    source = SOURCE,
                    courseCode = course.name,
                    courseName = course.name,
                    weekIndex = week,
                    weekday = course.weekday,
                    startUnit = course.startUnit,
                    endUnit = course.endUnit,
                    date = null,
                    startTime = start?.startText,
                    endTime = end?.endText,
                    teacherName = course.teacher,
                    roomText = ScheduleText.tidyPlace(course.room),
                    campusText = null,
                    color = null,
                )
            }
        }
    }

    private suspend fun get(path: String, allowLoginPage: Boolean = false): String {
        val response = network.get(absolute(path), headers())
        absorb(response)
        if (response.status == 401 || response.status == 403) throw QingguoAuthExpired()
        if (!allowLoginPage && QingguoLoginCodec.looksLikeLogin(response.body)) throw QingguoAuthExpired()
        return response.body
    }

    private suspend fun postRaw(path: String, body: String, referer: String?): NetworkResponse {
        val headers = headers().toMutableMap()
        headers["Content-Type"] = "application/x-www-form-urlencoded"
        referer?.let { headers["Referer"] = it }
        val response = network.post(absolute(path), body, headers)
        absorb(response)
        return response
    }

    private fun absorb(response: NetworkResponse) {
        response.headers.forEach { (name, value) ->
            if (name.equals("Set-Cookie", true) || name.equals("set-cookie", true)) {
                value.split("\n").forEach { jar.saveHeader(host(), it) }
            }
        }
    }

    private fun headers(): Map<String, String> {
        val cookie = jar.headerFor(host())
        return buildMap {
            put("User-Agent", UA)
            if (cookie.isNotEmpty()) put("Cookie", cookie)
        }
    }

    private fun host(): String = baseUrl.substringAfter("://").substringBefore('/')

    private fun absolute(path: String): String =
        if (path.startsWith("http")) path else "$baseUrl/${path.trimStart('/')}"

    private fun formBody(vararg pairs: Pair<String, String>): String =
        pairs.joinToString("&") { (key, value) -> "$key=${percentEncode(value)}" }

    private fun percentEncode(value: String): String = buildString {
        value.encodeToByteArray().forEach { byte ->
            val code = byte.toInt() and 0xFF
            val ch = code.toChar()
            if (ch.isLetterOrDigit() || ch in "-_.~") append(ch) else append("%${code.toString(16).uppercase().padStart(2, '0')}")
        }
    }

    private fun encodeBase64(text: String): String = KingoDes.encodeBase64(text.encodeToByteArray())

    companion object {
        const val SOURCE = "qingguo"
        private const val UA = "Mozilla/5.0 (Linux; Android 14) LightZCore"
    }
}
