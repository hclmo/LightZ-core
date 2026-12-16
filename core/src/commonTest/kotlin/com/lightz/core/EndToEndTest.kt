package com.lightz.core

import com.lightz.core.plans.PlanSpec
import com.lightz.core.preferences.Appearance
import com.lightz.core.preferences.DarkMode
import com.lightz.core.preferences.UiPrefs
import com.lightz.core.service.daySnapshot
import kotlinx.datetime.Instant
import com.lightz.core.schedule.Period
import com.lightz.core.schedule.Semester
import com.lightz.core.schedule.Session
import com.lightz.core.service.CardSource
import com.lightz.core.service.LightZClient
import com.lightz.core.service.TimetableSource
import com.lightz.core.card.CardTransaction
import com.lightz.core.access.AccessMode
import com.lightz.core.access.AccessRoute
import com.lightz.core.sync.SyncState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.*

/**
 * 模拟 App 完整使用流程：
 * 连接教务 → 同步课表 → 加自定义日程 → 看今天/小组件 → 用番茄钟 → 断网刷新保留缓存。
 */
class EndToEndTest {

    private val periods = listOf(
        Period(1, "第1节", 800, 845, "MORNING", 1),
        Period(2, "第2节", 855, 940, "MORNING", 1),
        Period(3, "第3节", 1010, 1055, "MORNING", 2),
        Period(4, "第4节", 1105, 1150, "MORNING", 2),
    )

    private fun semester() = Semester(1, "2026-2027-1", "2026-2027", LocalDate(2026, 9, 7), null, false, (1..18).toList(), true)

    private fun easSessions() = listOf(
        Session("s1", 1, "eas", "CS101", "高等数学", 1, 1, 1, 2, null, null, null, "张三", "南2 206", null, null),
        Session("s2", 1, "eas", "CS102", "大学英语", 1, 1, 3, 4, null, null, null, "李四", "南3 301", null, null),
        Session("s3", 1, "eas", "CS103", "程序设计", 1, 2, 1, 2, null, null, null, "王五", "科1 101", null, null),
    )

    @Test
    fun fullUserJourney() = kotlinx.coroutines.runBlocking {
        // 1. 创建客户端（内存版，等价于 App 第一次安装）
        var failNetwork = false
        val source = object : TimetableSource {
            override val sourceKey = "eas"
            override suspend fun fetchSemesters() = listOf(semester())
            override suspend fun fetchTimetable(semesterId: Int): Pair<List<Session>, List<Period>> {
                if (failNetwork) throw RuntimeException("network")
                return easSessions() to periods
            }
        }
        val client = LightZClient(
            scheduleStore = FakeScheduleStore(),
            focusStore = FakeFocusStore(),
            cardStore = InMemoryCardStore(),
            energyStore = InMemoryEnergyStore(),
            keyValue = InMemoryKeyValueStore(),
            timetableSource = source,
        )

        // 2. 网络模式默认自动
        client.loadAccessMode()
        assertEquals(AccessMode.AUTO, client.accessMode())
        assertEquals(AccessRoute.WEBVPN, client.currentRoute(campusAvailable = false))
        assertEquals(AccessRoute.CAMPUS, client.currentRoute(campusAvailable = true))

        // 3. 保存学期，刷新课表
        val store = client.schedule
        store.setSemester(semester())
        val refreshResult = store.refresh(1, 1000)
        assertEquals(SyncState.HAS_DATA, refreshResult.state)
        assertEquals(3, refreshResult.data!!.size)

        // 4. 加自定义日程，检测冲突
        val conflicts = store.planConflicts(PlanSpec(semesterId = 1, name = "自习", weekday = 1, startUnit = 1, endUnit = 2, weeks = listOf(1)))
        assertEquals(1, conflicts.size)
        val plan = store.savePlan(PlanSpec(semesterId = 1, name = "社团活动", weekday = 2, startUnit = 3, endUnit = 4, weeks = listOf(1)))
        assertTrue(plan.code.isNotBlank())

        // 5. 某天的课程（教务 + 自定义）
        assertEquals(2, client.agenda.sessionsOn(LocalDate(2026, 9, 8)).size)
        val week1Sessions = store.sessionsOfWeek(1, 1)
        assertEquals(4, week1Sessions.size) // 3 教务 + 1 自定义

        // 6. 番茄钟完整流程（用注入时钟的服务）
        var focusNow = 1000L
        val focus = com.lightz.core.service.FocusService(FakeFocusStore(), now = { focusNow })
        val snap = focus.start("高等数学", plannedSeconds = 1500)
        assertEquals("高等数学", snap.tagName)
        focusNow = 5000
        focus.pause()
        focusNow = 8000
        focus.resume()
        focusNow = 1000 + 1500_000
        val (afterFinish, event) = focus.finish(completed = true)
        assertNotNull(event)
        assertEquals(com.lightz.core.focus.Phase.SHORT_BREAK, afterFinish.phase)

        // 7. 断网刷新：保留缓存
        failNetwork = true
        val offline = store.refresh(1, 2000)
        assertEquals(SyncState.HAS_DATA, offline.state)
        assertEquals(3, offline.data!!.size) // 缓存还在
        assertEquals(1000L, offline.lastFetchedAt) // 上次成功时间不变
        assertNotNull(offline.lastError)

        // 8. 自定义日程不被刷新影响
        assertEquals(1, store.plans(1).size)
    }

    @Test
    fun daySnapshotAndWidgetsAgreeAtStartAndEndAndFindFollowingWeek() = runTest {
        val store = FakeScheduleStore()
        val client = LightZClient(store, FakeFocusStore(), InMemoryCardStore(), InMemoryEnergyStore(), InMemoryKeyValueStore())
        val start = Instant.parse("2026-09-07T00:00:00Z")
        assertNull(client.daySnapshot(start).semester)
        client.schedule.setSemester(semester())
        client.schedule.savePlan(PlanSpec(null, 1, "示例", 1, 1, 2, listOf(1, 3)))
        val snapshot = client.daySnapshot(start)
        assertEquals(LocalDate(2026, 9, 7), snapshot.date)
        assertEquals(1, snapshot.week)
        assertEquals(setOf(snapshot.remaining.single().id), snapshot.currentIds)
        assertNull(snapshot.fetchedAt)
        assertEquals(snapshot.remaining.single().courseName, client.agenda.nextClassPlan(snapshot.date, 480).name)
        val ended = client.daySnapshot(Instant.parse("2026-09-07T01:40:00Z"))
        assertTrue(ended.finished)
        assertTrue(ended.remaining.isEmpty())
        assertTrue(ended.currentIds.isEmpty())
        assertEquals(LocalDate(2026, 9, 21), ended.following?.first)
        assertFalse(client.agenda.nextClassPlan(snapshot.date, 580).hasCourse)
        store.savePeriods(emptyList())
        val unknown = client.daySnapshot(start)
        assertTrue(unknown.currentIds.isEmpty())
        assertEquals(snapshot.remaining, unknown.remaining)
    }

    @Test
    fun appearanceNormalizesRestoresAndClearsOnSignOut() = runTest {
        val prefs = InMemoryKeyValueStore()
        val appearance = Appearance(prefs)
        assertEquals(UiPrefs(), appearance.load())
        prefs.putString("appearance", "invalid")
        assertEquals(UiPrefs(), appearance.load())
        prefs.putString("appearance", """{"future":true,"showWeekend":false,"darkMode":"UNKNOWN"}""")
        assertEquals(UiPrefs(showWeekend = false), appearance.load())
        val custom = UiPrefs(darkMode = DarkMode.DARK, enrollmentYearOverride = 2026,
            backgroundOpacity = 2f, backgroundBlur = -1f, backgroundScrim = -1f,
            paletteBrightness = 101, liveOutlineWidth = 0)
        appearance.save(custom)
        assertEquals(custom.copy(backgroundOpacity = 1f, backgroundBlur = 0f, backgroundScrim = 0f,
            paletteBrightness = 50, liveOutlineWidth = 1), Appearance(prefs).load())
        LightZClient(FakeScheduleStore(), FakeFocusStore(), InMemoryCardStore(), InMemoryEnergyStore(), prefs).signOut()
        assertEquals(UiPrefs(), appearance.load())
    }

    @Test
    fun clearCachePreservesPlansButSignOutRemovesAllAccountContent() = runTest {
        val store = FakeScheduleStore()
        val focus = FakeFocusStore()
        val card = InMemoryCardStore()
        val energy = InMemoryEnergyStore()
        val prefs = InMemoryKeyValueStore()
        val source = object : TimetableSource {
            override val sourceKey = "synthetic"
            override suspend fun fetchSemesters() = listOf(semester())
            override suspend fun fetchTimetable(semesterId: Int) = easSessions() to periods
        }
        fun restart() = LightZClient(store, focus, card, energy, prefs, timetableSource = source)
        val first = restart()
        first.setAccessMode(AccessMode.WEBVPN)
        first.schedule.setSemester(semester())
        first.schedule.refresh(1, 1000)
        first.schedule.savePlan(PlanSpec(null, 1, "示例活动", 1, 1, 2, listOf(1)))
        first.close()
        val client = restart()
        val day = LocalDate(2026, 9, 7)
        assertEquals(1000L, client.schedule.lastFetchedAt(1))
        assertEquals(client.schedule.sessionsOn(1, 1, 1), client.agenda.sessionsOn(day))
        assertEquals(3, client.agenda.sessionsOn(day).size)
        assertEquals(3, client.schedule.courses(1).size)
        client.schedule.clearAcademicCache()
        assertNull(client.schedule.lastFetchedAt(1))
        assertTrue(client.schedule.courses(1).isEmpty())
        assertEquals("示例活动", client.agenda.nextClassPlan(day, 480).name)
        assertEquals("示例活动", client.agenda.twoDayPlan(day, 480).today.rows.single().course.name)
        client.focus.start()
        client.focus.finish(false)
        client.focus.start()
        client.energy.recordBalance("light", "sample", 10.0, 1000)
        card.saveBalance(1.0, 1000)
        client.signOut()
        assertTrue(client.isClosed())
        assertFailsWith<CancellationException> { client.schedule.setSemester(semester()) }
        val next = restart()
        next.loadAccessMode()
        assertEquals(AccessMode.AUTO, next.accessMode())
        assertNull(next.agenda.currentSemester())
        assertTrue(next.schedule.periods().isEmpty())
        assertTrue(next.schedule.plans(1).isEmpty())
        assertTrue(next.focus.snapshot().idle)
        assertTrue(next.focus.records().first().isEmpty())
        assertTrue(next.energy.lightSamples("sample").isEmpty())
        assertNull(next.card.balance())
        next.schedule.setSemester(semester())
        client.signOut()
        assertEquals(semester(), next.agenda.currentSemester())
    }

    @Test
    fun lateRefreshCannotWriteAfterClearOrSignOut() = runTest {
        for (signOut in listOf(false, true)) {
            val started = CompletableDeferred<Unit>()
            val resume = CompletableDeferred<Unit>()
            val source = object : TimetableSource {
                override val sourceKey = "synthetic"
                override suspend fun fetchSemesters() = listOf(semester())
                override suspend fun fetchTimetable(semesterId: Int): Pair<List<Session>, List<Period>> {
                    started.complete(Unit)
                    resume.await()
                    return easSessions() to periods
                }
            }
            val store = FakeScheduleStore()
            val client = LightZClient(store, FakeFocusStore(), InMemoryCardStore(), InMemoryEnergyStore(),
                InMemoryKeyValueStore(), timetableSource = source)
            val request = async { client.schedule.refresh(1, 1000) }
            started.await()
            if (signOut) client.signOut() else client.schedule.clearAcademicCache()
            resume.complete(Unit)
            assertFailsWith<CancellationException> { request.await() }
            assertTrue(store.sessions.isEmpty())
            assertTrue(store.fetched.isEmpty())
        }
    }

    @Test
    fun accessMode_persistsAcrossRestart() = kotlinx.coroutines.runBlocking {
        val kv = InMemoryKeyValueStore()
        val client1 = LightZClient(FakeScheduleStore(), FakeFocusStore(), InMemoryCardStore(), InMemoryEnergyStore(), kv)
        client1.setAccessMode(AccessMode.WEBVPN)

        // 模拟重启：新实例，同一个 kv
        val client2 = LightZClient(FakeScheduleStore(), FakeFocusStore(), InMemoryCardStore(), InMemoryEnergyStore(), kv)
        client2.loadAccessMode()
        assertEquals(AccessMode.WEBVPN, client2.accessMode())
        assertEquals(AccessRoute.WEBVPN, client2.currentRoute())
    }

    private class InMemoryCardStore : com.lightz.core.storage.CardStore {
        private val list = mutableListOf<CardTransaction>()
        private var bal: Double? = null
        override suspend fun transactions() = list.toList()
        override suspend fun addTransactions(l: List<CardTransaction>) { list += l }
        override suspend fun balance() = bal
        override suspend fun saveBalance(value: Double, at: Long) { bal = value }
        override suspend fun clear() { list.clear(); bal = null }
    }

    private class InMemoryEnergyStore : com.lightz.core.storage.EnergyStore {
        private val map = mutableMapOf<Pair<String, String>, MutableList<com.lightz.core.energy.EnergySample>>()
        override suspend fun samples(a: String, r: String) = map[a to r]?.toList() ?: emptyList()
        override suspend fun addSample(a: String, r: String, s: com.lightz.core.energy.EnergySample) {
            map.getOrPut(a to r) { mutableListOf() } += s
        }
        override suspend fun clear() { map.clear() }
    }

    private class InMemoryKeyValueStore : com.lightz.core.storage.KeyValueStore {
        private val map = mutableMapOf<String, String>()
        override suspend fun getString(key: String) = map[key]
        override suspend fun putString(key: String, value: String) { map[key] = value }
        override suspend fun remove(key: String) { map.remove(key) }
    }
}
