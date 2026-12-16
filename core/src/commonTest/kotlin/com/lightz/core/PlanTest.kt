package com.lightz.core

import com.lightz.core.plans.*
import com.lightz.core.schedule.Session
import kotlin.test.*

class PlanTest {

    private fun session(id: String, weekday: Int, start: Int, end: Int, weeks: List<Int>): List<Session> =
        weeks.map { week ->
            Session("$id-w$week", 1, "eas", "CS101", "高等数学", week, weekday, start, end, null, null, null, "张三", "南2 206", null, null)
        }

    @Test
    fun planColor_of() {
        assertEquals(PlanColor.BLUE, PlanColor.of("BLUE"))
        assertNull(PlanColor.of("UNKNOWN"))
    }

    @Test
    fun weekMode_filter() {
        assertEquals(listOf(1, 3, 5), WeekMode.ODD.filter(listOf(1, 2, 3, 4, 5)))
        assertEquals(listOf(2, 4), WeekMode.EVEN.filter(listOf(1, 2, 3, 4, 5)))
        assertEquals(listOf(1, 2, 3), WeekMode.ALL.filter(listOf(1, 2, 3)))
    }

    @Test
    fun conflicts_sameSlotSameWeek() {
        val existing = session("s1", 1, 1, 2, listOf(1, 2, 3))
        val spec = PlanSpec(semesterId = 1, name = "自习", weekday = 1, startUnit = 1, endUnit = 2, weeks = listOf(1, 2))
        val conflicts = PlanRules.conflicts(spec, existing)
        assertEquals(2, conflicts.size)
        assertEquals(listOf(1), conflicts[0].weeks)
        assertEquals(listOf(2), conflicts[1].weeks)
    }

    @Test
    fun conflicts_differentWeekday() {
        val existing = session("s1", 2, 1, 2, listOf(1))
        val spec = PlanSpec(semesterId = 1, name = "自习", weekday = 1, startUnit = 1, endUnit = 2, weeks = listOf(1))
        assertTrue(PlanRules.conflicts(spec, existing).isEmpty())
    }

    @Test
    fun conflicts_noWeekOverlap() {
        val existing = session("s1", 1, 1, 2, listOf(3, 4))
        val spec = PlanSpec(semesterId = 1, name = "自习", weekday = 1, startUnit = 1, endUnit = 2, weeks = listOf(1, 2))
        assertTrue(PlanRules.conflicts(spec, existing).isEmpty())
    }

    @Test
    fun conflicts_noUnitOverlap() {
        val existing = session("s1", 1, 3, 4, listOf(1))
        val spec = PlanSpec(semesterId = 1, name = "自习", weekday = 1, startUnit = 1, endUnit = 2, weeks = listOf(1))
        assertTrue(PlanRules.conflicts(spec, existing).isEmpty())
    }

    @Test
    fun conflicts_ignoresSelf() {
        val existing = session("plan-1", 1, 1, 2, listOf(1))
        val spec = PlanSpec(code = "plan-1", semesterId = 1, name = "自习", weekday = 1, startUnit = 1, endUnit = 2, weeks = listOf(1))
        assertTrue(PlanRules.conflicts(spec, existing, ignoreSessionId = "plan-1-w1").isEmpty())
    }

    @Test
    fun conflicts_nonOverlappingUnits() {
        val existing = session("s1", 1, 1, 2, listOf(1))
        val spec = PlanSpec(semesterId = 1, name = "自习", weekday = 1, startUnit = 3, endUnit = 4, weeks = listOf(1))
        assertTrue(PlanRules.conflicts(spec, existing).isEmpty())
    }
}
