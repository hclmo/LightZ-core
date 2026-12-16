package com.lightz.core

import com.lightz.core.focus.*
import kotlinx.datetime.*
import kotlin.test.*

class FocusTest {

    @Test
    fun phase_fromDb() {
        assertEquals(Phase.FOCUS, Phase.fromDb("FOCUS"))
        assertEquals(Phase.SHORT_BREAK, Phase.fromDb("SHORT_BREAK"))
        assertEquals(Phase.FOCUS, Phase.fromDb(null))
        assertEquals(Phase.FOCUS, Phase.fromDb("UNKNOWN"))
    }

    @Test
    fun timerSnapshot_idle() {
        assertTrue(TimerSnapshot().idle)
        assertFalse(TimerSnapshot(startedAt = 1000).idle)
    }

    @Test
    fun pomodoroClock_elapsed() {
        val s = TimerSnapshot(startedAt = 1000, plannedSeconds = 1500)
        assertEquals(0, PomodoroClock.elapsedSeconds(s, 1000))
        assertEquals(5, PomodoroClock.elapsedSeconds(s, 6000))
        assertEquals(60, PomodoroClock.elapsedSeconds(s, 61000))
    }

    @Test
    fun pomodoroClock_paused() {
        val s = TimerSnapshot(startedAt = 0, plannedSeconds = 1500, pausedAt = 5000, pausedTotalMs = 2000)
        assertEquals(7000, PomodoroClock.pausedMs(s, 10000))
    }

    @Test
    fun pomodoroClock_remaining() {
        val s = TimerSnapshot(startedAt = 1000, plannedSeconds = 1500)
        assertEquals(1500, PomodoroClock.remainingSeconds(s, 1000))
        assertEquals(1000, PomodoroClock.remainingSeconds(s, 501000))
        assertEquals(0, PomodoroClock.remainingSeconds(s, 2000000))
    }

    @Test
    fun pomodoroClock_progress() {
        val s = TimerSnapshot(startedAt = 1000, plannedSeconds = 100)
        assertEquals(0f, PomodoroClock.progress(s, 1000))
        assertEquals(0.5f, PomodoroClock.progress(s, 51000))
        assertEquals(1f, PomodoroClock.progress(s, 200000))
    }

    @Test
    fun pomodoroClock_format() {
        assertEquals("00:00", PomodoroClock.format(0))
        assertEquals("01:05", PomodoroClock.format(65))
        assertEquals("25:00", PomodoroClock.format(1500))
    }

    @Test
    fun pomodoroFlow_afterFocus() {
        val p = PomodoroFlow.afterFinish(Phase.FOCUS, 0, 4)
        assertEquals(Phase.SHORT_BREAK, p.next)
        assertEquals(1, p.nextRound)
    }

    @Test
    fun pomodoroFlow_longBreakEvery4() {
        val p = PomodoroFlow.afterFinish(Phase.FOCUS, 3, 4)
        assertEquals(Phase.LONG_BREAK, p.next)
        assertEquals(4, p.nextRound)
    }

    @Test
    fun pomodoroFlow_afterLongBreak() {
        val p = PomodoroFlow.afterFinish(Phase.LONG_BREAK, 4, 4)
        assertEquals(Phase.FOCUS, p.next)
        assertEquals(0, p.nextRound)
    }

    @Test
    fun pomodoroFlow_afterShortBreak() {
        val p = PomodoroFlow.afterFinish(Phase.SHORT_BREAK, 2, 4)
        assertEquals(Phase.FOCUS, p.next)
        assertEquals(2, p.nextRound)
    }

    @Test
    fun focusStats_totals() {
        val records = listOf(
            FocusRecord(1, 1, "高数", Phase.FOCUS, 0, 1500_000, 1500, true),
            FocusRecord(2, 1, "高数", Phase.FOCUS, 0, 600_000, 600, false),
            FocusRecord(3, 1, "高数", Phase.SHORT_BREAK, 0, 300_000, 300, true),
        )
        val totals = FocusStats.totals(records)
        assertEquals(2100, totals.seconds)
        assertEquals(1, totals.sessions)
    }

    @Test
    fun focusStats_byTag() {
        val records = listOf(
            FocusRecord(1, 1, "高数", Phase.FOCUS, 0, 1500_000, 1500, true),
            FocusRecord(2, 2, "英语", Phase.FOCUS, 0, 600_000, 600, true),
            FocusRecord(3, null, "", Phase.FOCUS, 0, 300_000, 300, true),
        )
        val tags = FocusStats.byTag(records)
        assertEquals(3, tags.size)
        assertEquals("高数", tags[0].tagName)
        assertEquals("未分类", tags[2].tagName)
    }

    @Test
    fun focusStats_heatTier() {
        assertEquals(0, FocusStats.heatTier(0))
        assertEquals(1, FocusStats.heatTier(100))
        assertEquals(2, FocusStats.heatTier(2000))
        assertEquals(3, FocusStats.heatTier(5000))
        assertEquals(4, FocusStats.heatTier(8000))
    }

    @Test
    fun focusStats_humanDuration() {
        assertEquals("—", FocusStats.humanDuration(0))
        assertEquals("25 分钟", FocusStats.humanDuration(1500))
        assertEquals("1 小时", FocusStats.humanDuration(3600))
        assertEquals("1 小时 20 分", FocusStats.humanDuration(4800))
        assertEquals("不到 1 分钟", FocusStats.humanDuration(30))
    }

    @Test
    fun focusHeatmap_build() {
        val today = LocalDate(2026, 9, 30)
        val weeks = FocusHeatmap.build(today, 4)
        assertEquals(4, weeks.size)
        val lastWeek = weeks.last()
        assertEquals(7, lastWeek.days.size)
        assertTrue(lastWeek.days.takeLast(7 - 3).all { it == null })
    }

    @Test
    fun focusHeatmap_monthLabel() {
        val today = LocalDate(2026, 10, 1)
        val weeks = FocusHeatmap.build(today, 1)
        assertEquals("10月", FocusHeatmap.monthLabel(weeks[0]))
    }

    @Test
    fun focusHeatmap_intensity() {
        assertEquals(0f, FocusHeatmap.intensity(0))
        assertEquals(0.25f, FocusHeatmap.intensity(1))
        assertEquals(1f, FocusHeatmap.intensity(4))
    }

    @Test
    fun focusHeatmap_streak() {
        val today = LocalDate(2026, 9, 30)
        val d1 = today.minus(DatePeriod(days = 1))
        val d3 = today.minus(DatePeriod(days = 3))
        val map = mapOf<LocalDate, Int>(
            today to 100,
            d1 to 200,
            d3 to 300,
        )
        assertEquals(2, FocusHeatmap.streak(map, today))
        assertEquals(0, FocusHeatmap.streak(emptyMap(), today))
    }
}
