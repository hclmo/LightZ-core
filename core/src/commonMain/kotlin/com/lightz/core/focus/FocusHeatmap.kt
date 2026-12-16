package com.lightz.core.focus

import kotlinx.datetime.*

data class HeatmapWeek(val days: List<LocalDate?>) {
    val firstDay: LocalDate? get() = days.firstOrNull { it != null }
}

object FocusHeatmap {

    const val DEFAULT_WEEKS = 53

    fun build(today: LocalDate, weeks: Int = DEFAULT_WEEKS): List<HeatmapWeek> {
        if (weeks <= 0) return emptyList()
        val lastWeekStart = FocusStats.weekStart(today)
        val firstWeekStart = lastWeekStart.minus(DatePeriod(days = 7 * (weeks - 1)))
        return (0 until weeks).map { w ->
            val weekStart = firstWeekStart.plus(DatePeriod(days = 7 * w))
            HeatmapWeek(
                days = (0..6).map { offset ->
                    val day = weekStart.plus(DatePeriod(days = offset))
                    if (day > today) null else day
                },
            )
        }
    }

    fun monthLabel(week: HeatmapWeek): String? {
        val day = week.days.filterNotNull().firstOrNull { it.dayOfMonth == 1 } ?: return null
        return "${day.monthNumber}月"
    }

    fun intensity(tier: Int): Float = when {
        tier <= 0 -> 0f
        tier == 1 -> 0.25f
        tier == 2 -> 0.45f
        tier == 3 -> 0.7f
        else -> 1f
    }

    fun streak(secondsByDay: Map<LocalDate, Int>, today: LocalDate): Int {
        var day = today
        var n = 0
        while ((secondsByDay[day] ?: 0) > 0) {
            n++
            day = day.minus(DatePeriod(days = 1))
        }
        return n
    }
}
