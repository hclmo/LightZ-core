package com.lightz.core

import com.lightz.core.gms.GmsCookie
import com.lightz.core.gms.GmsGradLesson
import com.lightz.core.gms.GmsRedact
import com.lightz.core.gms.GmsRow
import com.lightz.core.gms.GmsScheduleMapper
import com.lightz.core.gms.GmsScheduleParser
import com.lightz.core.gms.GmsTable
import com.lightz.core.gms.GmsTerm
import com.lightz.core.gms.GmsTermList
import com.lightz.core.gms.GmsTermTable
import com.lightz.core.gms.GmsWeekAlign
import com.lightz.core.gms.GmsWeekEntry
import com.lightz.core.schedule.Period
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 研究生教务纯逻辑。数据为合成课表，不含真实学号、姓名、成绩或 Cookie。
 * 行为对齐 ZZULIpocket 083df79 的 Gms* 单测（MIT）。
 */
class GmsLogicTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private fun entry(
        week: Int,
        day: Int,
        period: Int,
        name: String = "高等数学",
        code: String? = "123456_01",
        teacher: String? = "教师甲",
        room: String? = "北1201",
    ) = GmsWeekEntry(week, day, period, name, code, null, teacher, room)

    private fun lesson(weekday: Int, period: Int, name: String) = GmsGradLesson(weekday, period, name)

    @Test
    fun parseCellReadsCourseCodeAndCampusClass() {
        val coded = GmsScheduleParser.parseCell("新型传感技术及应用135505702_001[10-17周]教师甲[北1301]")!!
        assertEquals("新型传感技术及应用", coded.courseName)
        assertEquals("135505702_001", coded.courseCode)
        assertNull(coded.className)
        assertEquals("10-17周", coded.weekText)
        assertEquals("教师甲", coded.teacher)
        assertEquals("北1301", coded.room)
        assertFalse(coded.selective)

        val campus = GmsScheduleParser.parseCell("数值分析主校区数值分析4班[2-17周]教师乙[北1204]")!!
        assertEquals("数值分析", campus.courseName)
        assertNull(campus.courseCode)
        assertEquals("主校区数值分析4班", campus.className)

        val politics = GmsScheduleParser.parseCell("自然辩证法概论主校区政治20班[7-10周]教师丙[南4201]")!!
        assertEquals("自然辩证法概论", politics.courseName)
        assertEquals("主校区政治20班", politics.className)
        assertEquals("南4201", politics.room)

        val selective = GmsScheduleParser.parseCell("新型传感技术及应用135505702_001[10-17周]教师甲[北1301]##")!!
        assertTrue(selective.selective)
        assertEquals("新型传感技术及应用", selective.courseName)

        assertNull(GmsScheduleParser.parseCell(null))
        assertNull(GmsScheduleParser.parseCell(""))
        assertNull(GmsScheduleParser.parseCell("一点方括号都没有的文本"))
    }

    @Test
    fun parseWeeksExpandsRangesAndSingleWeeks() {
        assertEquals(listOf(10..17), GmsScheduleParser.parseWeeks("10-17周"))
        assertEquals(listOf(7..7), GmsScheduleParser.parseWeeks("7周"))
        assertEquals(listOf(2..17), GmsScheduleParser.parseWeeks("2-17周[连续],第7节,第8节"))
        assertNull(GmsScheduleParser.parseWeeks(null))
        assertNull(GmsScheduleParser.parseWeeks("没有周字的文本"))
    }

    @Test
    fun syntheticGridExpandsAndDropsPlaceholderRows() {
        val table = json.decodeFromString(GmsTermTable.serializer(), syntheticTable)
        val lessons = GmsTable.rowsToLessons(table.rows)
        assertEquals(18, lessons.size)
        assertEquals(
            setOf("新型传感技术及应用", "计量科学与技术", "自然辩证法概论", "研究生学术论文写作指导", "数值分析"),
            lessons.map { it.courseName }.toSet(),
        )
        val sensor = lessons.filter { it.courseName == "新型传感技术及应用" }
        assertEquals(setOf(1, 2, 3, 4), sensor.map { it.period }.toSet())
        sensor.forEach {
            assertEquals(1, it.weekday)
            assertEquals(listOf(10..17), it.weeks)
            assertEquals("135505702_001", it.courseCode)
        }
        val analysis = lessons.filter { it.courseName == "数值分析" }
        assertEquals(2, analysis.size)
        analysis.forEach {
            assertNull(it.courseCode)
            assertEquals("主校区数值分析4班", it.className)
            assertEquals(listOf(2..17), it.weeks)
        }
        assertTrue(
            GmsTable.rowsToLessons(
                listOf(GmsRow(jcid = "99", mc = "无节次", z1 = "数值分析主校区数值分析4班[2-17周]教师戊[北1204]")),
            ).isEmpty(),
        )
        val entries = GmsTable.expandWeeks(lessons)
        assertEquals(128, entries.size)
        val week10 = entries.filter { it.weekIndex == 10 && it.weekday == 1 }
        assertEquals(6, week10.size)
        assertEquals(4, week10.count { it.courseName == "新型传感技术及应用" })
        assertTrue(entries.none { it.weekIndex == 16 && it.courseName == "研究生学术论文写作指导" })
    }

    @Test
    fun termListAndRouteEncodingStayStable() {
        val terms = json.decodeFromString(
            GmsTermList.serializer(),
            """{"termcode":[
                {"value":"20261","text":"2026-2027第一学期","selected":true},
                {"value":"20262","text":"2026-2027第二学期","selected":false}]}""",
        ).termcode
        assertEquals("20261", terms[0].value)
        assertTrue(terms[0].selected)
        val guid = "deadbeef-1234-4567-89ab-cdef01234567"
        assertEquals(
            "TXlIZWFydFdpbGxHb09ucHlnbC94c2tiY3gvbG9hZEtiI2RlYWRiZWVmLTEyMzQtNDU2Ny04OWFiLWNkZWYwMTIzNDU2Nw__",
            GmsTable.encodeRoute("pygl/xskbcx/loadKb", guid),
        )
        assertEquals(
            "TXlIZWFydFdpbGxHb09ucHlnbC94c2tiY3gva2JjeF9kcm9wI2RlYWRiZWVmLTEyMzQtNDU2Ny04OWFiLWNkZWYwMTIzNDU2Nw__",
            GmsTable.encodeRoute("pygl/xskbcx/kbcx_drop", guid),
        )
    }

    @Test
    fun mapperMergesRunsAndBuildsSemester() {
        val merged = GmsScheduleMapper.toSessions(listOf(entry(7, 1, 1), entry(7, 1, 2)))
        assertEquals(1, merged.size)
        assertEquals(1, merged[0].startUnit)
        assertEquals(2, merged[0].endUnit)
        assertEquals("教师甲", merged[0].teacherName)

        val split = GmsScheduleMapper.toSessions(listOf(entry(7, 1, 1), entry(7, 1, 3)))
        assertEquals(listOf(1, 3), split.map { it.startUnit })

        val distinct = GmsScheduleMapper.toSessions(
            listOf(
                entry(7, 1, 1, name = "高等数学", code = "111_01"),
                entry(7, 1, 2, name = "数值分析", code = "222_01"),
            ),
        )
        assertEquals(setOf("111_01", "222_01"), distinct.map { it.courseCode }.toSet())

        val unnamed = GmsScheduleMapper.toSessions(listOf(entry(7, 2, 5, name = "政治课", code = null)))
        assertEquals("政治课", unnamed.single().courseCode)
        assertEquals("政治课", GmsScheduleMapper.toCourses(unnamed).single().nameZh)

        val course = GmsScheduleMapper.toCourses(
            GmsScheduleMapper.toSessions(listOf(entry(7, 1, 1), entry(7, 1, 2), entry(7, 3, 5))),
        ).single()
        assertEquals(2, course.sessions.size)
        assertEquals(listOf("北1201"), course.roomTexts)

        val periods = listOf(
            Period(1, "第1节", 800, 845, "MORNING", 1),
            Period(2, "第2节", 855, 940, "MORNING", 2),
        )
        val timed = GmsScheduleMapper.toSessions(listOf(entry(7, 1, 1), entry(7, 1, 2)), periods).single()
        assertEquals("08:00", timed.startTime)
        assertEquals("09:40", timed.endTime)

        val defaults = GmsScheduleMapper.defaultPeriods()
        assertEquals(10, defaults.size)
        assertEquals("08:00", defaults[0].startText)
        assertEquals("20:40", defaults[9].endText)

        val today = LocalDate(2026, 10, 18)
        val entries = (10..17).flatMap { week ->
            buildList {
                add(entry(week, 1, 1))
                if (week == 12) add(entry(week, 2, 3, name = "数值分析", code = "222_01"))
            }
        }
        val current = listOf(lesson(1, 1, "高等数学"), lesson(2, 3, "数值分析"))
        val semester = GmsScheduleMapper.toSemester(
            GmsTerm(value = "20261", text = "2026-2027-1", selected = true),
            entries,
            current,
            today,
        )
        assertEquals(10, semester.firstWeek)
        assertEquals(17, semester.lastWeek)
        assertEquals(GmsWeekAlign.weekOneMonday(today, 12), semester.startDate)
        assertEquals(12, GmsWeekAlign.currentWeekIndex(entries, current))

        val emptyCurrent = GmsScheduleMapper.toSemester(
            GmsTerm(value = "20261", text = "研究生课表"),
            listOf(entry(3, 1, 1)),
            emptyList(),
            today,
        )
        assertEquals(listOf(3), emptyCurrent.weekIndices)
        assertNull(emptyCurrent.startDate)
    }

    @Test
    fun weekAlignGuessesOnlyWhenUnique() {
        val term = listOf(
            entry(6, 1, 1, "高等数学"),
            entry(7, 1, 1, "高等数学"),
            entry(7, 2, 3, "数值分析"),
            entry(8, 1, 1, "高等数学"),
        )
        val today = listOf(lesson(1, 1, "高等数学"), lesson(2, 3, "数值分析"))
        assertEquals(7, GmsWeekAlign.currentWeekIndex(term, today))

        val overlap = listOf(
            entry(3, 1, 1, "高等数学"),
            entry(4, 1, 1, "高等数学"),
            entry(4, 2, 3, "数值分析"),
        )
        assertEquals(4, GmsWeekAlign.currentWeekIndex(overlap, today))
        assertNull(GmsWeekAlign.currentWeekIndex(term, listOf(lesson(5, 9, "体育"))))
        assertNull(GmsWeekAlign.currentWeekIndex(term, emptyList()))
        assertNull(GmsWeekAlign.currentWeekIndex(emptyList(), listOf(lesson(1, 1, "高等数学"))))

        val saturday = LocalDate(2026, 10, 17)
        assertEquals(LocalDate(2026, 10, 12), GmsWeekAlign.weekOneMonday(saturday, 1))
        assertEquals(LocalDate(2026, 10, 5), GmsWeekAlign.weekOneMonday(saturday, 2))
        assertEquals(LocalDate(2026, 9, 7), GmsWeekAlign.weekOneMonday(saturday, 6))
        assertEquals(LocalDate(2026, 10, 12), GmsWeekAlign.weekOneMonday(LocalDate(2026, 10, 18), 1))
        assertEquals(LocalDate(2026, 10, 12), GmsWeekAlign.weekOneMonday(saturday, 0))
        assertEquals(GmsWeekAlign.key(1, 2, "高等数学"), GmsWeekAlign.key(1, 2, "  高等数学 "))

        val ambiguous = listOf(
            entry(6, 1, 1, "高等数学"),
            entry(7, 1, 1, "高等数学"),
            entry(7, 2, 3, "数值分析"),
            entry(10, 1, 1, "高等数学"),
            entry(10, 2, 3, "数值分析"),
            entry(10, 3, 5, "机器学习"),
        )
        val unique = GmsWeekAlign.guess(ambiguous, today)
        assertEquals(7, unique.week)
        assertTrue(unique.unique)
        assertEquals(7, unique.anchoredWeekOrNull())

        val identical = (1..19).map { entry(it, 1, 1, "高等数学") }
        val tied = GmsWeekAlign.guess(identical, listOf(lesson(1, 1, "高等数学")))
        assertNull(tied.week)
        assertFalse(tied.unique)
        assertNull(tied.anchoredWeekOrNull())

        val weekOne = LocalDate(2026, 9, 7)
        assertEquals(1, GmsWeekAlign.weekIndexAt(weekOne, LocalDate(2026, 9, 7)))
        assertEquals(1, GmsWeekAlign.weekIndexAt(weekOne, LocalDate(2026, 9, 13)))
        assertEquals(2, GmsWeekAlign.weekIndexAt(weekOne, LocalDate(2026, 9, 14)))
        assertEquals(7, GmsWeekAlign.weekIndexAt(weekOne, LocalDate(2026, 10, 19)))
        assertEquals(8, GmsWeekAlign.weekIndexAt(weekOne, LocalDate(2026, 10, 26)))
        val anchorDay = LocalDate(2026, 10, 19)
        for (week in 1..19) {
            assertEquals(week, GmsWeekAlign.weekIndexAt(GmsWeekAlign.weekOneMonday(anchorDay, week), anchorDay))
        }
    }

    @Test
    fun cookieHeaderRoundTripsAndRejectsNonGuid() {
        val parsed = GmsCookie.parse("JSESSIONID=ABC123; route=1a2b; _csrf=xyz")
        assertEquals(3, parsed.size)
        assertEquals("ABC123", parsed["JSESSIONID"])
        assertEquals("abc=def==", GmsCookie.parse("token=abc=def==")["token"])
        assertTrue(GmsCookie.parse(null).isEmpty())
        assertTrue(GmsCookie.parse("   ").isEmpty())
        assertTrue(GmsCookie.parse("; ; ;;").isEmpty())
        assertTrue(GmsCookie.parse("novalue").isEmpty())
        assertTrue(GmsCookie.parse("=onlyvalue").isEmpty())
        val cookies = mapOf("a" to "1", "b" to "2")
        assertEquals(cookies, GmsCookie.parse(GmsCookie.join(cookies)))
        val guid = "01234567-89ab-cdef-0123-456789abcdef"
        assertEquals(guid, GmsCookie.guidOf(GmsCookie.parse("cn_com_southsoft_gmis_stu=$guid; route=1a2b")))
        assertNull(GmsCookie.guidOf(GmsCookie.parse("cn_com_southsoft_gmis_stu=not-a-uuid")))
        assertNull(GmsCookie.guidOf(emptyMap()))
    }

    @Test
    fun redactMasksSecretsButKeepsModulePath() {
        val body = "username=540000000000&password=synthetic-secret&identityType=1&kblx=xs&termcode=20261"
        val masked = GmsRedact.body(body)
        assertFalse(masked.contains("synthetic-secret"))
        assertFalse(masked.contains("540000000000"))
        assertTrue(masked.contains("username=***"))
        assertTrue(masked.contains("password=***"))
        assertTrue(masked.contains("kblx=xs"))
        assertTrue(masked.contains("termcode=20261"))

        val jsonBody = """{"password":"synthetic-secret","token":"abcdef","userToken":"tok-123","kblx":"xs"}"""
        val jsonMasked = GmsRedact.body(jsonBody)
        assertFalse(jsonMasked.contains("synthetic-secret"))
        assertFalse(jsonMasked.contains("tok-123"))
        assertTrue(jsonMasked.contains("xs"))

        val longMasked = GmsRedact.body("note=540000000000789 tail=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA")
        assertFalse(longMasked.contains("540000000000789"))
        assertFalse(longMasked.contains("AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"))

        val guid = "3f2b9c1e-4d5a-4b6c-8e7f-0a1b2c3d4e5f"
        val route = GmsTable.encodeRoute("pygl/xskbcx/loadKb", guid)
        val path = GmsRedact.path("https://gms.example.edu/stu/$route")
        assertFalse(path.contains(guid))
        assertFalse(path.contains(route))
        assertTrue(path.contains("pygl/xskbcx/loadKb"))
        assertTrue(path.startsWith("/stu/"))

        val url = GmsRedact.url("https://gms.example.edu/stu/$route?termcode=20261&ticket=ST-123")
        assertFalse(url.contains(guid))
        assertFalse(url.contains("ST-123"))
        assertFalse(url.contains("20261"))
        assertTrue(url.contains("termcode=*"))
        assertTrue(url.contains("loadKb"))

        assertEquals("/stu/index", GmsRedact.path("https://gms.example.edu/stu/index"))
        assertEquals("/cas/a/login", GmsRedact.path("/cas/a/login?service=x"))
        val unknown = GmsRedact.path("https://gms.example.edu/stu/abcdefghijklmnopqrstuvwxyz012345")
        assertFalse(unknown.contains("abcdefghijklmnopqrstuvwxyz012345"))
    }

    private val syntheticTable = """
        {"rows":[
          {"jcid":"1","mc":"第1节","z1":"新型传感技术及应用135505702_001[10-17周]教师甲[北1301]","z3":"计量科学与技术135505602_002[10-17周]教师乙[北1303]"},
          {"jcid":"2","mc":"第2节","z1":"新型传感技术及应用135505702_001[10-17周]教师甲[北1301]","z3":"计量科学与技术135505602_002[10-17周]教师乙[北1303]"},
          {"jcid":"3","mc":"第3节","z1":"新型传感技术及应用135505702_001[10-17周]教师甲[北1301]","z3":"计量科学与技术135505602_002[10-17周]教师乙[北1303]"},
          {"jcid":"4","mc":"第4节","z1":"新型传感技术及应用135505702_001[10-17周]教师甲[北1301]","z3":"计量科学与技术135505602_002[10-17周]教师乙[北1303]"},
          {"jcid":"5","mc":"第5节","z2":"自然辩证法概论主校区政治20班[7-10周]教师丙[南4201]","z7":"研究生学术论文写作指导135606501_002[2-5周]教师丁[北4101]"},
          {"jcid":"6","mc":"第6节","z2":"自然辩证法概论主校区政治20班[7-10周]教师丙[南4201]","z7":"研究生学术论文写作指导135606501_002[2-5周]教师丁[北4101]"},
          {"jcid":"7","mc":"第7节","z1":"数值分析主校区数值分析4班[2-17周]教师戊[北1204]","z2":"自然辩证法概论主校区政治20班[7-10周]教师丙[南4201]","z7":"研究生学术论文写作指导135606501_002[2-5周]教师丁[北4101]"},
          {"jcid":"8","mc":"第8节","z1":"数值分析主校区数值分析4班[2-17周]教师戊[北1204]","z2":"自然辩证法概论主校区政治20班[7-10周]教师丙[南4201]","z7":"研究生学术论文写作指导135606501_002[2-5周]教师丁[北4101]"},
          {"jcid":"9","mc":"第9节"},
          {"jcid":"10","mc":"第10节"},
          {"jcid":"99","mc":"无节次"}
        ]}
    """.trimIndent()
}
