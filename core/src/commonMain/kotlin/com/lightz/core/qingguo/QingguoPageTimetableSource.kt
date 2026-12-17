package com.lightz.core.qingguo

import com.lightz.core.access.AccessRoute
import com.lightz.core.schedule.Period
import com.lightz.core.schedule.ScheduleText
import com.lightz.core.schedule.Semester
import com.lightz.core.schedule.Session
import com.lightz.core.school.SchoolProfile
import com.lightz.core.service.TimetableSource
import com.lightz.core.storage.AuthenticatedPage
import com.lightz.core.sync.CoreError
import kotlinx.datetime.Clock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn

class QingguoPageTimetableSource(
    private val page: AuthenticatedPage,
    route: AccessRoute,
    private val today: () -> LocalDate = { Clock.System.todayIn(TimeZone.of("Asia/Shanghai")) },
    private val expectedAccount: String? = null,
) : TimetableSource {
    override val sourceKey: String = QingguoSession.SOURCE

    private val host = when (route) {
        AccessRoute.CAMPUS -> SchoolProfile.JWGL_BASE
        AccessRoute.WEBVPN -> SchoolProfile.WEBVPN_BASE
    }.removePrefix("https://")

    /** 标识当前官方会话的账号，以供本机缓存依账号隔离。 */
    suspend fun verifyAccount(): String {
        requireAcademicHost()
        val rawHome = page.fetch(SchoolProfile.HOME_PATH)
        val home = rawHome?.let(::acceptResponse)
        val account = rawHome?.let(AccountDiscovery::find)
            ?: home?.let(AccountDiscovery::find)
            ?: page.fetch(SchoolProfile.PROFILE_PATH)?.let(::accountFromProfile)
            ?: throw CoreError.ReLoginRequired("请先进入已登录的教务页面")
        requireAcademicHost()
        if (expectedAccount != null && expectedAccount != account) {
            throw CoreError.ReLoginRequired("教务账号已变更，请重新连接")
        }
        return account
    }

    override suspend fun fetchSemesters(): List<Semester> {
        val account = verifyAccount()
        val date = today()
        return QingguoTerms.semesters(QingguoTerms.forAccount(account, today = date), date)
    }

    override suspend fun fetchTimetable(semesterId: Int): Pair<List<Session>, List<Period>> {
        val term = QingguoTerm.fromId(semesterId)
        if (term.term !in 1..2 || term.year !in 2000..2100) throw CoreError.Parse("无效学期")
        val account = verifyAccount()
        val query = KingoDes.encodeBase64("xn=${term.year}&xq=${term.term - 1}&xh=$account".encodeToByteArray())
            .replace("+", "%2B").replace("/", "%2F").replace("=", "%3D")
        val html = page.fetch("${SchoolProfile.TIMETABLE_PATH}?params=$query")?.let(::acceptResponse)
            ?: throw CoreError.Network("教务课表暂不可读取")
        validateField(html, "xn", term.year.toString())
        validateField(html, "xq_m", (term.term - 1).toString())
        validateField(html, "xh", account)
        val courses = QingguoTimetableParser.parseConfirmed(html)
            ?: throw CoreError.Parse("未识别到有效课表，保留已有缓存")
        val periods = SchoolProfile.PERIODS.associateBy { it.indexNo }
        val sessions = courses.flatMapIndexed { index, course ->
            val start = periods[course.startUnit] ?: throw CoreError.Parse("无法识别课程节次")
            val end = periods[course.endUnit] ?: throw CoreError.Parse("无法识别课程节次")
            course.weeks.map { week ->
                Session(
                    id = "qingguo:$semesterId:$index:$week",
                    semesterId = semesterId,
                    source = sourceKey,
                    courseCode = course.name,
                    courseName = course.name,
                    weekIndex = week,
                    weekday = course.weekday,
                    startUnit = course.startUnit,
                    endUnit = course.endUnit,
                    date = null,
                    startTime = start.startText,
                    endTime = end.endText,
                    teacherName = course.teacher,
                    roomText = ScheduleText.tidyPlace(course.room),
                    campusText = null,
                    color = null,
                )
            }
        }
        if (verifyAccount() != account) throw CoreError.ReLoginRequired("教务账号已变更，请重新连接")
        return sessions to SchoolProfile.PERIODS
    }

    private fun accountFromProfile(html: String): String? {
        val profile = ProfileCells.parse(HtmlTables.rows(acceptResponse(html)).flatten())
        return profile.studentId.takeIf(accountFormat::matches)
    }

    private fun requireAcademicHost() {
        if (!page.landedOnHost(host)) throw CoreError.ReLoginRequired("请先进入已登录的教务页面")
    }

    private fun acceptResponse(html: String): String {
        requireAcademicHost()
        if (html.length > MAX_PAGE_CHARS) throw CoreError.Parse()
        if (QingguoLoginCodec.looksLikeLogin(html) || passwordField.containsMatchIn(html)) {
            throw CoreError.ReLoginRequired()
        }
        return html.replace(inertMarkup, "")
    }

    private fun validateField(html: String, field: String, expected: String) {
        inputFields.findAll(html).forEach { input ->
            val attributes = inputAttributes.findAll(input.value).associate { attribute ->
                val name = attribute.groupValues[1].lowercase()
                name to attribute.groupValues.drop(2).firstOrNull(String::isNotEmpty).orEmpty()
            }
            if (attributes["id"] == field || attributes["name"] == field) {
                val value = attributes["value"]
                if (!value.isNullOrEmpty() && value != expected) throw CoreError.Parse("教务页面与请求不匹配")
            }
        }
    }

    private companion object {
        const val MAX_PAGE_CHARS = 1_048_576
        val accountFormat = Regex("[0-9]{10,14}")
        val passwordField = Regex("""(?i)<input\b[^>]*\btype\s*=\s*['"]?password\b""")
        val inertMarkup = Regex("""(?is)<!--.*?-->|<(script|style|template)\b[^>]*>.*?</\1\s*>""")
        val inputFields = Regex("(?i)<input\\b[^>]*>")
        val inputAttributes = Regex("""([A-Za-z0-9_-]+)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+))""")
    }
}
