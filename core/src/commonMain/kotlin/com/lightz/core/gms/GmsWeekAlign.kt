package com.lightz.core.gms

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.isoDayNumber

/**
 * 研究生课表的教学周对齐。
 *
 * 移植自 ZZULIpocket 083df79 `GmsWeekAlign`（MIT，Copyright (c) 2026 3beuml）。
 * 日期使用 kotlinx.datetime，反推与锚点规则不变。
 *
 * 研究生教务只给「周次区间 + 星期 + 节次」，不给日期。用「本周课表」和整学期课表比对，
 * 命中且唯一的那一周才写成锚点；之后按第 1 周周一推算，避免每天重猜导致错位。
 */
object GmsWeekAlign {

    data class Guess(val week: Int?, val unique: Boolean) {
        fun anchoredWeekOrNull(): Int? = week?.takeIf { unique }
    }

    fun key(weekday: Int, period: Int, courseName: String): String =
        "$weekday|$period|${courseName.trim()}"

    fun guess(termEntries: List<GmsWeekEntry>, currentWeekEntries: List<GmsGradLesson>): Guess {
        if (termEntries.isEmpty() || currentWeekEntries.isEmpty()) return Guess(null, false)
        val today = currentWeekEntries.map { key(it.weekday, it.period, it.courseName) }.toSet()
        if (today.isEmpty()) return Guess(null, false)
        val byWeek: Map<Int, Set<String>> = termEntries
            .groupBy { it.weekIndex }
            .mapValues { (_, list) -> list.map { key(it.weekday, it.period, it.courseName) }.toSet() }

        val exact = byWeek.filterValues { it == today }.keys
        if (exact.size == 1) return Guess(exact.first(), unique = true)
        if (exact.size > 1) return Guess(null, unique = false)

        val scored = byWeek.mapNotNull { (week, keys) ->
            val inter = keys.count { it in today }
            if (inter == 0) return@mapNotNull null
            Triple(week, (keys - today).size + (today - keys).size, inter)
        }.sortedWith(compareBy({ it.second }, { -it.third }, { it.first }))
        val best = scored.firstOrNull() ?: return Guess(null, false)
        val second = scored.getOrNull(1)
        return Guess(best.first, unique = second == null || second.second > best.second)
    }

    fun weekIndexAt(weekOneMonday: LocalDate, today: LocalDate): Int {
        val days = weekOneMonday.daysUntil(today)
        return floorDiv(days.toLong(), 7L).toInt() + 1
    }

    /**
     * 反推当前教学周。先用 [guess]；没有唯一周时退回命中数最多的一周。
     * 全不命中返回 null。要写锚点请用 [guess] 的 [Guess.anchoredWeekOrNull]。
     */
    fun currentWeekIndex(
        termEntries: List<GmsWeekEntry>,
        currentWeekEntries: List<GmsGradLesson>,
    ): Int? {
        guess(termEntries, currentWeekEntries).week?.let { return it }
        val todayKeys = currentWeekEntries
            .map { key(it.weekday, it.period, it.courseName) }
            .toSet()
        if (todayKeys.isEmpty()) return null
        return termEntries
            .groupBy { it.weekIndex }
            .mapValues { (_, list) -> list.map { key(it.weekday, it.period, it.courseName) }.toSet() }
            .map { (week, keys) -> week to keys.count { it in todayKeys } }
            .filter { it.second > 0 }
            .maxByOrNull { it.second }
            ?.first
    }

    fun weekOneMonday(today: LocalDate, currentWeek: Int): LocalDate {
        val monday = previousOrSameMonday(today)
        return monday.minus(DatePeriod(days = 7 * (currentWeek - 1).coerceAtLeast(0)))
    }

    private fun previousOrSameMonday(today: LocalDate): LocalDate {
        val diff = today.dayOfWeek.isoDayNumber - DayOfWeek.MONDAY.isoDayNumber
        return today.minus(DatePeriod(days = diff))
    }

    private fun floorDiv(dividend: Long, divisor: Long): Long {
        var quotient = dividend / divisor
        if (dividend % divisor != 0L && dividend < 0) quotient -= 1
        return quotient
    }
}
