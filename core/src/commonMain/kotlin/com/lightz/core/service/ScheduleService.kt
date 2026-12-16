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
import com.lightz.core.school.SchoolProfile
import com.lightz.core.storage.ScheduleStore
import com.lightz.core.sync.CoreError
import com.lightz.core.sync.SyncError
import com.lightz.core.sync.SyncPolicy
import com.lightz.core.sync.SyncState
import com.lightz.core.sync.Snapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.withLock
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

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
    private val includePlans: Boolean = true,
) {
    internal val writes = AccountWrites()
    private var generation = 0L
    private val sourceKey = source?.sourceKey ?: "eas"
    private val initialSync = kotlinx.coroutines.sync.Mutex()

    suspend fun syncAfterAuthorization(now: Long): Snapshot<List<Session>> = initialSync.withLock {
        val authorizedSource = source ?: return@withLock currentSnapshot(SyncError.WebOnly)
        val request = writes.write { generation }
        val terms = try {
            authorizedSource.fetchSemesters()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            return@withLock currentSnapshot(refreshError(error))
        }
        val current = terms.singleOrNull { it.isCurrent }
        if (current == null || terms.distinctBy { it.id }.size != terms.size ||
            terms.any { it.weekIndices.isEmpty() || it.weekIndices.any { week -> week <= 0 } }) {
            return@withLock currentSnapshot(SyncError.InvalidData)
        }
        refresh(current.id, now, request, terms, current.weekIndices.toSet())
    }

    private suspend fun saveSyncedSemesters(terms: List<Semester>, currentId: Int) {
        val existing = store.semesters().associateBy { it.id }
        val merged = (existing + terms.associateBy { it.id }).map { (id, term) ->
            val local = existing[id]
            term.copy(
                startDate = local?.startDate ?: term.startDate,
                endDate = local?.endDate ?: term.endDate,
                weekStartOnSunday = local?.weekStartOnSunday ?: term.weekStartOnSunday,
                isCurrent = id == currentId,
            )
        }
        store.saveSemesters(merged)
    }

    private suspend fun currentSnapshot(error: SyncError): Snapshot<List<Session>> = writes.write {
        val current = store.semesters().firstOrNull { it.isCurrent }
        if (current == null) Snapshot(SyncState.NEVER_SYNCED, null, null, error) else cached(current.id, error)
    }

    suspend fun setSemester(semester: Semester) = writes.write {
        val others = store.semesters().filterNot { it.id == semester.id }.map { it.copy(isCurrent = false) }
        if (store.periods().isEmpty()) store.savePeriods(SchoolProfile.PERIODS)
        store.saveSemesters(others + semester.copy(isCurrent = true))
    }

    suspend fun clearAcademicCache() = writes.write {
        generation++
        store.clearAcademicCache()
    }

    suspend fun lastFetchedAt(semesterId: Int): Long? = store.lastFetchedAt(sourceKey, semesterId)

    internal suspend fun hasSchedule(semesterId: Int): Boolean =
        lastFetchedAt(semesterId) != null || store.sessions(sourceKey, semesterId).isNotEmpty() ||
            (includePlans && store.plans(semesterId).isNotEmpty())

    suspend fun semesters(): List<Semester> = store.semesters()

    suspend fun periods(): List<Period> = store.periods()

    /** 教务 + 自定义日程合并，按节次排序。 */
    suspend fun sessionsOfWeek(semesterId: Int, weekIndex: Int): List<Session> {
        val academic = store.sessions(sourceKey, semesterId).filter { it.weekIndex == weekIndex }
        if (!includePlans) return academic.sortedBy { it.startUnit }
        val custom = store.plans(semesterId)
            .filter { weekIndex in it.weeks }
            .map { it.toSession(weekIndex) }
        return (academic + custom).distinctBy { it.source to it.id }.sortedBy { it.startUnit }
    }

    suspend fun sessionsOn(semesterId: Int, weekIndex: Int, weekday: Int): List<Session> =
        sessionsOfWeek(semesterId, weekIndex).filter { it.weekday == weekday }

    suspend fun courses(semesterId: Int): List<com.lightz.core.schedule.Course> {
        val sessions = store.sessions(sourceKey, semesterId)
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
        store.sessions(sourceKey, semesterId)
            .filter { it.courseCode.ifBlank { it.courseName } == courseCode }
            .toSlotLines()

    suspend fun plans(semesterId: Int): List<Plan> = store.plans(semesterId)

    suspend fun planConflicts(spec: PlanSpec): List<PlanConflict> =
        PlanRules.conflicts(spec, store.sessions(sourceKey, spec.semesterId) +
            store.plans(spec.semesterId).filterNot { it.code == spec.code }
                .flatMap { plan -> plan.weeks.map { plan.toSession(it) } })

    @OptIn(ExperimentalUuidApi::class)
    suspend fun savePlan(spec: PlanSpec): Plan = writes.write {
        require(spec.name.isNotBlank() && spec.code?.isBlank() != true)
        require(spec.weekday in 1..7 && spec.startUnit > 0 && spec.endUnit >= spec.startUnit)
        require(spec.weeks.isNotEmpty() && spec.weeks.all { it > 0 })
        val code = spec.code ?: "plan-${Uuid.random()}"
        val plan = Plan(
            code = code,
            semesterId = spec.semesterId,
            name = spec.name,
            weekday = spec.weekday,
            startUnit = spec.startUnit,
            endUnit = spec.endUnit,
            weeks = spec.weeks.distinct().sorted(),
            roomText = spec.roomText,
            colorKey = spec.colorKey,
        )
        store.savePlan(plan)
        plan
    }

    suspend fun deletePlan(code: String, semesterId: Int) = writes.write { store.deletePlan(code, semesterId) }

    /** 是否需要刷新（TTL + 从未同步）。 */
    suspend fun needsRefresh(semesterId: Int, now: Long): Boolean {
        val src = source ?: return false
        return SyncPolicy.shouldRefresh(now, store.lastFetchedAt(src.sourceKey, semesterId))
    }

    /** 刷新：成功原子替换教务层，失败返回错误且保留旧缓存。 */
    suspend fun refresh(semesterId: Int, now: Long): Snapshot<List<Session>> =
        refresh(semesterId, now, writes.write { generation })

    private suspend fun refresh(
        semesterId: Int,
        now: Long,
        request: Long,
        terms: List<Semester>? = null,
        allowedWeeks: Set<Int>? = null,
    ): Snapshot<List<Session>> {
        val src = source ?: return writes.write { cached(semesterId, SyncError.WebOnly) }
        val result = try {
            Result.success(src.fetchTimetable(semesterId))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(error)
        }
        return writes.write {
            currentCoroutineContext().ensureActive()
            if (request != generation) throw CancellationException("Cache cleared")
            val (raw, periods) = result.getOrElse { error ->
                return@write cached(if (terms == null) semesterId else currentSemesterId(semesterId), refreshError(error))
            }
            if (raw.any { it.semesterId != semesterId || it.weekday !in 1..7 || it.weekIndex < 1 ||
                    it.startUnit < 1 || it.endUnit < it.startUnit || it.courseName.isBlank() || it.id.isBlank() } ||
                raw.distinctBy { it.id }.size != raw.size ||
                (allowedWeeks != null && raw.any { it.weekIndex !in allowedWeeks })) {
                return@write cached(if (terms == null) semesterId else currentSemesterId(semesterId), SyncError.InvalidData)
            }
            val sessions = raw.map { it.copy(source = sourceKey) }
            store.saveSnapshot(sourceKey, semesterId, sessions, periods, now)
            if (terms != null) saveSyncedSemesters(terms, semesterId)
            Snapshot(
                state = if (sessions.isEmpty()) SyncState.EMPTY_CONFIRMED else SyncState.HAS_DATA,
                data = sessions,
                lastFetchedAt = now,
                lastError = null,
            )
        }
    }

    private suspend fun currentSemesterId(fallback: Int): Int =
        store.semesters().firstOrNull { it.isCurrent }?.id ?: fallback

    private fun refreshError(error: Throwable): SyncError = when (error) {
        is CoreError.ReLoginRequired -> SyncError.AuthorizationRequired
        is CoreError.Parse -> SyncError.InvalidData
        else -> SyncError.ServiceUnavailable
    }

    private suspend fun cached(semesterId: Int, error: SyncError): Snapshot<List<Session>> {
        val sessions = store.sessions(sourceKey, semesterId)
        val fetched = lastFetchedAt(semesterId)
        val state = when {
            sessions.isNotEmpty() -> SyncState.HAS_DATA
            fetched != null -> SyncState.EMPTY_CONFIRMED
            else -> SyncState.NEVER_SYNCED
        }
        return Snapshot(state, sessions.takeUnless { state == SyncState.NEVER_SYNCED }, fetched, error)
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
