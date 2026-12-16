package com.lightz.core.focus

import kotlinx.datetime.*

data class FocusRecord(
    val id: Long,
    val tagId: Long?,
    val tagName: String,
    val phase: Phase,
    val startedAt: Long,
    val endedAt: Long,
    val actualSeconds: Int,
    val completed: Boolean,
    val contextRef: String = "",
    val note: String = "",
)

data class FocusTotals(val seconds: Int = 0, val sessions: Int = 0) {
    val minutes: Int get() = seconds / 60

    operator fun plus(other: FocusTotals) =
        FocusTotals(seconds + other.seconds, sessions + other.sessions)

    companion object {
        val ZERO = FocusTotals()
    }
}

data class TagTotal(
    val tagId: Long?,
    val tagName: String,
    val totals: FocusTotals,
)

data class FocusSummary(
    val today: FocusTotals = FocusTotals.ZERO,
    val week: FocusTotals = FocusTotals.ZERO,
    val month: FocusTotals = FocusTotals.ZERO,
    val year: FocusTotals = FocusTotals.ZERO,
    val allTime: FocusTotals = FocusTotals.ZERO,
    val perTag: List<TagTotal> = emptyList(),
)

object FocusStats {

    const val DAY_START_HOUR = 4

    fun dayKey(epochMs: Long, offsetMinutes: Int): LocalDate {
        val totalMin = epochMs / 60000L + offsetMinutes
        val days = totalMin / 1440
        val hour = ((totalMin % 1440) + 1440) % 1440 / 60
        val date = LocalDate.fromEpochDays(days.toInt())
        return if (hour < DAY_START_HOUR) date.minus(DatePeriod(days = 1)) else date
    }

    fun dayStart(day: LocalDate, offsetMinutes: Int): Long =
        day.toEpochDays() * 86400000L + DAY_START_HOUR * 3600000L - offsetMinutes * 60000L

    fun dayEnd(day: LocalDate, offsetMinutes: Int): Long = dayStart(day.plus(DatePeriod(days = 1)), offsetMinutes)

    fun weekStart(day: LocalDate): LocalDate = com.lightz.core.schedule.WeekMath.startOfWeek(day, com.lightz.core.schedule.WeekStartDay.MONDAY)

    fun monthStart(day: LocalDate): LocalDate = LocalDate(day.year, day.monthNumber, 1)

    fun yearStart(day: LocalDate): LocalDate = LocalDate(day.year, 1, 1)

    fun inRange(records: List<FocusRecord>, fromMs: Long, toMs: Long): List<FocusRecord> =
        records.filter { it.startedAt >= fromMs && it.startedAt < toMs }

    fun focusRecords(records: List<FocusRecord>): List<FocusRecord> =
        records.filter { it.phase == Phase.FOCUS }

    fun totals(records: List<FocusRecord>): FocusTotals {
        var seconds = 0
        var sessions = 0
        focusRecords(records).forEach {
            seconds += it.actualSeconds.coerceAtLeast(0)
            if (it.completed) sessions++
        }
        return FocusTotals(seconds, sessions)
    }

    fun totalsBetween(records: List<FocusRecord>, fromMs: Long, toMs: Long): FocusTotals =
        totals(inRange(records, fromMs, toMs))

    fun byTag(records: List<FocusRecord>): List<TagTotal> =
        focusRecords(records)
            .groupBy { it.tagName.trim().ifEmpty { UNTAGGED } }
            .map { (name, group) ->
                TagTotal(
                    tagId = group.firstNotNullOfOrNull { it.tagId },
                    tagName = name,
                    totals = totals(group),
                )
            }
            .filter { it.totals.seconds > 0 || it.totals.sessions > 0 }
            .sortedWith(compareByDescending<TagTotal> { it.totals.seconds }.thenBy { it.tagName })

    const val UNTAGGED = "未分类"

    fun secondsByDay(records: List<FocusRecord>, offsetMinutes: Int): Map<LocalDate, Int> {
        val out = HashMap<LocalDate, Int>()
        focusRecords(records).forEach { r ->
            val key = dayKey(r.startedAt, offsetMinutes)
            out[key] = (out[key] ?: 0) + r.actualSeconds.coerceAtLeast(0)
        }
        return out
    }

    fun heatTier(seconds: Int): Int = when {
        seconds <= 0 -> 0
        seconds < 30 * 60 -> 1
        seconds < 60 * 60 -> 2
        seconds < 120 * 60 -> 3
        else -> 4
    }

    fun summarize(records: List<FocusRecord>, now: Long, offsetMinutes: Int): FocusSummary {
        val today = dayKey(now, offsetMinutes)
        return FocusSummary(
            today = totalsBetween(records, dayStart(today, offsetMinutes), dayEnd(today, offsetMinutes)),
            week = totalsBetween(records, dayStart(weekStart(today), offsetMinutes), dayEnd(today, offsetMinutes)),
            month = totalsBetween(records, dayStart(monthStart(today), offsetMinutes), dayEnd(today, offsetMinutes)),
            year = totalsBetween(records, dayStart(yearStart(today), offsetMinutes), dayEnd(today, offsetMinutes)),
            allTime = totals(records),
            perTag = byTag(records),
        )
    }

    fun humanDuration(seconds: Int): String {
        if (seconds <= 0) return "—"
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        return when {
            h > 0 && m > 0 -> "$h 小时 $m 分"
            h > 0 -> "$h 小时"
            m > 0 -> "$m 分钟"
            else -> "不到 1 分钟"
        }
    }
}
