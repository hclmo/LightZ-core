package com.lightz.core.service

import com.lightz.core.plans.Plan
import com.lightz.core.plans.PlanColor
import com.lightz.core.plans.PlanConflict
import com.lightz.core.plans.PlanRules
import com.lightz.core.plans.PlanSpec
import com.lightz.core.schedule.Period
import com.lightz.core.schedule.Semester
import com.lightz.core.schedule.Session
import com.lightz.core.schedule.toSlotLines
import com.lightz.core.schedule.SlotLine
import com.lightz.core.storage.ScheduleStore
import com.lightz.core.sync.SyncError
import com.lightz.core.sync.SyncPolicy
import com.lightz.core.sync.SyncState
import com.lightz.core.sync.Snapshot

/** 教务数据源（由网络接入实现注入）。 */
interface TimetableSource {
    suspend fun fetchSemesters(): List<Semester>
    suspend fun fetchTimetable(semesterId: Int): Pair<List<Session>, List<Period>>
    val sourceKey: String
}

/** 课表仓库：读写本地快照，显式刷新，失败不覆盖旧值。 */
class ScheduleRepository(
    private val store: ScheduleStore,
    private val source: TimetableSource? = null,
) {
    suspend fun semesters(): List<Semester> = store.semesters()

    suspend fun periods(): List<Period> = store.periods()

    /** 教务 + 自定义日程合并，按节次排序。 */
    suspend fun sessionsOfWeek(semesterId: Int, weekIndex: Int): List<Session> {
        val eas = store.sessions("eas", semesterId).filter { it.weekIndex == weekIndex }
        val custom = store.plans(semesterId)
            .filter { weekIndex in it.weeks }
            .map { it.toSession(weekIndex) }
        return (eas + custom).distinctBy { it.id }.sortedBy { it.startUnit }
    }

    suspend fun sessionsOn(semesterId: Int, weekIndex: Int, weekday: Int): List<Session> =
        sessionsOfWeek(semesterId, weekIndex).filter { it.weekday == weekday }

    suspend fun courses(semesterId: Int): List<com.lightz.core.schedule.Course> {
        val sessions = store.sessions("eas", semesterId)
        return sessions.groupBy { it.courseCode.ifBlank { it.courseName } }
            .map { (code, list) ->
                com.lightz.core.schedule.Course(
                    key = code,
                    semesterId = semesterId,
                    code = code,
                    nameZh = list.first().courseName,
                    credits = 0.0,
                    openDepartment = null,
                    teachers = list.mapNotNull { it.teacherName }.distinct(),
                    sessions = list,
                )
            }
    }

    suspend fun slotLines(semesterId: Int, courseCode: String): List<SlotLine> =
        store.sessions("eas", semesterId)
            .filter { it.courseCode == courseCode }
            .toSlotLines()

    suspend fun plans(semesterId: Int): List<Plan> = store.plans(semesterId)

    suspend fun planConflicts(spec: PlanSpec): List<PlanConflict> =
        PlanRules.conflicts(spec, store.sessions("eas", spec.semesterId) +
            store.plans(spec.semesterId).flatMap { p -> p.weeks.map { w -> p.toSession(w) } })

    suspend fun savePlan(spec: PlanSpec): Plan {
        val code = spec.code ?: "plan-${spec.name.hashCode().toString(16)}-${spec.startUnit}-${spec.weekday}"
        val plan = Plan(
            code = code,
            semesterId = spec.semesterId,
            name = spec.name,
            weekday = spec.weekday,
            startUnit = spec.startUnit,
            endUnit = spec.endUnit,
            weeks = spec.weeks,
            roomText = spec.roomText,
            colorKey = spec.colorKey,
        )
        store.savePlan(plan)
        return plan
    }

    suspend fun deletePlan(code: String, semesterId: Int) = store.deletePlan(code, semesterId)

    /** 是否需要刷新（TTL + 从未同步）。 */
    suspend fun needsRefresh(semesterId: Int, now: Long): Boolean {
        val src = source ?: return false
        return SyncPolicy.shouldRefresh(now, store.lastFetchedAt(src.sourceKey, semesterId))
    }

    /** 刷新：成功原子替换教务层，失败返回错误且保留旧缓存。 */
    suspend fun refresh(semesterId: Int, now: Long): Snapshot<List<Session>> {
        val src = source ?: return Snapshot(SyncState.NEVER_SYNCED, null, null, SyncError.WebOnly)
        return try {
            val (sessions, periods) = src.fetchTimetable(semesterId)
            store.replaceSessions(src.sourceKey, semesterId, sessions)
            if (periods.isNotEmpty()) store.savePeriods(periods)
            store.markFetched(src.sourceKey, semesterId, now)
            Snapshot(
                state = if (sessions.isEmpty()) SyncState.EMPTY_CONFIRMED else SyncState.HAS_DATA,
                data = sessions,
                lastFetchedAt = now,
                lastError = null,
            )
        } catch (e: Exception) {
            val cached = store.sessions(src.sourceKey, semesterId)
            Snapshot(
                state = if (cached.isEmpty()) SyncState.NEVER_SYNCED else SyncState.HAS_DATA,
                data = cached.takeIf { it.isNotEmpty() },
                lastFetchedAt = store.lastFetchedAt(src.sourceKey, semesterId),
                lastError = SyncError.ServiceUnavailable,
            )
        }
    }

    private fun Plan.toSession(weekIndex: Int) = Session(
        id = "custom-$code-w$weekIndex",
        semesterId = semesterId,
        source = "custom",
        courseCode = code,
        courseName = name,
        weekIndex = weekIndex,
        weekday = weekday,
        startUnit = startUnit,
        endUnit = endUnit,
        date = null,
        startTime = null,
        endTime = null,
        teacherName = null,
        roomText = roomText,
        campusText = null,
        color = colorKey ?: PlanColor.DEFAULT.name,
    )
}
