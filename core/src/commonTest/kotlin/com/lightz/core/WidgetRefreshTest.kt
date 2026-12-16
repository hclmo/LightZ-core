package com.lightz.core

import com.lightz.core.plans.Plan
import com.lightz.core.schedule.Period
import com.lightz.core.schedule.Semester
import com.lightz.core.service.AgendaService
import com.lightz.core.widgets.widgetRefresh
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class WidgetRefreshTest {
    @Test
    fun usesExactClassBoundaryThenSchoolMidnight() = runTest {
        val store = FakeScheduleStore()
        val monday = LocalDate(2026, 9, 7)
        store.saveSemesters(listOf(Semester(1, "示例", "示例", monday, null, false, listOf(1), true)))
        store.savePeriods(listOf(Period(1, "示例节次", 800, 845, "MORNING", 1)))
        store.savePlan(Plan("sample", 1, "示例日程", 1, 1, 1, listOf(1), null, null))
        val agenda = AgendaService(store)
        val before = agenda.widgetRefresh(Instant.parse("2026-09-07T00:44:59.999Z").toEpochMilliseconds())
        assertEquals(Instant.parse("2026-09-07T00:45:00Z").toEpochMilliseconds(), before.nextMillis)
        val end = agenda.widgetRefresh(before.nextMillis)
        assertEquals(Instant.parse("2026-09-07T16:00:00Z").toEpochMilliseconds(), end.nextMillis)
        assertEquals(LocalDate(2026, 9, 8), agenda.widgetRefresh(end.nextMillis).date)
    }
}
