package com.lightz.core.service

import com.lightz.core.schedule.Semester
import com.lightz.core.schedule.Session
import com.lightz.core.schedule.WeekAlignment
import com.lightz.core.storage.ScheduleStore
import com.lightz.core.widgets.WidgetCourse
import com.lightz.core.widgets.WidgetNextClassPlan
import com.lightz.core.widgets.WidgetSchedule
import com.lightz.core.widgets.WidgetTwoDayPlan
import kotlinx.datetime.*

/** 今日/小组件统一口径：所有"今天有什么课"从这里出。 */
class AgendaService(
    private val store: ScheduleStore,
    private val schedule: ScheduleRepository = ScheduleRepository(store),
) {
    private suspend fun hasSchedule(): Boolean = currentSemester()?.let { schedule.hasSchedule(it.id) } ?: false

    /** 某天属于第几教学周；学期外返回 null。 */
    suspend fun weekOf(date: LocalDate): Int? {
        val sem = currentSemester() ?: return null
        return WeekAlignment.indexOf(sem.startDate, sem.weekStartOnSunday, sem.weekIndices, date)
    }

    suspend fun currentSemester(): Semester? =
        store.semesters().firstOrNull { it.isCurrent }

    /** 某天的全部课程（教务 + 自定义），按节次排序。 */
    suspend fun sessionsOn(date: LocalDate): List<Session> {
        val sem = currentSemester() ?: return emptyList()
        val week = WeekAlignment.indexOf(sem.startDate, sem.weekStartOnSunday, sem.weekIndices, date) ?: return emptyList()
        return schedule.sessionsOn(sem.id, week, date.dayOfWeek.isoDayNumber)
    }

    /** 某天课程转小组件课程（用节次表补时间）。 */
    suspend fun widgetCoursesOn(date: LocalDate): List<WidgetCourse> {
        val periods = store.periods()
        return sessionsOn(date).mapNotNull { WidgetSchedule.toCourse(it, periods) }
    }

    /** 2×2「下一节课」内容。 */
    suspend fun nextClassPlan(today: LocalDate, nowMin: Int, previewRows: Int = 1): WidgetNextClassPlan {
        val week = weekOf(today)
        val periods = store.periods()
        val sessions = sessionsOn(today)
        val tomorrow = sessionsOn(today.plus(1, DateTimeUnit.DAY))
        val todayCourses = sessions.mapNotNull { WidgetSchedule.toCourse(it, periods) }
        val tomorrowCourses = tomorrow.mapNotNull { WidgetSchedule.toCourse(it, periods) }
        if (todayCourses.size != sessions.size || (WidgetSchedule.remainingToday(todayCourses, nowMin).isEmpty() &&
                tomorrowCourses.size != tomorrow.size)) {
            return WidgetNextClassPlan("", 0, "", "", "", "", "", statusTitle = "作息未知", statusMessage = "打开课表查看节次")
        }
        return WidgetSchedule.nextClassPlan(hasSchedule(), week, todayCourses, tomorrowCourses, nowMin, previewRows)
    }

    /** 4×2「今明课表」内容。 */
    suspend fun twoDayPlan(today: LocalDate, nowMin: Int, maxRows: Int = 2): WidgetTwoDayPlan {
        val week = weekOf(today)
        val tomorrow = today.plus(1, DateTimeUnit.DAY)
        val periods = store.periods()
        val sessions = sessionsOn(today)
        val nextSessions = sessionsOn(tomorrow)
        val todayCourses = sessions.mapNotNull { WidgetSchedule.toCourse(it, periods) }
        val tomorrowCourses = nextSessions.mapNotNull { WidgetSchedule.toCourse(it, periods) }
        val result = WidgetSchedule.twoDayPlan(
            hasSchedule = hasSchedule(),
            week = week,
            todayDate = today,
            tomorrowDate = tomorrow,
            today = todayCourses,
            tomorrow = tomorrowCourses,
            nowMin = nowMin,
            maxRows = maxRows,
        )
        return if (todayCourses.size != sessions.size || tomorrowCourses.size != nextSessions.size) {
            result.copy(overlayTitle = "作息未知", overlayMessage = "打开课表查看节次")
        } else result
    }
}
