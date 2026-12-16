package com.lightz.core

import com.lightz.core.qingguo.QingguoSession
import com.lightz.core.storage.NetworkClient
import com.lightz.core.storage.NetworkResponse
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class QingguoSessionTest {
    @Test
    fun passwordLoginThenTimetableUsesCookie() = runTest {
        val fake = FakeNet()
        val session = QingguoSession(fake)
        session.login("demo", "secret1")
        assertTrue(session.loggedIn())
        val sessions = session.fetchTimetable(20251)
        assertEquals(1, sessions.size)
        assertEquals("合成课程", sessions[0].courseName)
        assertEquals("08:00", sessions[0].startTime)
        assertTrue(fake.calls.any { it.contains("JSESSIONID=abc") })
    }
}

private class FakeNet : NetworkClient {
    val calls = mutableListOf<String>()
    override suspend fun get(url: String, headers: Map<String, String>): NetworkResponse {
        calls += url + " " + headers["Cookie"].orEmpty()
        val body = when {
            url.contains("login.action") -> """var _sessionid = "ABCDEF0123";"""
            url.contains("getTempDeskey") -> "key"
            url.contains("getTempNowtime") -> "1700000000000"
            url.contains("xskcb") -> """
                <table id="mytable"><tr><td class="td1">1</td>
                <td class="td"><div style="padding-bottom:5px"><font style="font-weight:bolder">合成课程</font><br>教师甲<br>1周[1-2节]<br>教三 101</div></td>
                </tr></table>
            """.trimIndent()
            else -> ""
        }
        return NetworkResponse(200, body, mapOf("Set-Cookie" to "JSESSIONID=abc; Path=/"))
    }

    override suspend fun post(url: String, body: String, headers: Map<String, String>): NetworkResponse {
        calls += "POST $url"
        return NetworkResponse(200, """{"status":"200","message":"ok","result":"/frame/homes.action"}""", mapOf("Set-Cookie" to "JSESSIONID=abc"))
    }
}
