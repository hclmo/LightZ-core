package com.lightz.core.agenda

import com.lightz.core.focus.FocusRecord
import com.lightz.core.focus.Phase
import com.lightz.core.schedule.Period
import com.lightz.core.schedule.Session

enum class TimelineKind { COURSE, FOCUS, GAP }

data class TimelineEntry(
    val kind: TimelineKind,
    val title: String,
    val place: String?,
    val startMin: Int,
    val endMin: Int,
    val session: Session? = null,
    val focusRecord: FocusRecord? = null,
) {
    val isNow: Boolean get() = false
    fun covers(minute: Int): Boolean = minute >= startMin && minute < endMin
}

object TodayTimeline {

    const val DAY_START_MIN = 0
    const val DAY_END_MIN = 24 * 60

    fun build(
        sessions: List<Session>,
        periods: List<Period>,
        focuses: List<FocusRecord>,
        nowMin: Int,
        zoneOffsetMinutes: Int = 8 * 60,
    ): List<TimelineEntry> {
        val periodByIndex = periods.associateBy { it.indexNo }
        val courses = sessions.mapNotNull { s ->
            val start = periodByIndex[s.startUnit]?.let { it.startTime / 100 * 60 + it.startTime % 100 }
                ?: minuteOf(s.startTime) ?: return@mapNotNull null
            val end = periodByIndex[s.endUnit]?.let { it.endTime / 100 * 60 + it.endTime % 100 }
                ?: minuteOf(s.endTime) ?: (start + 45)
            TimelineEntry(
                kind = TimelineKind.COURSE,
                title = s.courseName,
                place = s.roomText ?: s.campusText,
                startMin = start,
                endMin = end,
                session = s,
            )
        }
        val focusEntries = focuses.mapNotNull { f ->
            if (f.phase != Phase.FOCUS) return@mapNotNull null
            val startMin = minuteOfEpoch(f.startedAt, zoneOffsetMinutes)
            val endMin = minuteOfEpoch(f.endedAt, zoneOffsetMinutes)
            if (endMin <= startMin) return@mapNotNull null
            TimelineEntry(
                kind = TimelineKind.FOCUS,
                title = f.tagName.ifBlank { "专注" },
                place = f.note.takeIf { it.isNotBlank() },
                startMin = startMin,
                endMin = endMin,
                focusRecord = f,
            )
        }
        val entries = (courses + focusEntries).sortedWith(compareBy({ it.startMin }, { kindRank(it.kind) }))
        return entries
    }

    private fun kindRank(kind: TimelineKind): Int = when (kind) {
        TimelineKind.COURSE -> 0
        TimelineKind.FOCUS -> 1
        TimelineKind.GAP -> 2
    }

    fun clock(minute: Int): String {
        val m = ((minute % 1440) + 1440) % 1440
        return "%02d:%02d".format(m / 60, m % 60)
    }

    fun duration(minutes: Int): String {
        val m = minutes.coerceAtLeast(0)
        val h = m / 60
        val r = m % 60
        return when {
            h > 0 && r > 0 -> "$h 小时 $r 分钟"
            h > 0 -> "$h 小时"
            r > 0 -> "$r 分钟"
            else -> "不足 1 分钟"
        }
    }

    fun minuteOf(text: String?): Int? {
        val t = text?.trim().orEmpty()
        val parts = t.split(':')
        if (parts.size < 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].take(2).toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return h * 60 + m
    }

    fun minuteOfEpoch(epochMs: Long, zoneOffsetMinutes: Int): Int {
        val totalMin = (epochMs / 60000L) + zoneOffsetMinutes
        return (totalMin % 1440 + 1440).toInt() % 1440
    }
}
