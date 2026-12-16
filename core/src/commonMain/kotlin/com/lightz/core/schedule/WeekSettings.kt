package com.lightz.core.schedule

import kotlinx.datetime.*

enum class WeekStartDay(val isoDay: Int, val label: String) {
    MONDAY(1, "周一"),
    SUNDAY(7, "周日"),
}

enum class WeekSource {
    CALENDAR,
    USER,
    INFERRED,
}

data class WeekSettings(
    val weekOneStart: LocalDate? = null,
    val startDay: WeekStartDay = WeekStartDay.MONDAY,
    val totalWeeks: Int? = null,
    val confirmed: Boolean = false,
    val source: WeekSource = WeekSource.INFERRED,
)

object WeekMath {

    fun startOfWeek(date: LocalDate, startDay: WeekStartDay): LocalDate {
        val target = if (startDay == WeekStartDay.MONDAY) DayOfWeek.MONDAY else DayOfWeek.SUNDAY
        val diff = ((date.dayOfWeek.isoDayNumber - target.isoDayNumber) + 7) % 7
        return date.minus(DatePeriod(days = diff))
    }

    fun weekOneStart(today: LocalDate, currentWeek: Int, startDay: WeekStartDay): LocalDate =
        startOfWeek(today, startDay).minus(DatePeriod(days = 7 * (currentWeek - 1).coerceAtLeast(0)))

    fun weekIndexAt(weekOneStart: LocalDate, today: LocalDate): Int {
        val days = today.toEpochDays() - weekOneStart.toEpochDays()
        return days.floorDiv(7) + 1
    }

    fun dateOf(
        weekOneStart: LocalDate,
        week: Int,
        weekday: Int,
        startDay: WeekStartDay,
    ): LocalDate = weekOneStart
        .plus(DatePeriod(days = 7 * (week - 1)))
        .plus(DatePeriod(days = offsetOf(weekday, startDay)))

    fun offsetOf(weekday: Int, startDay: WeekStartDay): Int {
        val w = weekday.coerceIn(1, 7)
        return ((w - startDay.isoDay) % 7 + 7) % 7
    }
}
