package com.lightz.core.android.db

import com.lightz.core.card.CardTransaction
import com.lightz.core.energy.EnergySample
import com.lightz.core.focus.FocusRecord
import com.lightz.core.focus.Phase
import com.lightz.core.focus.TimerSnapshot
import com.lightz.core.plans.Plan
import com.lightz.core.schedule.Period
import com.lightz.core.schedule.Semester
import com.lightz.core.schedule.Session
import com.lightz.core.storage.CardStore
import com.lightz.core.storage.EnergyStore
import com.lightz.core.storage.FocusStore
import com.lightz.core.storage.ScheduleStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalDate

private fun String.toWeeks(): List<Int> = split(',').mapNotNull { it.toIntOrNull() }
private fun List<Int>.toWeeksString(): String = joinToString(",")

class RoomScheduleStore(private val dao: ScheduleDao) : ScheduleStore {
    override suspend fun semesters() = dao.semesters().map { e ->
        Semester(e.id, e.nameZh, e.schoolYear, e.startDate?.let { LocalDate.parse(it) }, e.endDate?.let { LocalDate.parse(it) }, e.weekStartOnSunday, e.weekIndices.toWeeks(), e.isCurrent)
    }
    override suspend fun saveSemesters(list: List<Semester>) = dao.saveSemesters(list.map { s ->
        SemesterEntity(s.id, s.nameZh, s.schoolYear, s.startDate?.toString(), s.endDate?.toString(), s.weekStartOnSunday, s.weekIndices.toWeeksString(), s.isCurrent)
    })
    override suspend fun periods() = dao.periods().map { Period(it.indexNo, it.nameZh, it.startTime, it.endTime, it.dayPart, it.segmentIndex) }
    override suspend fun savePeriods(list: List<Period>) = dao.savePeriods(list.map { PeriodEntity(it.indexNo, it.nameZh, it.startTime, it.endTime, it.dayPart, it.segmentIndex) })
    override suspend fun sessions(source: String, semesterId: Int) = dao.sessions(source, semesterId).map { e ->
        Session(e.id, e.semesterId, e.source, e.courseCode, e.courseName, e.weekIndex, e.weekday, e.startUnit, e.endUnit, e.date, e.startTime, e.endTime, e.teacherName, e.roomText, e.campusText, e.color)
    }
    private fun Session.entity(source: String, semesterId: Int) = SessionEntity(
        id, source, semesterId, courseCode, courseName, weekIndex, weekday, startUnit, endUnit,
        date, startTime, endTime, teacherName, roomText, campusText, color,
    )
    override suspend fun replaceSessions(source: String, semesterId: Int, list: List<Session>) =
        dao.replaceSessions(source, semesterId, list.map { it.entity(source, semesterId) })
    override suspend fun saveSnapshot(source: String, semesterId: Int, list: List<Session>, periods: List<Period>, at: Long) =
        dao.saveSnapshot(
            SyncStateEntity(source, semesterId, at), list.map { it.entity(source, semesterId) },
            periods.map { PeriodEntity(it.indexNo, it.nameZh, it.startTime, it.endTime, it.dayPart, it.segmentIndex) },
        )
    override suspend fun plans(semesterId: Int) = dao.plans(semesterId).map { e ->
        Plan(e.code, e.semesterId, e.name, e.weekday, e.startUnit, e.endUnit, e.weeks.toWeeks(), e.roomText, e.colorKey)
    }
    override suspend fun savePlan(plan: Plan) = dao.savePlan(PlanEntity(plan.code, plan.semesterId, plan.name, plan.weekday, plan.startUnit, plan.endUnit, plan.weeks.toWeeksString(), plan.roomText, plan.colorKey))
    override suspend fun deletePlan(code: String, semesterId: Int) = dao.deletePlan(code, semesterId)
    override suspend fun lastFetchedAt(source: String, semesterId: Int) = dao.lastFetchedAt(source, semesterId)
    override suspend fun markFetched(source: String, semesterId: Int, at: Long) = dao.markFetched(SyncStateEntity(source, semesterId, at))
    override suspend fun clearAcademicCache() = dao.clearAcademicCache()
    override suspend fun clearAccountData() = dao.clearAccountData()
}

class RoomFocusStore(private val dao: FocusDao) : FocusStore {
    override fun records(): Flow<List<FocusRecord>> = dao.records().map { list -> list.map { e ->
        FocusRecord(e.id, e.tagId, e.tagName, Phase.fromDb(e.phase), e.startedAt, e.endedAt, e.actualSeconds, e.completed, e.contextRef, e.note)
    } }
    override suspend fun addRecord(record: FocusRecord) = dao.addRecord(
        FocusRecordEntity(record.id, record.tagId, record.tagName, record.phase.dbValue, record.startedAt, record.endedAt, record.actualSeconds, record.completed, record.contextRef, record.note)
    )
    override suspend fun timerSnapshot(): TimerSnapshot? = dao.timerSnapshot()?.let { e ->
        TimerSnapshot(Phase.fromDb(e.phase), e.running, e.startedAt, e.plannedSeconds, e.pausedTotalMs, e.pausedAt, e.tagId, e.tagName, 0L, e.focusRound, e.contextRef)
    }
    override suspend fun saveTimerSnapshot(snapshot: TimerSnapshot) = dao.saveTimerSnapshot(
        TimerSnapshotEntity(1, snapshot.phase.dbValue, snapshot.running, snapshot.startedAt, snapshot.plannedSeconds, snapshot.pausedTotalMs, snapshot.pausedAt, snapshot.tagId, snapshot.tagName, snapshot.focusRound, snapshot.contextRef)
    )
    override suspend fun clear() { dao.clearRecords(); dao.clearSnapshot() }
}

class RoomCardStore(private val dao: CardDao) : CardStore {
    override suspend fun transactions() = dao.transactions().map { e ->
        CardTransaction(e.journo, e.summary, e.merchantName, e.dateText, e.ts, e.amount, e.isRefund, e.tradeType)
    }
    override suspend fun addTransactions(list: List<CardTransaction>) = dao.addTransactions(list.map { t ->
        CardTransactionEntity(t.journo, t.summary, t.merchantName, t.dateText, t.ts, t.amount, t.isRefund, t.tradeType)
    })
    override suspend fun balance() = dao.balance()?.value
    override suspend fun saveBalance(value: Double, at: Long) = dao.saveBalance(CardBalanceEntity(1, value, at))
    override suspend fun clear() { dao.clearTransactions(); dao.clearBalance() }
}

class RoomEnergyStore(private val dao: EnergyDao) : EnergyStore {
    override suspend fun samples(accountType: String, roomId: String) = dao.samples(accountType, roomId).map { EnergySample(it.ts, it.kwh) }
    override suspend fun addSample(accountType: String, roomId: String, sample: EnergySample) =
        dao.addSample(EnergySampleEntity(accountType, roomId, sample.ts, sample.kwh))
    override suspend fun clear() = dao.clear()
}
