package com.lightz.core.widgets

import com.lightz.core.service.AgendaService
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime

data class WidgetRefresh(val date: LocalDate, val minute: Int, val nextMillis: Long)

suspend fun AgendaService.widgetRefresh(nowMillis: Long): WidgetRefresh {
    val zone = TimeZone.of("Asia/Shanghai")
    val now = Instant.fromEpochMilliseconds(nowMillis).toLocalDateTime(zone)
    val minute = now.hour * 60 + now.minute
    val midnight = now.date.plus(1, DateTimeUnit.DAY).atStartOfDayIn(zone).toEpochMilliseconds()
    val boundary = WidgetSchedule.nextBoundaryMillis(
        widgetCoursesOn(now.date), minute, nowMillis - nowMillis.mod(60_000L),
    )
    return WidgetRefresh(now.date, minute, minOf(midnight, boundary ?: midnight))
}
