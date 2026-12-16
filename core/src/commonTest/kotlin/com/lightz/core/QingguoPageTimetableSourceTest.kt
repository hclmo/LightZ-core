package com.lightz.core

import com.lightz.core.access.AccessRoute
import com.lightz.core.qingguo.QingguoPageTimetableSource
import com.lightz.core.school.SchoolProfile
import com.lightz.core.storage.AuthenticatedPage
import com.lightz.core.sync.CoreError
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class QingguoPageTimetableSourceTest {
    @Test
    fun verifiesIdentityBeforeAndAfterTimetableOnBothRoutes() = runTest {
        for (route in AccessRoute.entries) {
            val host = if (route == AccessRoute.CAMPUS) campusHost else vpnHost
            val page = FakePage(host = host, table = validTable)
            val source = QingguoPageTimetableSource(page, route, today = { LocalDate(2026, 9, 7) })
            val term = source.fetchSemesters().single { it.isCurrent }
            val (sessions, periods) = source.fetchTimetable(term.id)
            assertEquals(listOf(1, 3), sessions.map { it.weekIndex })
            assertEquals(listOf("合成课程"), sessions.map { it.courseName }.distinct())
            assertEquals(SchoolProfile.PERIODS, periods)
            assertEquals(SchoolProfile.HOME_PATH, page.requests.last())
            assertEquals(3, page.requests.count { it == SchoolProfile.HOME_PATH })
            assertTrue(page.requests.all { it.startsWith('/') && !it.startsWith("//") })
        }
    }

    @Test
    fun wrongHostAndVpnPortalCannotFetchATimetable() = runTest {
        val wrongHost = FakePage(host = campusHost, table = validTable)
        assertFailsWith<CoreError.ReLoginRequired> {
            QingguoPageTimetableSource(wrongHost, AccessRoute.WEBVPN).fetchTimetable(20261)
        }
        assertTrue(wrongHost.requests.isEmpty())

        val portal = FakePage(host = vpnHost, table = validTable, home = "<h1>校园服务</h1>")
        assertFailsWith<CoreError.ReLoginRequired> {
            QingguoPageTimetableSource(portal, AccessRoute.WEBVPN).fetchTimetable(20261)
        }
        assertTrue(portal.requests.none { it.startsWith(SchoolProfile.TIMETABLE_PATH) })
    }

    @Test
    fun malformedEmptyAndWrongTermTablesAreNotSuccessfulSnapshots() = runTest {
        val badTables = listOf(
            "<html>服务维护</html>",
            "<table id='mytable'><tr><td>无数据</td></tr></table>",
            validTable.replace("1-4周 单[1-2节]", "0-4周 单[1-2节]"),
            validTable.replace("1-4周 单[1-2节]", "1-4周 单[1,3节]"),
            validTable + "<input value='2099' id='xn'>",
        )
        for (table in badTables) {
            assertFailsWith<CoreError.Parse> {
                QingguoPageTimetableSource(FakePage(table = table), AccessRoute.CAMPUS).fetchTimetable(20261)
            }
        }
    }

    @Test
    fun rejectsLoginPagesAndAccountChanges() = runTest {
        val login = FakePage(table = "<form><input type='password'></form>")
        assertFailsWith<CoreError.ReLoginRequired> {
            QingguoPageTimetableSource(login, AccessRoute.CAMPUS).fetchTimetable(20261)
        }
        val changed = FakePage(table = validTable, homeAfterTimetable = "<p>学号：000000000002</p>")
        assertFailsWith<CoreError.ReLoginRequired> {
            QingguoPageTimetableSource(changed, AccessRoute.CAMPUS).fetchTimetable(20261)
        }
        val wrongAccount = FakePage(table = validTable)
        assertFailsWith<CoreError.ReLoginRequired> {
            QingguoPageTimetableSource(wrongAccount, AccessRoute.CAMPUS, expectedAccount = "000000000002")
                .fetchTimetable(20261)
        }
        assertTrue(wrongAccount.requests.none { it.startsWith(SchoolProfile.TIMETABLE_PATH) })
    }

    private class FakePage(
        private val host: String = campusHost,
        private val table: String,
        private val home: String = "<p>学号：000000000001</p>",
        private val homeAfterTimetable: String = home,
    ) : AuthenticatedPage {
        val requests = mutableListOf<String>()
        private var fetchedTimetable = false

        override suspend fun fetch(path: String): String? {
            requests += path
            return when (path.substringBefore('?')) {
                SchoolProfile.HOME_PATH -> if (fetchedTimetable) homeAfterTimetable else home
                SchoolProfile.TIMETABLE_PATH -> {
                    fetchedTimetable = true
                    table
                }
                else -> null
            }
        }

        override suspend fun post(path: String, form: Map<String, String>): String? = error("Unexpected post")

        override fun landedOnHost(host: String) = this.host == host
    }

    private companion object {
        val campusHost = SchoolProfile.JWGL_BASE.removePrefix("https://")
        val vpnHost = SchoolProfile.WEBVPN_BASE.removePrefix("https://")
        val validTable = """
            <table id="mytable"><tr><td class="td1">1</td>
            <td class="td"><div style="padding-bottom:5px"><font style="font-weight:bolder">合成课程</font>
            <br>示例教师<br>1-4周 单[1-2节]<br>示例楼</div></td>
            </tr></table>
        """.trimIndent()
    }
}
