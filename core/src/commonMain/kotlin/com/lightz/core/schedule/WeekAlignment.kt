package com.lightz.core.schedule

import kotlinx.datetime.*

object WeekAlignment {

    fun currentWeek(currentWeek: Int?, firstWeek: Int?): Int = currentWeek ?: firstWeek ?: 1

    fun needsRealign(resolvedOn: LocalDate?, today: LocalDate): Boolean = resolvedOn != today

    fun realigned(
        resolvedOn: LocalDate?,
        today: LocalDate,
        storedWeek: Int,
        currentWeek: Int?,
        firstWeek: Int?,
    ): Int = if (needsRealign(resolvedOn, today)) currentWeek(currentWeek, firstWeek) else storedWeek

    fun indexOf(
        startDate: LocalDate?,
        weekStartOnSunday: Boolean,
        weekIndices: List<Int>,
        date: LocalDate,
    ): Int? {
        if (startDate == null) return null
        val days = alignToWeekStart(date, weekStartOnSunday).toEpochDays() -
            alignToWeekStart(startDate, weekStartOnSunday).toEpochDays()
        if (days < 0) return null
        val idx = days / 7 + 1
        return if (idx in weekIndices) idx else null
    }

    private fun alignToWeekStart(date: LocalDate, sundayStart: Boolean): LocalDate {
        val target = if (sundayStart) DayOfWeek.SUNDAY else DayOfWeek.MONDAY
        val diff = ((date.dayOfWeek.isoDayNumber - target.isoDayNumber) + 7) % 7
        return date.minus(DatePeriod(days = diff))
    }
}
