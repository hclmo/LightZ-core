package com.lightz.core.schedule

import kotlinx.datetime.*

object ScheduleText {

    val WEEKDAY_NAMES = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

    fun weekdayName(weekday: Int): String =
        WEEKDAY_NAMES.getOrElse(weekday - 1) { "第${weekday}天" }

    fun mondayOf(startDate: LocalDate?, week: Int): LocalDate? {
        if (startDate == null || week < 1) return null
        val anchor = startDate.minus(kotlinx.datetime.DatePeriod(days = startDate.dayOfWeek.isoDayNumber - 1))
        return anchor.plus(kotlinx.datetime.DatePeriod(days = 7 * (week - 1)))
    }

    fun dayLabel(date: LocalDate): String =
        "${date.month.number.toString().padStart(2, '0')}-${date.dayOfMonth.toString().padStart(2, '0')}"

    fun compressWeeks(weeks: List<Int>): String {
        val w = weeks.filter { it > 0 }.distinct().sorted()
        if (w.isEmpty()) return "—"

        val odds = w.filter { it % 2 == 1 }
        val evens = w.filter { it % 2 == 0 }

        for ((major, other, label) in listOf(
            Triple(odds, evens, "单周"),
            Triple(evens, odds, "双周"),
        )) {
            if (major.size >= 3 && isContiguousStep2(major) && other.size <= 3) {
                val main = "${major.first()}-${major.last()}周（$label）"
                if (other.isEmpty()) return main
                val extra = if (other.size == 1) "第${other.first()}周" else rangeText(other) + "周"
                return "$main + $extra"
            }
        }

        return rangeText(w) + "周"
    }

    private fun isContiguousStep2(w: List<Int>): Boolean =
        w.zipWithNext().all { (a, b) -> b - a == 2 }

    private fun rangeText(w: List<Int>): String {
        val parts = mutableListOf<String>()
        var start = w.first()
        var prev = w.first()
        for (i in 1 until w.size) {
            val cur = w[i]
            if (cur == prev + 1) {
                prev = cur
                continue
            }
            parts += if (start == prev) "$start" else "$start-$prev"
            start = cur
            prev = cur
        }
        parts += if (start == prev) "$start" else "$start-$prev"
        return parts.joinToString(", ")
    }

    fun timeSlots(slots: List<Triple<Int, Int, Int>>): String {
        if (slots.isEmpty()) return "—"
        return slots.distinct()
            .sortedWith(compareBy({ it.first }, { it.second }))
            .joinToString(" · ") { (weekday, start, end) ->
                val unitText = if (start == end) "${start}节" else "$start-${end}节"
                "${weekdayName(weekday)} $unitText"
            }
    }

    fun timeOfDay(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val m = Regex("T(\\d{2}):(\\d{2})").find(raw) ?: return null
        return "${m.groupValues[1]}:${m.groupValues[2]}"
    }

    fun tidyPlace(raw: String?): String? {
        val t = raw?.trim().orEmpty()
        if (t.isEmpty()) return null
        val tokens = t.replace('_', ' ')
            .split(' ')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return null
        val out = mutableListOf<String>()
        tokens.forEach { token ->
            if (out.lastOrNull() != token) out += token
        }
        return out.joinToString(" ").ifBlank { null }
    }
}
