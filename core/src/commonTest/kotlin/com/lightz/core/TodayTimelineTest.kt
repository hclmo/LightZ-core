package com.lightz.core

import com.lightz.core.agenda.TodayTimeline
import com.lightz.core.focus.FocusRecord
import com.lightz.core.focus.Phase
import com.lightz.core.schedule.Period
import com.lightz.core.schedule.Session
import kotlin.test.*

class TodayTimelineTest {

    private val periods = listOf(
        Period(1, "第1节", 800, 845, "MORNING", 1),
        Period(2, "第2节", 855, 940, "MORNING", 1),
        Period(3, "第3节", 1010, 1055, "MORNING", 2),
        Period(4, "第4节", 1105, 1150, "MORNING", 2),
    )

    @Test
    fun clock() {
        assertEquals("08:00", TodayTimeline.clock(480))
        assertEquals("23:59", TodayTimeline.clock(1439))
    }

    @Test
    fun duration() {
        assertEquals("25 分钟", TodayTimeline.duration(25))
        assertEquals("1 小时", TodayTimeline.duration(60))
        assertEquals("1 小时 30 分钟", TodayTimeline.duration(90))
        assertEquals("不足 1 分钟", TodayTimeline.duration(0))
    }

    @Test
    fun minuteOf() {
        assertEquals(480, TodayTimeline.minuteOf("08:00"))
        assertNull(TodayTimeline.minuteOf("25:00"))
        assertNull(TodayTimeline.minuteOf(null))
    }

    @Test
    fun build_courses() {
        val sessions = listOf(
            Session("s1", 1, "eas", "CS101", "高数", 1, 1, 1, 2, null, null, null, "张三", "南2 206", null, null),
            Session("s2", 1, "eas", "CS102", "英语", 1, 1, 3, 4, null, null, null, "李四", "南3 301", null, null),
        )
        val entries = TodayTimeline.build(sessions, periods, emptyList(), 500, 480)
        assertEquals(2, entries.size)
        assertEquals("高数", entries[0].title)
        assertEquals("08:00", TodayTimeline.clock(entries[0].startMin))
        assertEquals("09:40", TodayTimeline.clock(entries[0].endMin))
        assertEquals("英语", entries[1].title)
    }

    @Test
    fun build_mergesFocus() {
        val sessions = listOf(
            Session("s1", 1, "eas", "CS101", "高数", 1, 1, 1, 2, null, null, null, "张三", "南2 206", null, null),
        )
        val focuses = listOf(
            FocusRecord(1, 1, "自习", Phase.FOCUS, 0, 1500_000, 1500, true),
        )
        val entries = TodayTimeline.build(sessions, periods, focuses, 500, 0)
        assertEquals(2, entries.size)
        assertTrue(entries.any { it.title == "自习" })
    }
}
