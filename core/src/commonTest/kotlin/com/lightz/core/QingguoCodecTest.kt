package com.lightz.core

import com.lightz.core.qingguo.KingoDes
import com.lightz.core.qingguo.QingguoLoginCodec
import com.lightz.core.qingguo.QingguoTimetableParser
import com.lightz.core.qingguo.QingguoTerms
import com.lightz.core.qingguo.ProfileCells
import com.lightz.core.qingguo.FreeRoomTable
import com.lightz.core.qingguo.AccountDiscovery
import com.lightz.core.school.SchoolProfile
import kotlinx.datetime.LocalDate
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class QingguoCodecTest {


    @OptIn(ExperimentalEncodingApi::class)
    @Test
    fun kingoDesMatchesUpstreamVectors() {
        val cases = listOf(
            Triple(
                "X3U9WVdSdGFXNDdPekV5TXpRMU5nPT0mX3A9YWJjJnJhbmRudW1iZXI9JmlzUGFzc3dvcmRQb2xpY3k9MQ==",
                "32834179289627581598814",
                "QzhCMDUwQkQyOEQ3RDBBNTcyQURCNDJEMzYxNURDQTE4MzFBMDZFRDAyQTFEOThFQzY0Qjg3RENDMzlCM0QxOEUwQzY4NDk1N0JDQzVDRTQyRTA1MTQxRTRCQjJBMDBENDNGRkVEMUQ2RjMxQjE3ODA0RTg5NzAxMDMzODk4MTlDRDIzRDU3REEzNDY3OEM3NEFDNzlBNDVCNzZBOTMwRDA2QTE5QjY0OEY0MjM2QkMyNTQ0MTFDRTlFMEQxQjI0NjA2NDE0ODY1OThBNDQwN0NGRjI1NTM0ODU4Q0RCMEM2NDk4QkZBOTk2ODg2N0EyNzMxNTg5NjBGQUU4NDI5RA==",
            ),
            Triple("aGVsbG8gd29ybGQ=", "op5nb9", "OEE5MjZCQjZCMDdCNjQ2QzkyQUFGRjZGNTUwQzc3MDk5Q0MwQzA2QkY0MkZGMDQw"),
            Triple("YQ==", "key", "MTZENzg3MEM5NjQ3NzYyQw=="),
            Triple("5Lit5paH5rWL6K+V", "12345678901234567890", "N0E3MjQ1N0IxMTkxQjY3Qw=="),
        )
        for ((dataB64, key, expected) in cases) {
            val data = Base64.decode(dataB64).decodeToString()
            assertEquals(expected, KingoDes.encrypt(data, key))
        }
        assertEquals("", KingoDes.encrypt("", "key"))
    }

    @Test
    fun md5MatchesKnownDigest() {
        assertEquals("5d41402abc4b2a76b9719d911017c592", QingguoLoginCodec.md5("hello"))
    }

    @Test
    fun loginPayloadUsesSessionAndPolicyFlags() {
        val page = """var _sessionid = "ABCDEF0123";"""
        assertEquals("ABCDEF0123", QingguoLoginCodec.sessionIdOf(page))
        val payload = QingguoLoginCodec.build("demo", "pass1!", "ABCDEF0123", "key", "1700000000")
        assertEquals("1700000000", payload.timestamp)
        assertTrue(payload.params.isNotEmpty())
        assertEquals(32, payload.token.length)
        assertTrue(QingguoLoginCodec.looksLikeLogin(page + " cas/login"))
        assertEquals("200", QingguoLoginCodec.statusOf("""{"status":"200","message":"ok","result":"/main.jsp"}"""))
    }

    @Test
    fun parserReadsOddWeeksAndRoom() {
        val html = """
            <table id="mytable">
              <tr><td>节次</td><td>星期一</td></tr>
              <tr>
                <td class="td1">1</td>
                <td class="td"><div style="padding-bottom:5px;clear:both;">
                  <font style="font-weight: bolder">合成课程</font><br>
                  示意教师<br>1,3-5 单 [1-2节]<br>科学校区 教三楼 201
                </div></td>
              </tr>
            </table>
        """.trimIndent()
        val courses = QingguoTimetableParser.parse(html)
        assertEquals(1, courses.size)
        assertEquals("合成课程", courses[0].name)
        assertEquals("示意教师", courses[0].teacher)
        assertEquals(listOf(1, 3, 5), courses[0].weeks)
        assertEquals(1, courses[0].startUnit)
        assertEquals(2, courses[0].endUnit)
        assertEquals(1, courses[0].weekday)
        assertTrue(courses[0].room!!.contains("201"))
    }

    @Test
    fun termsFollowAcademicCalendar() {
        assertEquals(20251, QingguoTerms.current(LocalDate(2025, 9, 1)).id)
        assertEquals(20251, QingguoTerms.current(LocalDate(2026, 1, 15)).id)
        assertEquals(20252, QingguoTerms.current(LocalDate(2026, 3, 1)).id)
        assertEquals(2025, SchoolProfile.enrollmentYearOf("542501010101"))
        val terms = QingguoTerms.forAccount("542501010101", today = LocalDate(2026, 10, 1))
        assertTrue(terms.all { it.year >= 2025 })
        assertFalse(QingguoTerms.semesters(terms, LocalDate(2026, 10, 1)).none { it.isCurrent })
    }

    @Test
    fun profileAndRoomsUseSyntheticCells() {
        val profile = ProfileCells.parse(listOf("学号", "542500000000", "姓名", "示意", "学院", "计算机"))
        assertEquals("542500000000", profile.studentId)
        assertEquals("示意", profile.name)
        assertEquals("计算机", profile.department)
        val rooms = FreeRoomTable.parse(listOf(listOf("教室", "容量", "A101", "40", "B202", "80")))
        assertEquals(2, rooms.size)
        assertEquals("A101", rooms[0].name)
        assertEquals("542500000000", AccountDiscovery.find("""学号：542500000000"""))
    }
}
