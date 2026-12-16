package com.lightz.core.service

import com.lightz.core.schedule.Semester
import com.lightz.core.schedule.Session
import com.lightz.core.schedule.WeekAlignment
import com.lightz.core.schedule.WeekMath
import com.lightz.core.schedule.WeekSettings
import com.lightz.core.schedule.WeekStartDay
import com.lightz.core.storage.ScheduleStore
import com.lightz.core.widgets.WidgetCourse
import com.lightz.core.widgets.WidgetNextClassPlan
import com.lightz.core.widgets.WidgetSchedule
import com.lightz.core.widgets.WidgetTwoDayPlan
import kotlinx.datetime.*

/** 今日/小组件统一口径：所有"今天有什么课"从这里出。 */
class AgendaService(
    private val store: ScheduleStore,
) {
    /** 某天属于第几教学周；学期外返回 null。 */
    suspend fun weekOf(date: LocalDate): Int? {
        val sem = currentSemester() ?: return null
        return WeekAlignment.indexOf(sem.startDate, sem.weekStartOnSunday, sem.weekIndices, date)
    }

    suspend fun currentSemester(): Semester? =
        store.semesters().firstOrNull { it.isCurrent } ?: store.semesters().maxByOrNull { it.id }

    /** 某天的全部课程（教务 + 自定义），按节次排序。 */
    suspend fun sessionsOn(date: LocalDate): List<Session> {
        val sem = currentSemester() ?: return emptyList()
        val week = WeekAlignment.indexOf(sem.startDate, sem.weekStartOnSunday, sem.weekIndices, date) ?: return emptyList()
        val eas = store.sessions("eas", sem.id).filter { it.weekIndex == week && it.weekday == date.dayOfWeek.value }
        val custom = store.plans(sem.id)
            .filter { week in it.weeks && it.weekday == date.dayOfWeek.value }
            .map { p -> Session(
                id = "custom-${p.code}-w$week",
                semesterId = p.semesterId,
                source = "custom",
                courseCode = p.code,
                courseName = p.name,
                weekIndex = week,
                weekday = p.weekday,
                startUnit = p.startUnit,
                endUnit = p.endUnit,
                date = null, startTime = null, endTime = null,
                teacherName = null, roomText = p.roomText, campusText = null,
                color = p.colorKey,
            ) }
        return (eas + custom).distinctBy { it.id }.sortedBy { it.startUnit }
    }

    /** 某天课程转小组件课程（用节次表补时间）。 */
    suspend fun widgetCoursesOn(date: LocalDate): List<WidgetCourse> {
        val periods = store.periods()
        return sessionsOn(date).mapNotNull { WidgetSchedule.toCourse(it, periods) }
    }

    /** 2×2「下一节课」内容。 */
    suspend fun nextClassPlan(today: LocalDate, nowMin: Int): WidgetNextClassPlan {
        val week = weekOf(today)
        val todayCourses = widgetCoursesOn(today)
        val tomorrowCourses = widgetCoursesOn(today.plus(1, DateTimeUnit.DAY))
        val hasSchedule = store.sessions("eas", currentSemester()?.id ?: 0).isNotEmpty()
        return WidgetSchedule.nextClassPlan(hasSchedule, week, todayCourses, tomorrowCourses, nowMin)
    }

    /** 4×2「今明课表」内容。 */
    suspend fun twoDayPlan(today: LocalDate, nowMin: Int): WidgetTwoDayPlan {
        val week = weekOf(today)
        val tomorrow = today.plus(1, DateTimeUnit.DAY)
        val hasSchedule = store.sessions("eas", currentSemester()?.id ?: 0).isNotEmpty()
        return WidgetSchedule.twoDayPlan(
            hasSchedule = hasSchedule,
            week = week,
            todayDate = today,
            tomorrowDate = tomorrow,
            today = widgetCoursesOn(today),
            tomorrow = widgetCoursesOn(tomorrow),
            nowMin = nowMin,
        )
    }
}
