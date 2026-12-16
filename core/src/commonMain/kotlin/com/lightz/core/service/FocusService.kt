package com.lightz.core.service

import com.lightz.core.focus.FocusRecord
import com.lightz.core.focus.Phase
import com.lightz.core.focus.PhaseEvent
import com.lightz.core.focus.PhasePlan
import com.lightz.core.focus.PomodoroClock
import com.lightz.core.focus.PomodoroFlow
import com.lightz.core.focus.TimerSnapshot
import com.lightz.core.storage.FocusStore

/** 番茄钟服务：唯一状态源是 [TimerSnapshot]，重启后用墙钟恢复。 */
class FocusService(
    private val store: FocusStore,
    private val now: () -> Long = { 0L },
) {
    suspend fun snapshot(): TimerSnapshot = store.timerSnapshot() ?: TimerSnapshot()

    suspend fun start(tagName: String = "", plannedSeconds: Int = 25 * 60, contextRef: String = ""): TimerSnapshot {
        val current = snapshot()
        val s = TimerSnapshot(
            phase = Phase.FOCUS,
            running = true,
            startedAt = now(),
            plannedSeconds = plannedSeconds,
            tagName = tagName,
            contextRef = contextRef,
            focusRound = current.focusRound,
        )
        store.saveTimerSnapshot(s)
        return s
    }

    suspend fun pause(): TimerSnapshot {
        val s = snapshot()
        if (s.idle || s.paused) return s
        val next = s.copy(pausedAt = now())
        store.saveTimerSnapshot(next)
        return next
    }

    suspend fun resume(): TimerSnapshot {
        val s = snapshot()
        if (!s.paused) return s
        val next = s.copy(
            pausedTotalMs = s.pausedTotalMs + (now() - s.pausedAt),
            pausedAt = 0L,
        )
        store.saveTimerSnapshot(next)
        return next
    }

    /** 结束当前段：返回流转计划，并把记录落库（如果是专注段）。 */
    suspend fun finish(completed: Boolean): Pair<TimerSnapshot, PhaseEvent?> {
        val s = snapshot()
        if (s.idle) return s to null
        val actualSeconds = PomodoroClock.elapsedSeconds(s, now())
        if (s.phase == Phase.FOCUS) {
            store.addRecord(
                FocusRecord(
                    id = now(),
                    tagId = s.tagId,
                    tagName = s.tagName,
                    phase = Phase.FOCUS,
                    startedAt = s.startedAt,
                    endedAt = now(),
                    actualSeconds = actualSeconds,
                    completed = completed,
                    contextRef = s.contextRef,
                )
            )
        }
        val plan: PhasePlan = PomodoroFlow.afterFinish(s.phase, s.focusRound, LONG_BREAK_EVERY)
        val next = TimerSnapshot(
            phase = plan.next,
            running = false,
            focusRound = plan.nextRound,
        )
        store.saveTimerSnapshot(next)
        val event = PhaseEvent(finished = s.phase, completed = completed, next = plan.next)
        return next to event
    }

    suspend fun stop(): TimerSnapshot {
        val s = TimerSnapshot()
        store.saveTimerSnapshot(s)
        return s
    }

    companion object {
        const val LONG_BREAK_EVERY = 4
    }
}
