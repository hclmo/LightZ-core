package com.lightz.core

import com.lightz.core.schedule.Period
import com.lightz.core.schedule.Session
import com.lightz.core.widgets.WidgetSchedule
import com.lightz.core.widgets.WidgetCourseState
import kotlinx.datetime.LocalDate
import kotlin.test.*

class WidgetScheduleTest {

    private val periods = listOf(
        Period(1, "第1节", 800, 845, "MORNING", 1),
        Period(2, "第2节", 855, 940, "MORNING", 1),
        Period(3, "第3节", 1010, 1055, "MORNING", 2),
        Period(4, "第4节", 1105, 1150, "MORNING", 2),
        Period(5, "第5节", 1400, 1445, "AFTERNOON", 3),
        Period(6, "第6节", 1455, 1540, "AFTERNOON", 3),
        Period(7, "第7节", 1600, 1645, "AFTERNOON", 4),
        Period(8, "第8节", 1655, 1740, "AFTERNOON", 4),
        Period(9, "第9节", 1900, 1945, "EVENING", 5),
        Period(10, "第10节", 1955, 2040, "EVENING", 5),
    )

    private fun courseSession(name: String, startUnit: Int, endUnit: Int, room: String = "南2 206") =
        Session("s1", 1, "eas", "CS101", name, 1, 1, startUnit, endUnit, null, null, null, "张三", room, null, null)

    @Test
    fun clock_formats() {
        assertEquals("08:00", WidgetSchedule.clock(480))
        assertEquals("10:00", WidgetSchedule.clock(600))
        assertEquals("23:59", WidgetSchedule.clock(1439))
        assertEquals("00:00", WidgetSchedule.clock(0))
    }

    @Test
    fun dateHeader() {
        assertEquals("今天 9.29 周二", WidgetSchedule.dateHeader("今天", LocalDate(2026, 9, 29)))
        assertEquals("明天 9.30 周三", WidgetSchedule.dateHeader("明天", LocalDate(2026, 9, 30)))
    }

    @Test
    fun weekLabel() {
        assertEquals("第 5 周", WidgetSchedule.weekLabel(5))
        assertEquals("", WidgetSchedule.weekLabel(null))
        assertEquals("", WidgetSchedule.weekLabel(0))
    }

    @Test
    fun toCourse_usesPeriodTimes() {
        val c = WidgetSchedule.toCourse(courseSession("大学物理", 3, 4), periods)!!
        assertEquals("大学物理", c.name)
        assertEquals("10:10", c.startText)
        assertEquals("11:50", c.endText)
        assertEquals("南2 206", c.place)
    }

    @Test
    fun toCourse_tidyPlace() {
        val c = WidgetSchedule.toCourse(courseSession("大学物理", 1, 2, "南2_206"), periods)!!
        assertEquals("南2 206", c.place)
    }

    @Test
    fun minuteOf_parses() {
        assertEquals(480, WidgetSchedule.minuteOf("08:00"))
        assertEquals(480, WidgetSchedule.minuteOf("8:00"))
        assertNull(WidgetSchedule.minuteOf("25:00"))
        assertNull(WidgetSchedule.minuteOf("abc"))
        assertNull(WidgetSchedule.minuteOf(null))
    }

    @Test
    fun state_notSynced() {
        assertEquals(WidgetCourseState.NOT_SYNCED, WidgetSchedule.state(false, 1, emptyList(), 0))
    }

    @Test
    fun state_vacation() {
        assertEquals(WidgetCourseState.VACATION, WidgetSchedule.state(true, null, emptyList(), 0))
    }

    @Test
    fun state_hasCourse() {
        val today = listOf(WidgetSchedule.toCourse(courseSession("高数", 1, 2), periods)!!)
        assertEquals(WidgetCourseState.HAS_COURSE, WidgetSchedule.state(true, 1, today, 500))
    }

    @Test
    fun state_finishedToday() {
        val today = listOf(WidgetSchedule.toCourse(courseSession("高数", 1, 2), periods)!!)
        assertEquals(WidgetCourseState.FINISHED_TODAY, WidgetSchedule.state(true, 1, today, 600))
    }

    @Test
    fun state_noCourseToday() {
        assertEquals(WidgetCourseState.NO_COURSE_TODAY, WidgetSchedule.state(true, 1, emptyList(), 0))
    }

    @Test
    fun twoDayPlan_normal() {
        val today = listOf(
            WidgetSchedule.toCourse(courseSession("高数", 1, 2), periods)!!,
            WidgetSchedule.toCourse(courseSession("英语", 3, 4), periods)!!,
        )
        val tomorrow = listOf(WidgetSchedule.toCourse(courseSession("物理", 1, 2), periods)!!)
        val plan = WidgetSchedule.twoDayPlan(
            hasSchedule = true,
            week = 5,
            todayDate = LocalDate(2026, 9, 29),
            tomorrowDate = LocalDate(2026, 9, 30),
            today = today,
            tomorrow = tomorrow,
            nowMin = 500,
            maxRows = 2,
        )
        assertEquals("第 5 周", plan.week)
        assertFalse(plan.hasOverlay)
        assertEquals(2, plan.today.rows.size)
        assertEquals("剩余 2 节", plan.today.footer)
        assertEquals("共有 1 节", plan.tomorrow.footer)
    }

    @Test
    fun twoDayPlan_notSynced() {
        val plan = WidgetSchedule.twoDayPlan(false, null, LocalDate(2026, 9, 29), LocalDate(2026, 9, 30), emptyList(), emptyList(), 0, 2)
        assertTrue(plan.hasOverlay)
        assertEquals("还没有课表数据", plan.overlayTitle)
    }

    @Test
    fun twoDayPlan_vacation() {
        val plan = WidgetSchedule.twoDayPlan(true, null, LocalDate(2026, 9, 29), LocalDate(2026, 9, 30), emptyList(), emptyList(), 0, 2)
        assertTrue(plan.hasOverlay)
        assertEquals("假期中", plan.overlayTitle)
    }

    @Test
    fun nextClassPlan_todayRemaining() {
        val today = listOf(
            WidgetSchedule.toCourse(courseSession("高数", 1, 2), periods)!!,
            WidgetSchedule.toCourse(courseSession("英语", 3, 4), periods)!!,
        )
        val plan = WidgetSchedule.nextClassPlan(true, 5, today, emptyList(), 500, 1)
        assertTrue(plan.hasCourse)
        assertEquals("今天 · 第 5 周", plan.header)
        assertEquals(2, plan.remaining)
        assertEquals("高数", plan.name)
    }

    @Test
    fun nextClassPlan_tomorrow() {
        val tomorrow = listOf(WidgetSchedule.toCourse(courseSession("物理", 1, 2), periods)!!)
        val plan = WidgetSchedule.nextClassPlan(true, 5, emptyList(), tomorrow, 500, 1)
        assertTrue(plan.hasCourse)
        assertEquals("明日预告 · 第 5 周", plan.header)
        assertEquals("物理", plan.name)
    }

    @Test
    fun nextClassPlan_none() {
        val plan = WidgetSchedule.nextClassPlan(true, 5, emptyList(), emptyList(), 500, 1)
        assertTrue(plan.isStatus)
        assertEquals("无课程", plan.statusTitle)
    }

    @Test
    fun nextBoundaryMillis() {
        val today = listOf(WidgetSchedule.toCourse(courseSession("高数", 1, 2), periods)!!)
        val boundary = WidgetSchedule.nextBoundaryMillis(today, 500, 1_000_000L)
        assertNotNull(boundary)
        assertTrue(boundary > 1_000_000L)
    }

    @Test
    fun columnRows() {
        assertEquals(2, WidgetSchedule.columnRows(195))
        assertEquals(1, WidgetSchedule.columnRows(100))
    }

    @Test
    fun rowDetail() {
        assertEquals(WidgetSchedule.RowDetail.FULL, WidgetSchedule.rowDetail(148))
        assertEquals(WidgetSchedule.RowDetail.NAME, WidgetSchedule.rowDetail(100))
    }
}
