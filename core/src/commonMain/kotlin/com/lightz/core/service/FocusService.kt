package com.lightz.core.service

import com.lightz.core.focus.FocusRecord
import com.lightz.core.focus.Phase
import com.lightz.core.focus.PhaseEvent
import com.lightz.core.focus.PhasePlan
import com.lightz.core.focus.PomodoroClock
import com.lightz.core.focus.PomodoroFlow
import com.lightz.core.focus.TimerSnapshot
import com.lightz.core.storage.FocusStore
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.Clock

/** 番茄钟服务：唯一状态源是 [TimerSnapshot]，重启后用墙钟恢复。 */
class FocusService(
    private val store: FocusStore,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    internal val writes = AccountWrites()

    fun records(): Flow<List<FocusRecord>> = store.records()

    suspend fun snapshot(): TimerSnapshot = store.timerSnapshot() ?: TimerSnapshot()

    suspend fun start(tagName: String = "", plannedSeconds: Int = 25 * 60, contextRef: String = ""): TimerSnapshot = writes.write {
        require(plannedSeconds > 0)
        val current = snapshot()
        val s = TimerSnapshot(
            phase = Phase.FOCUS,
            running = true,
            startedAt = now(),
            plannedSeconds = plannedSeconds,
            tagName = tagName,
            contextRef = contextRef,
            focusRound = if (current.phase == Phase.LONG_BREAK) 0 else current.focusRound,
        )
        store.saveTimerSnapshot(s)
        s
    }

    suspend fun startBreak(): TimerSnapshot = writes.write {
        val current = snapshot()
        check(current.phase.isBreak && current.idle)
        val next = current.copy(
            running = true,
            startedAt = now(),
            plannedSeconds = if (current.phase == Phase.LONG_BREAK) 15 * 60 else 5 * 60,
        )
        store.saveTimerSnapshot(next)
        next
    }

    suspend fun pause(): TimerSnapshot = writes.write {
        val s = snapshot()
        if (s.idle || s.paused) return@write s
        val next = s.copy(pausedAt = now())
        store.saveTimerSnapshot(next)
        next
    }

    suspend fun resume(): TimerSnapshot = writes.write {
        val s = snapshot()
        if (!s.paused) return@write s
        val next = s.copy(
            pausedTotalMs = s.pausedTotalMs + (now() - s.pausedAt),
            pausedAt = 0L,
        )
        store.saveTimerSnapshot(next)
        next
    }

    /** 结束当前段：返回流转计划，并把记录落库（如果是专注段）。 */
    suspend fun finish(completed: Boolean): Pair<TimerSnapshot, PhaseEvent?> = writes.write {
        val s = snapshot()
        if (s.idle) return@write s to null
        val finishedAt = now()
        val actualSeconds = PomodoroClock.elapsedSeconds(s, finishedAt).coerceAtMost(s.plannedSeconds)
        val deadline = s.startedAt + s.pausedTotalMs + s.plannedSeconds * 1000L
        if (s.phase == Phase.FOCUS) {
            store.addRecord(
                FocusRecord(
                    id = s.startedAt,
                    tagId = s.tagId,
                    tagName = s.tagName,
                    phase = Phase.FOCUS,
                    startedAt = s.startedAt,
                    endedAt = minOf(finishedAt, deadline),
                    actualSeconds = actualSeconds,
                    completed = completed,
                    contextRef = s.contextRef,
                )
            )
        }
        val plan = if (!completed && s.phase == Phase.FOCUS) PhasePlan(Phase.FOCUS, s.focusRound)
            else PomodoroFlow.afterFinish(s.phase, s.focusRound, LONG_BREAK_EVERY)
        val next = TimerSnapshot(
            phase = plan.next,
            running = false,
            focusRound = plan.nextRound,
        )
        store.saveTimerSnapshot(next)
        val event = PhaseEvent(finished = s.phase, completed = completed, next = plan.next)
        next to event
    }

    suspend fun stop(): TimerSnapshot = writes.write {
        val s = TimerSnapshot()
        store.saveTimerSnapshot(s)
        s
    }

    companion object {
        const val LONG_BREAK_EVERY = 4
    }
}
