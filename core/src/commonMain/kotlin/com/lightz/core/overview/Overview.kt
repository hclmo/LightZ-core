package com.lightz.core.overview

import com.lightz.core.schedule.WeekMath
import com.lightz.core.schedule.WeekStartDay
import kotlinx.datetime.*

data class CalendarDay(
    val date: LocalDate,
    val inCurrentMonth: Boolean,
    val isToday: Boolean,
    val holidayName: String? = null,
    val isOff: Boolean = false,
)

data class Weather(val currentTemp: String, val high: String, val low: String, val text: String)

object Overview {

    fun threeWeekGrid(today: LocalDate): List<List<CalendarDay>> {
        val weekStart = WeekMath.startOfWeek(today, WeekStartDay.MONDAY)
        return (0 until 3).map { w ->
            (0 until 7).map { d ->
                val date = weekStart.plus(DatePeriod(days = w * 7 + d - 7))
                CalendarDay(date = date, inCurrentMonth = date.month == today.month, isToday = date == today)
            }
        }
    }

    fun monthGrid(month: YearMonth, today: LocalDate): List<List<CalendarDay>> {
        val first = LocalDate(month.year, month.month, 1)
        val start = WeekMath.startOfWeek(first, WeekStartDay.MONDAY)
        val last = LocalDate(month.year, month.month, month.length())
        val endWeek = WeekMath.startOfWeek(last, WeekStartDay.MONDAY)
        val weeks = mutableListOf<List<CalendarDay>>()
        var current = start
        while (current <= endWeek) {
            val week = (0 until 7).map { d ->
                val date = current.plus(DatePeriod(days = d))
                CalendarDay(date = date, inCurrentMonth = date.month == month.month, isToday = date == today)
            }
            weeks += week
            current = current.plus(DatePeriod(days = 7))
        }
        return weeks
    }

    fun nextHoliday(holidays: Map<LocalDate, String>, today: LocalDate): Pair<LocalDate, String>? =
        holidays.filterKeys { it >= today }
            .minByOrNull { it.key }
            ?.let { it.key to it.value }
}

data class YearMonth(val year: Int, val month: Month) {
    fun length(): Int = when (month.number) {
        1, 3, 5, 7, 8, 10, 12 -> 31
        4, 6, 9, 11 -> 30
        2 -> if (year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)) 29 else 28
        else -> 30
    }
}
