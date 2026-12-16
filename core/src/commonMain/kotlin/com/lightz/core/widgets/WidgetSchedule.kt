package com.lightz.core.widgets

import com.lightz.core.schedule.Period
import com.lightz.core.schedule.ScheduleText
import com.lightz.core.schedule.Session
import kotlinx.datetime.*

data class WidgetCourse(
    val code: String,
    val name: String,
    val place: String,
    val startMin: Int,
    val endMin: Int,
    val teacher: String? = null,
) {
    val startText: String get() = WidgetSchedule.clock(startMin)
    val endText: String get() = WidgetSchedule.clock(endMin)
    val rangeText: String get() = "$startText-$endText"
}

enum class WidgetCourseState {
    NOT_SYNCED,
    VACATION,
    HAS_COURSE,
    FINISHED_TODAY,
    NO_COURSE_TODAY,
}

data class WidgetCourseRow(
    val course: WidgetCourse,
    val place: String,
    val timeRange: String,
)

data class WidgetDayPlan(
    val header: String,
    val footer: String,
    val rows: List<WidgetCourseRow>,
    val emptyText: String = "",
)

data class WidgetTwoDayPlan(
    val week: String,
    val today: WidgetDayPlan,
    val tomorrow: WidgetDayPlan,
    val overlayTitle: String = "",
    val overlayMessage: String = "",
) {
    val hasOverlay: Boolean get() = overlayTitle.isNotBlank()
}

data class WidgetNextClassPlan(
    val header: String,
    val remaining: Int,
    val name: String,
    val timeRange: String,
    val place: String,
    val preview: String,
    val code: String,
    val statusTitle: String = "",
    val statusMessage: String = "",
    val isVacation: Boolean = false,
) {
    val isStatus: Boolean get() = statusTitle.isNotBlank()
    val hasCourse: Boolean get() = name.isNotBlank()
}

object WidgetSchedule {

    fun clock(minute: Int): String {
        val m = ((minute % 1440) + 1440) % 1440
        return "%02d:%02d".format(m / 60, m % 60)
    }

    fun weekdayName(weekday: Int): String =
        ScheduleText.WEEKDAY_NAMES.getOrElse(weekday - 1) { "第${weekday}天" }

    fun dateHeader(prefix: String, date: LocalDate): String =
        "$prefix ${date.month.number}.${date.dayOfMonth} ${weekdayName(date.dayOfWeek.isoDayNumber)}"

    fun weekLabel(week: Int?): String = if (week != null && week > 0) "第 $week 周" else ""

    fun toCourse(session: Session, periods: List<Period>): WidgetCourse? {
        val startPeriod = periods.firstOrNull { it.indexNo == session.startUnit }
        val endPeriod = periods.firstOrNull { it.indexNo == session.endUnit }
        val start = minuteOf(startPeriod?.startText ?: session.startTime) ?: return null
        val end = minuteOf(endPeriod?.endText ?: session.endTime) ?: return null
        if (end <= start) return null
        return WidgetCourse(
            code = session.courseCode,
            name = session.courseName,
            place = ScheduleText.tidyPlace(session.roomText ?: session.campusText).orEmpty(),
            startMin = start,
            endMin = end,
            teacher = session.teacherName?.takeIf { it.isNotBlank() },
        )
    }

    fun minuteOf(text: String?): Int? {
        val t = text?.trim().orEmpty()
        val parts = t.split(':')
        if (parts.size < 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].take(2).toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return h * 60 + m
    }

    fun notEnded(course: WidgetCourse, nowMin: Int): Boolean = nowMin < course.endMin

    fun remainingToday(today: List<WidgetCourse>, nowMin: Int): List<WidgetCourse> =
        today.filter { notEnded(it, nowMin) }.sortedBy { it.startMin }

    fun toRow(course: WidgetCourse): WidgetCourseRow = WidgetCourseRow(
        course = course,
        place = course.place,
        timeRange = course.rangeText,
    )

    fun state(
        hasSchedule: Boolean,
        week: Int?,
        today: List<WidgetCourse>,
        nowMin: Int,
    ): WidgetCourseState = when {
        !hasSchedule -> WidgetCourseState.NOT_SYNCED
        week == null -> WidgetCourseState.VACATION
        remainingToday(today, nowMin).isNotEmpty() -> WidgetCourseState.HAS_COURSE
        today.isNotEmpty() -> WidgetCourseState.FINISHED_TODAY
        else -> WidgetCourseState.NO_COURSE_TODAY
    }

    fun statusTitle(state: WidgetCourseState): String = when (state) {
        WidgetCourseState.NOT_SYNCED -> "还没有课表数据"
        WidgetCourseState.VACATION -> "假期中"
        WidgetCourseState.HAS_COURSE -> ""
        WidgetCourseState.FINISHED_TODAY, WidgetCourseState.NO_COURSE_TODAY -> "无课程"
    }

    fun statusMessage(state: WidgetCourseState): String = when (state) {
        WidgetCourseState.NOT_SYNCED -> "打开 App 同步课表后显示"
        WidgetCourseState.VACATION -> "期待新学期"
        else -> ""
    }

    fun twoDayPlan(
        hasSchedule: Boolean,
        week: Int?,
        todayDate: LocalDate,
        tomorrowDate: LocalDate,
        today: List<WidgetCourse>,
        tomorrow: List<WidgetCourse>,
        nowMin: Int,
        maxRows: Int = 2,
    ): WidgetTwoDayPlan {
        val courses = today.sortedBy { it.startMin }
        val st = state(hasSchedule, week, courses, nowMin)
        val weekText = weekLabel(week)
        val take = maxRows.coerceAtLeast(1)

        if (st == WidgetCourseState.VACATION || st == WidgetCourseState.NOT_SYNCED) {
            return WidgetTwoDayPlan(
                week = "",
                today = WidgetDayPlan(header = dateHeader("今天", todayDate), footer = "", rows = emptyList()),
                tomorrow = WidgetDayPlan(header = dateHeader("明天", tomorrowDate), footer = "", rows = emptyList()),
                overlayTitle = statusTitle(st),
                overlayMessage = statusMessage(st),
            )
        }

        val todayRows = remainingToday(courses, nowMin)
        val tomorrowRows = tomorrow.sortedBy { it.startMin }

        return WidgetTwoDayPlan(
            week = weekText,
            today = WidgetDayPlan(
                header = dateHeader("今天", todayDate),
                footer = if (todayRows.isEmpty()) "" else "剩余 ${todayRows.size} 节",
                rows = todayRows.take(take).map(::toRow),
                emptyText = if (todayRows.isEmpty()) "无课程" else "",
            ),
            tomorrow = WidgetDayPlan(
                header = dateHeader("明天", tomorrowDate),
                footer = if (tomorrowRows.isEmpty()) "" else "共有 ${tomorrowRows.size} 节",
                rows = tomorrowRows.take(take).map(::toRow),
                emptyText = if (tomorrowRows.isEmpty()) "无课程" else "",
            ),
        )
    }

    fun previewText(course: WidgetCourse): String = "→ ${course.startText} ${course.name}"

    fun nextClassPlan(
        hasSchedule: Boolean,
        week: Int?,
        today: List<WidgetCourse>,
        tomorrow: List<WidgetCourse>,
        nowMin: Int,
        previewRows: Int = 1,
    ): WidgetNextClassPlan {
        val courses = today.sortedBy { it.startMin }
        val st = state(hasSchedule, week, courses, nowMin)
        val weekSuffix = weekLabel(week).let { if (it.isBlank()) "" else " · $it" }

        if (st == WidgetCourseState.NOT_SYNCED || st == WidgetCourseState.VACATION) {
            return WidgetNextClassPlan(
                header = "", remaining = 0, name = "", timeRange = "", place = "",
                preview = "", code = "",
                statusTitle = statusTitle(st), statusMessage = statusMessage(st),
                isVacation = st == WidgetCourseState.VACATION,
            )
        }

        val remain = remainingToday(courses, nowMin)
        if (remain.isNotEmpty()) return nextClassOf(remain, "今天$weekSuffix", previewRows)

        val tomorrowCourses = tomorrow.sortedBy { it.startMin }
        if (tomorrowCourses.isNotEmpty()) {
            return nextClassOf(tomorrowCourses, "明日预告$weekSuffix", previewRows)
        }

        return WidgetNextClassPlan(
            header = "", remaining = 0, name = "", timeRange = "", place = "",
            preview = "", code = "", statusTitle = statusTitle(st),
        )
    }

    private fun nextClassOf(
        courses: List<WidgetCourse>,
        header: String,
        previewRows: Int,
    ): WidgetNextClassPlan {
        val first = courses.first()
        return WidgetNextClassPlan(
            header = header,
            remaining = courses.size,
            name = first.name,
            timeRange = first.rangeText,
            place = first.place,
            preview = courses.drop(1)
                .take(previewRows.coerceAtLeast(0))
                .joinToString("   ") { previewText(it) },
            code = first.code,
        )
    }

    fun nextBoundaryMillis(today: List<WidgetCourse>, nowMin: Int, nowMillis: Long): Long? {
        val next = today.flatMap { listOf(it.startMin, it.endMin) }
            .filter { it > nowMin }
            .minOrNull() ?: return null
        val deltaMin = (next - nowMin).coerceAtMost(6 * 60)
        return nowMillis + deltaMin * 60_000L
    }

    const val COURSE_ROW_HEIGHT_DP = 46
    private const val MAX_STRETCH_DP = 12
    private const val SLACK_DP = 10
    private const val LIST_CHROME_DP = 66

    fun courseRowHeightDp(heightDp: Int, rowCount: Int, chromeDp: Int = LIST_CHROME_DP): Int {
        if (heightDp <= 0 || rowCount <= 0) return 0
        val area = heightDp - chromeDp - (rowCount - 1) - SLACK_DP
        val fit = area / rowCount
        return fit.coerceIn(COURSE_ROW_HEIGHT_DP, COURSE_ROW_HEIGHT_DP + MAX_STRETCH_DP)
    }

    fun columnRows(heightDp: Int): Int {
        if (heightDp <= 0) return 2
        return ((heightDp - LIST_CHROME_DP) / COURSE_ROW_HEIGHT_DP).coerceIn(1, 5)
    }

    fun nextClassPreviews(heightDp: Int): Int = when {
        heightDp <= 0 -> 1
        heightDp >= 105 -> 1
        else -> 0
    }

    fun nextClassDetail(heightDp: Int): RowDetail = when {
        heightDp <= 0 -> RowDetail.FULL
        heightDp >= 78 -> RowDetail.FULL
        else -> RowDetail.NAME
    }

    private const val BLOCK_CHROME_DP = 57

    fun blockHeightDp(heightDp: Int): Int {
        if (heightDp <= 0) return 0
        val fit = (heightDp - BLOCK_CHROME_DP - 4) / 2
        return fit.coerceIn(48, 51 + 18)
    }

    enum class RowDetail {
        NAME,
        FULL,
    }

    fun rowDetail(widthDp: Int): RowDetail = when {
        widthDp <= 0 -> RowDetail.FULL
        widthDp >= 120 -> RowDetail.FULL
        else -> RowDetail.NAME
    }
}
