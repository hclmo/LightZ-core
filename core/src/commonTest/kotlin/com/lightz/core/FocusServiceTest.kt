package com.lightz.core

import com.lightz.core.focus.FocusRecord
import com.lightz.core.focus.Phase
import com.lightz.core.focus.TimerSnapshot
import com.lightz.core.service.FocusService
import com.lightz.core.storage.FocusStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.test.*

class FakeFocusStore : FocusStore {
    val records = MutableStateFlow<List<FocusRecord>>(emptyList())
    var snapshot: TimerSnapshot? = null
    override fun records(): Flow<List<FocusRecord>> = records
    override suspend fun addRecord(record: FocusRecord) { records.value = records.value + record }
    override suspend fun timerSnapshot(): TimerSnapshot? = snapshot
    override suspend fun saveTimerSnapshot(snapshot: TimerSnapshot) { this.snapshot = snapshot }
    override suspend fun clear() { records.value = emptyList(); snapshot = null }
}

class FocusServiceTest {

    private class Clock(var ms: Long = 0L)

    private fun newService(): Triple<FakeFocusStore, FocusService, Clock> {
        val clock = Clock()
        val store = FakeFocusStore()
        val service = FocusService(store, now = { clock.ms })
        return Triple(store, service, clock)
    }

    @Test
    fun start_createsFocusPhase() = kotlinx.coroutines.runBlocking {
        val (store, service, clock) = newService()
        val s = service.start("高数", plannedSeconds = 1500)
        assertEquals(Phase.FOCUS, s.phase)
        assertTrue(s.running)
        assertEquals("高数", s.tagName)
    }

    @Test
    fun start_preservesFocusRound() = kotlinx.coroutines.runBlocking {
        val (store, service, clock) = newService()
        store.snapshot = TimerSnapshot(phase = Phase.SHORT_BREAK, running = false, focusRound = 3)
        val s = service.start()
        assertEquals(3, s.focusRound)
    }

    @Test
    fun pauseResume_preservesElapsed() = kotlinx.coroutines.runBlocking {
        val (store, service, clock) = newService()
        clock.ms = 1000
        service.start()
        clock.ms = 5000
        service.pause()
        clock.ms = 8000
        service.resume()
        val s = service.snapshot()
        assertEquals(0L, s.pausedAt)
        assertEquals(3000L, s.pausedTotalMs)
    }

    @Test
    fun finish_focusRecordsAndFlowsToBreak() = kotlinx.coroutines.runBlocking {
        val (store, service, clock) = newService()
        clock.ms = 1000
        service.start("高数", plannedSeconds = 1500)
        clock.ms = 1000 + 1500_000
        val (next, event) = service.finish(completed = true)
        assertEquals(Phase.SHORT_BREAK, next.phase)
        assertEquals(Phase.FOCUS, event!!.finished)
        assertTrue(event.completed)
        assertEquals(1, store.records.value.size)
        assertEquals(1500, store.records.value[0].actualSeconds)
    }

    @Test
    fun restoredTimerCapsElapsedAndBreakDoesNotRecordFocus() = kotlinx.coroutines.test.runTest {
        val (store, service, clock) = newService()
        clock.ms = 1000
        service.start(plannedSeconds = 60)
        clock.ms += 120_000
        val restored = FocusService(store) { clock.ms }
        restored.finish(true)
        assertEquals(60, store.records.value.single().actualSeconds)
        assertEquals(61_000L, store.records.value.single().endedAt)
        val rest = restored.startBreak()
        assertEquals(Phase.SHORT_BREAK, rest.phase)
        assertEquals(300, rest.plannedSeconds)
        clock.ms += 300_000
        assertEquals(Phase.FOCUS, restored.finish(true).first.phase)
        assertEquals(1, store.records.value.size)
    }

    @Test
    fun finish_longBreakAfter4() = kotlinx.coroutines.runBlocking {
        val (store, service, clock) = newService()
        clock.ms = 1000
        repeat(3) {
            service.start()
            clock.ms += 1500_000
            service.finish(completed = true)
        }
        service.start()
        clock.ms += 1500_000
        val (next, _) = service.finish(completed = true)
        assertEquals(Phase.LONG_BREAK, next.phase)
    }

    @Test
    fun stop_resetsSnapshot() = kotlinx.coroutines.runBlocking {
        val (store, service, clock) = newService()
        service.start()
        service.stop()
        assertTrue(service.snapshot().idle)
    }

    @Test
    fun finish_idle_noRecord() = kotlinx.coroutines.runBlocking {
        val (store, service, clock) = newService()
        val (_, event) = service.finish(completed = true)
        assertNull(event)
        assertTrue(store.records.value.isEmpty())
    }
}
