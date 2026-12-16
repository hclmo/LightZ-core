package com.lightz.core

import com.lightz.core.plans.Plan
import com.lightz.core.schedule.Period
import com.lightz.core.schedule.Semester
import com.lightz.core.schedule.Session
import com.lightz.core.service.AgendaService
import kotlinx.datetime.LocalDate
import kotlin.test.*

class AgendaServiceTest {

    private val periods = listOf(
        Period(1, "第1节", 800, 845, "MORNING", 1),
        Period(2, "第2节", 855, 940, "MORNING", 1),
        Period(3, "第3节", 1010, 1055, "MORNING", 2),
        Period(4, "第4节", 1105, 1150, "MORNING", 2),
    )

    private fun store(): FakeScheduleStore {
        val s = FakeScheduleStore()
        kotlinx.coroutines.runBlocking {
            s.saveSemesters(listOf(Semester(1, "2026-2027-1", "2026-2027", LocalDate(2026, 9, 7), null, false, (1..18).toList(), true)))
            s.savePeriods(periods)
        }
        return s
    }

    private fun session(name: String, week: Int, weekday: Int, start: Int, end: Int) =
        Session("s-$name", 1, "eas", "CS101", name, week, weekday, start, end, null, null, null, "张三", "南2 206", null, null)

    @Test
    fun weekOf_insideSemester() = kotlinx.coroutines.test.runTest {
        val svc = AgendaService(store())
        assertEquals(1, svc.weekOf(LocalDate(2026, 9, 7)))
        assertEquals(2, svc.weekOf(LocalDate(2026, 9, 14)))
    }

    @Test
    fun weekOf_outsideSemester() = kotlinx.coroutines.test.runTest {
        val svc = AgendaService(store())
        assertNull(svc.weekOf(LocalDate(2027, 3, 1)))
    }

    @Test
    fun sessionsOn_mergesEasAndCustom() = kotlinx.coroutines.test.runTest {
        val s = store()
        s.replaceSessions("eas", 1, listOf(session("高数", 1, 1, 1, 2)))
        s.savePlan(Plan("p1", 1, "自习", 1, 3, 4, listOf(1), "图书馆", null))
        val svc = AgendaService(s)
        val list = svc.sessionsOn(LocalDate(2026, 9, 7))
        assertEquals(2, list.size)
        assertEquals("高数", list[0].courseName)
        assertEquals("自习", list[1].courseName)
    }

    @Test
    fun sessionsOn_vacationReturnsEmpty() = kotlinx.coroutines.test.runTest {
        val s = store()
        s.replaceSessions("eas", 1, listOf(session("高数", 1, 1, 1, 2)))
        val svc = AgendaService(s)
        assertTrue(svc.sessionsOn(LocalDate(2027, 3, 1)).isEmpty())
    }

    @Test
    fun widgetCoursesOn_usesPeriodTimes() = kotlinx.coroutines.test.runTest {
        val s = store()
        s.replaceSessions("eas", 1, listOf(session("高数", 1, 1, 1, 2)))
        val svc = AgendaService(s)
        val courses = svc.widgetCoursesOn(LocalDate(2026, 9, 7))
        assertEquals(1, courses.size)
        assertEquals("08:00", courses[0].startText)
        assertEquals("09:40", courses[0].endText)
    }

    @Test
    fun unknownEndDoesNotInventCourseDurationOrClaimEmptyDay() = kotlinx.coroutines.test.runTest {
        val store = store()
        store.savePeriods(periods.take(1))
        store.savePlan(Plan("sample", 1, "示例", 1, 1, 2, listOf(1), null, null))
        val service = AgendaService(store)
        val date = LocalDate(2026, 9, 7)
        assertEquals(1, service.sessionsOn(date).size)
        assertTrue(service.widgetCoursesOn(date).isEmpty())
        assertEquals("作息未知", service.nextClassPlan(date, 480).statusTitle)
        assertEquals("作息未知", service.twoDayPlan(date, 480).overlayTitle)
    }

    @Test
    fun nextClassPlan_hasCourse() = kotlinx.coroutines.test.runTest {
        val s = store()
        s.replaceSessions("eas", 1, listOf(session("高数", 1, 1, 1, 2)))
        val svc = AgendaService(s)
        val plan = svc.nextClassPlan(LocalDate(2026, 9, 7), 500)
        assertTrue(plan.hasCourse)
        assertEquals("高数", plan.name)
    }

    @Test
    fun twoDayPlan_showsBothDays() = kotlinx.coroutines.test.runTest {
        val s = store()
        s.replaceSessions("eas", 1, listOf(
            session("高数", 1, 1, 1, 2),
            session("英语", 1, 2, 1, 2),
        ))
        val svc = AgendaService(s)
        val plan = svc.twoDayPlan(LocalDate(2026, 9, 7), 500)
        assertFalse(plan.hasOverlay)
        assertEquals("第 1 周", plan.week)
    }
}
