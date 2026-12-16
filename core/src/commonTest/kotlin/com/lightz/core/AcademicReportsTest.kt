package com.lightz.core

import com.lightz.core.qingguo.QingguoTerm
import com.lightz.core.reports.AcademicReports
import com.lightz.core.school.SchoolProfile
import com.lightz.core.storage.AuthenticatedPage
import com.lightz.core.sync.CoreError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class AcademicReportsTest {
    @Test
    fun readsTypedProfileAndGradeGroupsFromTheSamePageSession() = runTest {
        val page = FakePage(
            profileHtml = profile,
            reportHtml = table("""
                <tr><th>学年学期</th><th>课程名称</th><th>学分</th><th>成绩</th></tr>
                <tr><td>2026-2027学年第一学期</td><td>合成课程</td><td>2</td><td>合格</td></tr>
            """),
        )
        val reports = AcademicReports(page)
        assertEquals("合成学生", reports.profile().name)
        val grade = reports.grades().single()
        assertEquals("2026-2027 第一学期", grade.term)
        assertEquals("合格", grade.items.single().total)
        assertEquals("2026", page.form["rxnj"])
        assertEquals(listOf(SchoolProfile.PROFILE_PATH, SchoolProfile.PROFILE_PATH, SchoolProfile.GRADE_DATA_PATH), page.paths)
    }

    @Test
    fun usesZeroBasedExamTermAndDistinguishesExplicitlyEmptyFromMalformed() = runTest {
        val header = "<tr><th>课程名称</th><th>考试时间</th><th>考试地点</th><th>座位号</th></tr>"
        val page = FakePage(reportHtml = table(header + "<tr><td>合成课程</td><td>合成时间</td><td>合成场地</td><td>1</td></tr>"))
        val reports = AcademicReports(page)
        val term = QingguoTerm(2026, 2)
        assertEquals("合成场地", reports.exams(term).single().place)
        assertEquals("1", page.form["xq"])
        assertEquals(SchoolProfile.EXAM_DATA_PATH, page.paths.single())
        page.reportHtml = table(header + "<tr><td colspan=4>暂无考试安排</td></tr>")
        assertEquals(emptyList(), reports.exams(term))
        page.reportHtml = table(header)
        assertFailsWith<CoreError.Parse> { reports.exams(term) }
        page.reportHtml = table("<tr><td>结构未知</td></tr>")
        assertFailsWith<CoreError.Parse> { reports.exams(term) }
    }

    @Test
    fun refusesGradeRequestWithoutRecognizedAccount() = runTest {
        val page = FakePage(profileHtml = table("<tr><td>姓名</td><td>合成学生</td></tr>"))
        assertFailsWith<CoreError.Parse> { AcademicReports(page).grades() }
        assertEquals(listOf(SchoolProfile.PROFILE_PATH), page.paths)
    }

    @Test
    fun mapsLoginAndTransportFailuresWithoutRetainingResponseDetails() = runTest {
        val page = FakePage(profileHtml = "<form><input type='password'></form>")
        val reports = AcademicReports(page)
        assertFailsWith<CoreError.ReLoginRequired> { reports.profile() }
        page.failure = CoreError.ReLoginRequired("合成私有细节")
        assertEquals(CoreError.ReLoginRequired().message, assertFailsWith<CoreError.ReLoginRequired> { reports.profile() }.message)
        page.failure = IllegalStateException("合成私有细节")
        val network = assertFailsWith<CoreError.Network> { reports.profile() }
        assertEquals(CoreError.Network().message, network.message)
        assertNull(network.cause)
        page.failure = CancellationException()
        assertFailsWith<CancellationException> { reports.profile() }
    }

    private class FakePage(
        private val profileHtml: String? = null,
        var reportHtml: String? = null,
    ) : AuthenticatedPage {
        val paths = mutableListOf<String>()
        var form = emptyMap<String, String>()
        var failure: Exception? = null

        override suspend fun fetch(path: String): String? {
            paths += path
            failure?.let { throw it }
            return profileHtml
        }

        override suspend fun post(path: String, form: Map<String, String>): String? {
            paths += path
            this.form = form
            failure?.let { throw it }
            return reportHtml
        }

        override fun landedOnHost(host: String) = true
    }

    private companion object {
        val profile = table("<tr><td>姓名</td><td>合成学生</td><td>学号</td><td>542600000000</td></tr>")
        fun table(rows: String) = "<table>$rows</table>"
    }
}
