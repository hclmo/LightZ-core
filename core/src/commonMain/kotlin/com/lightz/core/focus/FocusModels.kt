package com.lightz.core.focus

import kotlinx.serialization.Serializable

enum class Phase(val dbValue: String, val label: String) {
    FOCUS("FOCUS", "专注"),
    SHORT_BREAK("SHORT_BREAK", "短休息"),
    LONG_BREAK("LONG_BREAK", "长休息"),
    ;

    val isBreak: Boolean get() = this != FOCUS

    companion object {
        fun fromDb(value: String?): Phase =
            entries.firstOrNull { it.dbValue == value } ?: FOCUS
    }
}

@Serializable
data class TimerSnapshot(
    val phase: Phase = Phase.FOCUS,
    val running: Boolean = false,
    val startedAt: Long = 0L,
    val plannedSeconds: Int = 25 * 60,
    val pausedTotalMs: Long = 0L,
    val pausedAt: Long = 0L,
    val tagId: Long? = null,
    val tagName: String = "",
    val sessionId: Long = 0L,
    val focusRound: Int = 0,
    val contextRef: String = "",
) {
    val idle: Boolean get() = startedAt == 0L
    val paused: Boolean get() = !idle && pausedAt > 0L
}

object PomodoroClock {
    fun elapsedSeconds(s: TimerSnapshot, now: Long): Int {
        if (s.startedAt == 0L) return 0
        val paused = pausedMs(s, now)
        val raw = now - s.startedAt - paused
        return (raw / 1000L).coerceAtLeast(0L).toInt()
    }

    fun pausedMs(s: TimerSnapshot, now: Long): Long {
        var paused = s.pausedTotalMs
        if (s.pausedAt > 0L) paused += (now - s.pausedAt).coerceAtLeast(0L)
        return paused.coerceAtLeast(0L)
    }

    fun remainingSeconds(s: TimerSnapshot, now: Long): Int {
        if (s.startedAt == 0L) return s.plannedSeconds
        return (s.plannedSeconds - elapsedSeconds(s, now)).coerceAtLeast(0)
    }

    fun progress(s: TimerSnapshot, now: Long): Float {
        if (s.plannedSeconds <= 0) return 0f
        return (elapsedSeconds(s, now).toFloat() / s.plannedSeconds.toFloat()).coerceIn(0f, 1f)
    }

    fun isFinished(s: TimerSnapshot, now: Long): Boolean =
        s.startedAt != 0L && remainingSeconds(s, now) <= 0

    fun format(seconds: Int): String {
        val s = seconds.coerceAtLeast(0)
        return "%02d:%02d".format(s / 60, s % 60)
    }
}

data class PhasePlan(val next: Phase, val nextRound: Int)

object PomodoroFlow {
    fun afterFinish(finished: Phase, round: Int, longBreakEvery: Int): PhasePlan = when (finished) {
        Phase.FOCUS -> {
            val r = round + 1
            if (longBreakEvery > 0 && r >= longBreakEvery) {
                PhasePlan(Phase.LONG_BREAK, r)
            } else {
                PhasePlan(Phase.SHORT_BREAK, r)
            }
        }
        Phase.LONG_BREAK -> PhasePlan(Phase.FOCUS, 0)
        Phase.SHORT_BREAK -> PhasePlan(Phase.FOCUS, round)
    }
}

data class PhaseEvent(
    val finished: Phase,
    val completed: Boolean,
    val next: Phase?,
)
