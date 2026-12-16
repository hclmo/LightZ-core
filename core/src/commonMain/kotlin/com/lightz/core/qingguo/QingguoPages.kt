package com.lightz.core.qingguo

import com.lightz.core.profile.StudentProfile
import com.lightz.core.qingguo.FreeRoomTable.RoomItem
import com.lightz.core.reports.ExamItem
import com.lightz.core.reports.GradeItem
import com.lightz.core.reports.ReportParser
import com.lightz.core.school.SchoolProfile
import com.lightz.core.storage.NetworkClient

/** 已登录教务会话上的成绩、考试、学籍和空教室。页面结构变化时抛协议错误，不把空表当成无数据。 */
class QingguoPages(private val network: NetworkClient, private val cookieHeader: () -> String) {

    suspend fun grades(enrollmentYear: Int): List<GradeItem> {
        val html = post(
            SchoolProfile.GRADE_DATA_PATH,
            mapOf(
                "rxnj" to enrollmentYear.toString(),
                "nj" to enrollmentYear.toString(),
                "zx" to "1",
                "fx" to "1",
                "wz" to "0",
                "btnQry" to "检索",
            ),
        )
        if (QingguoLoginCodec.looksLikeLogin(html)) throw QingguoAuthExpired()
        val rows = HtmlTables.rows(html)
        if (rows.isEmpty()) throw QingguoProtocolError("成绩页没有表格")
        return ReportParser.grades(rows)
    }

    suspend fun exams(year: Int, termZeroBased: Int): List<ExamItem> {
        val html = post(
            SchoolProfile.EXAM_DATA_PATH,
            mapOf("xn" to year.toString(), "xq" to termZeroBased.toString(), "btnQry" to "检索"),
        )
        if (QingguoLoginCodec.looksLikeLogin(html)) throw QingguoAuthExpired()
        val rows = HtmlTables.rows(html)
        if (rows.isEmpty()) return emptyList()
        return ReportParser.exams(rows)
    }

    suspend fun profile(): StudentProfile {
        val html = get(SchoolProfile.PROFILE_PATH)
        if (QingguoLoginCodec.looksLikeLogin(html)) throw QingguoAuthExpired()
        val cells = HtmlTables.rows(html).flatten()
        if (cells.isEmpty()) throw QingguoProtocolError("学籍页没有单元格")
        return ProfileCells.parse(cells)
    }

    suspend fun freeRooms(form: Map<String, String>): List<RoomItem> {
        val html = post(SchoolProfile.FREE_ROOM_DATA_PATH, form)
        if (QingguoLoginCodec.looksLikeLogin(html)) throw QingguoAuthExpired()
        return FreeRoomTable.parse(HtmlTables.rows(html))
    }

    private suspend fun get(path: String): String {
        val response = network.get(absolute(path), headers())
        if (response.status == 401 || response.status == 403) throw QingguoAuthExpired()
        return response.body
    }

    private suspend fun post(path: String, form: Map<String, String>): String {
        val body = form.entries.joinToString("&") { (key, value) -> "$key=${encode(value)}" }
        val response = network.post(absolute(path), body, headers() + ("Content-Type" to "application/x-www-form-urlencoded"))
        if (response.status == 401 || response.status == 403) throw QingguoAuthExpired()
        return response.body
    }

    private fun headers(): Map<String, String> = buildMap {
        put("User-Agent", "Mozilla/5.0 LightZCore")
        val cookie = cookieHeader()
        if (cookie.isNotEmpty()) put("Cookie", cookie)
    }

    private fun absolute(path: String): String =
        if (path.startsWith("http")) path else "${SchoolProfile.JWGL_BASE}/${path.trimStart('/')}"

    private fun encode(value: String): String = buildString {
        value.encodeToByteArray().forEach { byte ->
            val code = byte.toInt() and 0xFF
            val ch = code.toChar()
            if (ch.isLetterOrDigit() || ch in "-_.~") append(ch) else append("%${code.toString(16).uppercase().padStart(2, '0')}")
        }
    }
}
