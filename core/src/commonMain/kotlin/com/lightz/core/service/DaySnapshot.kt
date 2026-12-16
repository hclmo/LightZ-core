package com.lightz.core.service

import com.lightz.core.schedule.*
import com.lightz.core.widgets.WidgetSchedule
import kotlinx.datetime.*

data class DaySnapshot(
    val date: LocalDate,
    val semester: Semester?,
    val week: Int?,
    val remaining: List<Session>,
    val currentIds: Set<String>,
    val finished: Boolean,
    val following: Pair<LocalDate, Session>?,
    val fetchedAt: Long?,
)

suspend fun LightZClient.daySnapshot(instant: Instant = Clock.System.now()): DaySnapshot {
    val now = instant.toLocalDateTime(TimeZone.of("Asia/Shanghai"))
    val date = now.date
    val term = agenda.currentSemester()
    val week = agenda.weekOf(date)
    val periods = schedule.periods()
    val minute = now.hour * 60 + now.minute
    val current = mutableSetOf<String>()
    val today = agenda.sessionsOn(date)
    val remaining = today.filter { session ->
        val slot = WidgetSchedule.toCourse(session, periods) ?: return@filter true
        if (minute in slot.startMin until slot.endMin) current += session.id
        minute < slot.endMin
    }
    val following = if (remaining.isEmpty() && term?.startDate != null) {
        val startDay = if (term.weekStartOnSunday) WeekStartDay.SUNDAY else WeekStartDay.MONDAY
        val anchor = WeekMath.startOfWeek(term.startDate, startDay)
        term.weekIndices.sorted().asSequence().filter { it >= (week ?: 1) }.firstNotNullOfOrNull { index ->
            schedule.sessionsOfWeek(term.id, index).map { session ->
                WeekMath.dateOf(anchor, index, session.weekday, startDay) to session
            }.filter { it.first > date }.minWithOrNull(compareBy({ it.first }, { it.second.startUnit }))
        }
    } else null
    return DaySnapshot(date, term, week, remaining, current, today.isNotEmpty() && remaining.isEmpty(),
        following, term?.let { schedule.lastFetchedAt(it.id) })
}
