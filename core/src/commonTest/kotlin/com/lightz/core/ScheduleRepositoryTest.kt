package com.lightz.core

import com.lightz.core.plans.Plan
import com.lightz.core.plans.PlanSpec
import com.lightz.core.schedule.Period
import com.lightz.core.schedule.Semester
import com.lightz.core.schedule.Session
import com.lightz.core.service.ScheduleRepository
import com.lightz.core.service.TimetableSource
import com.lightz.core.storage.ScheduleStore
import com.lightz.core.sync.SyncState
import kotlinx.datetime.LocalDate
import kotlin.test.*

class FakeScheduleStore : ScheduleStore {
    val semesters = mutableListOf<Semester>()
    val periods = mutableListOf<Period>()
    val sessions = mutableMapOf<Pair<String, Int>, MutableList<Session>>()
    val plans = mutableMapOf<Int, MutableList<Plan>>()
    val fetched = mutableMapOf<Pair<String, Int>, Long>()

    override suspend fun semesters() = semesters.toList()
    override suspend fun saveSemesters(list: List<Semester>) { semesters.clear(); semesters += list }
    override suspend fun periods() = periods.toList()
    override suspend fun savePeriods(list: List<Period>) { periods.clear(); periods += list }
    override suspend fun sessions(source: String, semesterId: Int) = sessions[source to semesterId]?.toList() ?: emptyList()
    override suspend fun replaceSessions(source: String, semesterId: Int, list: List<Session>) {
        sessions[source to semesterId] = list.toMutableList()
    }
    override suspend fun plans(semesterId: Int) = plans[semesterId]?.toList() ?: emptyList()
    override suspend fun savePlan(plan: Plan) {
        val list = plans.getOrPut(plan.semesterId) { mutableListOf() }
        list.removeAll { it.code == plan.code }
        list += plan
    }
    override suspend fun deletePlan(code: String, semesterId: Int) {
        plans[semesterId]?.removeAll { it.code == code }
    }
    override suspend fun lastFetchedAt(source: String, semesterId: Int) = fetched[source to semesterId]
    override suspend fun markFetched(source: String, semesterId: Int, at: Long) { fetched[source to semesterId] = at }
    override suspend fun clearAccountData() { sessions.clear(); plans.clear(); fetched.clear() }
}

class FakeTimetableSource(
    private val sessions: List<Session>,
    private val fail: Boolean = false,
) : TimetableSource {
    override val sourceKey = "eas"
    override suspend fun fetchSemesters() = emptyList<Semester>()
    override suspend fun fetchTimetable(semesterId: Int): Pair<List<Session>, List<Period>> {
        if (fail) throw RuntimeException("network error")
        return sessions to emptyList()
    }
}

class ScheduleRepositoryTest {

    private fun semester(id: Int = 1) = Semester(id, "2026-2027-1", "2026-2027", LocalDate(2026, 9, 7), null, false, (1..18).toList(), true)

    private fun session(name: String, week: Int, weekday: Int, start: Int, end: Int) =
        Session("s-$name-$week", 1, "eas", "CS101", name, week, weekday, start, end, null, null, null, "张三", "南2 206", null, null)

    @Test
    fun sessionsOfWeek_mergesEasAndCustom() = kotlinx.coroutines.test.runTest {
        val store = FakeScheduleStore()
        store.replaceSessions("eas", 1, listOf(session("高数", 1, 1, 1, 2)))
        store.savePlan(Plan("p1", 1, "自习", 2, 3, 4, listOf(1, 2), "图书馆", null))
        val repo = ScheduleRepository(store)
        val list = repo.sessionsOfWeek(1, 1)
        assertEquals(2, list.size)
        assertEquals("高数", list[0].courseName)
        assertEquals("自习", list[1].courseName)
    }

    @Test
    fun sessionsOfWeek_filtersByWeek() = kotlinx.coroutines.test.runTest {
        val store = FakeScheduleStore()
        store.replaceSessions("eas", 1, listOf(session("高数", 1, 1, 1, 2), session("英语", 2, 1, 1, 2)))
        val repo = ScheduleRepository(store)
        assertEquals(1, repo.sessionsOfWeek(1, 1).size)
        assertEquals(1, repo.sessionsOfWeek(1, 2).size)
    }

    @Test
    fun savePlan_generatesCode() = kotlinx.coroutines.test.runTest {
        val store = FakeScheduleStore()
        val repo = ScheduleRepository(store)
        val plan = repo.savePlan(PlanSpec(semesterId = 1, name = "自习", weekday = 1, startUnit = 1, endUnit = 2, weeks = listOf(1)))
        assertTrue(plan.code.isNotBlank())
        assertEquals("自习", repo.plans(1)[0].name)
    }

    @Test
    fun savePlan_replacesSameCode() = kotlinx.coroutines.test.runTest {
        val store = FakeScheduleStore()
        val repo = ScheduleRepository(store)
        val p1 = repo.savePlan(PlanSpec(code = "p1", semesterId = 1, name = "自习", weekday = 1, startUnit = 1, endUnit = 2, weeks = listOf(1)))
        repo.savePlan(PlanSpec(code = "p1", semesterId = 1, name = "实验", weekday = 1, startUnit = 1, endUnit = 2, weeks = listOf(2)))
        assertEquals(1, repo.plans(1).size)
        assertEquals("实验", repo.plans(1)[0].name)
    }

    @Test
    fun deletePlan() = kotlinx.coroutines.test.runTest {
        val store = FakeScheduleStore()
        store.savePlan(Plan("p1", 1, "自习", 1, 1, 2, listOf(1), null, null))
        val repo = ScheduleRepository(store)
        repo.deletePlan("p1", 1)
        assertTrue(repo.plans(1).isEmpty())
    }

    @Test
    fun planConflicts_detectsEasConflict() = kotlinx.coroutines.test.runTest {
        val store = FakeScheduleStore()
        store.replaceSessions("eas", 1, listOf(session("高数", 1, 1, 1, 2)))
        val repo = ScheduleRepository(store)
        val conflicts = repo.planConflicts(PlanSpec(semesterId = 1, name = "自习", weekday = 1, startUnit = 1, endUnit = 2, weeks = listOf(1)))
        assertEquals(1, conflicts.size)
    }

    @Test
    fun needsRefresh_neverSynced() = kotlinx.coroutines.test.runTest {
        val store = FakeScheduleStore()
        val repo = ScheduleRepository(store, FakeTimetableSource(emptyList()))
        assertTrue(repo.needsRefresh(1, 1000))
    }

    @Test
    fun refresh_success_replacesEas() = kotlinx.coroutines.test.runTest {
        val store = FakeScheduleStore()
        store.replaceSessions("eas", 1, listOf(session("旧课", 1, 1, 1, 2)))
        store.savePlan(Plan("p1", 1, "自习", 2, 3, 4, listOf(1), null, null))
        val repo = ScheduleRepository(store, FakeTimetableSource(listOf(session("新课", 1, 1, 1, 2))))
        val result = repo.refresh(1, 1000)
        assertEquals(SyncState.HAS_DATA, result.state)
        assertEquals("新课", store.sessions("eas", 1)[0].courseName)
        // 自定义日程不被刷新覆盖
        assertEquals(1, store.plans(1).size)
        assertEquals(1000L, store.lastFetchedAt("eas", 1))
    }

    @Test
    fun refresh_failure_keepsCache() = kotlinx.coroutines.test.runTest {
        val store = FakeScheduleStore()
        store.replaceSessions("eas", 1, listOf(session("高数", 1, 1, 1, 2)))
        store.markFetched("eas", 1, 500)
        val repo = ScheduleRepository(store, FakeTimetableSource(emptyList(), fail = true))
        val result = repo.refresh(1, 1000)
        assertEquals(SyncState.HAS_DATA, result.state)
        assertEquals("高数", result.data!![0].courseName)
        assertEquals(500L, result.lastFetchedAt)
        assertNotNull(result.lastError)
    }

    @Test
    fun refresh_emptyConfirmed() = kotlinx.coroutines.test.runTest {
        val store = FakeScheduleStore()
        val repo = ScheduleRepository(store, FakeTimetableSource(emptyList()))
        val result = repo.refresh(1, 1000)
        assertEquals(SyncState.EMPTY_CONFIRMED, result.state)
    }

    @Test
    fun refresh_noSource_webOnly() = kotlinx.coroutines.test.runTest {
        val repo = ScheduleRepository(FakeScheduleStore())
        val result = repo.refresh(1, 1000)
        assertEquals(SyncState.NEVER_SYNCED, result.state)
    }

    @Test
    fun courses_groupsByCode() = kotlinx.coroutines.test.runTest {
        val store = FakeScheduleStore()
        store.replaceSessions("eas", 1, listOf(
            session("高数", 1, 1, 1, 2),
            session("高数", 2, 1, 1, 2),
            session("高数", 1, 3, 3, 4),
        ))
        val repo = ScheduleRepository(store)
        val courses = repo.courses(1)
        assertEquals(1, courses.size)
        assertEquals(3, courses[0].sessions.size)
        assertEquals(listOf(1, 2), courses[0].weeks)
    }

    @Test
    fun slotLines_mergesSameSlot() = kotlinx.coroutines.test.runTest {
        val store = FakeScheduleStore()
        store.replaceSessions("eas", 1, listOf(
            session("高数", 1, 1, 1, 2),
            session("高数", 2, 1, 1, 2),
        ))
        val repo = ScheduleRepository(store)
        val lines = repo.slotLines(1, "CS101")
        assertEquals(1, lines.size)
        assertEquals(listOf(1, 2), lines[0].weeks)
    }
}
