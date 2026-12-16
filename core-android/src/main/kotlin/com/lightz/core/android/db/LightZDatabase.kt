package com.lightz.core.android.db

import androidx.room.*
import com.lightz.core.schedule.Period
import com.lightz.core.schedule.Semester
import com.lightz.core.schedule.Session
import com.lightz.core.plans.Plan
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "semesters", primaryKeys = ["id"])
data class SemesterEntity(
    val id: Int,
    val nameZh: String,
    val schoolYear: String,
    val startDate: String?,
    val endDate: String?,
    val weekStartOnSunday: Boolean,
    val weekIndices: String,
    val isCurrent: Boolean,
)

@Entity(tableName = "periods", primaryKeys = ["indexNo"])
data class PeriodEntity(
    val indexNo: Int,
    val nameZh: String,
    val startTime: Int,
    val endTime: Int,
    val dayPart: String,
    val segmentIndex: Int,
)

@Entity(tableName = "course_sessions", primaryKeys = ["source", "semesterId", "id"])
data class SessionEntity(
    val id: String,
    val source: String,
    val semesterId: Int,
    val courseCode: String,
    val courseName: String,
    val weekIndex: Int,
    val weekday: Int,
    val startUnit: Int,
    val endUnit: Int,
    val date: String?,
    val startTime: String?,
    val endTime: String?,
    val teacherName: String?,
    val roomText: String?,
    val campusText: String?,
    val color: String?,
)

@Entity(tableName = "plans", primaryKeys = ["semesterId", "code"])
data class PlanEntity(
    val code: String,
    val semesterId: Int,
    val name: String,
    val weekday: Int,
    val startUnit: Int,
    val endUnit: Int,
    val weeks: String,
    val roomText: String?,
    val colorKey: String?,
)

@Entity(tableName = "sync_state", primaryKeys = ["source", "semesterId"])
data class SyncStateEntity(
    val source: String,
    val semesterId: Int,
    val lastFetchedAt: Long,
)

@Entity(tableName = "focus_records", primaryKeys = ["id"])
data class FocusRecordEntity(
    val id: Long,
    val tagId: Long?,
    val tagName: String,
    val phase: String,
    val startedAt: Long,
    val endedAt: Long,
    val actualSeconds: Int,
    val completed: Boolean,
    val contextRef: String,
    val note: String,
)

@Entity(tableName = "timer_snapshot", primaryKeys = ["id"])
data class TimerSnapshotEntity(
    val id: Int = 1,
    val phase: String,
    val running: Boolean,
    val startedAt: Long,
    val plannedSeconds: Int,
    val pausedTotalMs: Long,
    val pausedAt: Long,
    val tagId: Long?,
    val tagName: String,
    val focusRound: Int,
    val contextRef: String,
)

@Entity(tableName = "card_transactions", primaryKeys = ["journo"])
data class CardTransactionEntity(
    val journo: String,
    val summary: String,
    val merchantName: String,
    val dateText: String,
    val ts: Long,
    val amount: Double,
    val isRefund: Boolean,
    val tradeType: String,
)

@Entity(tableName = "card_balance", primaryKeys = ["id"])
data class CardBalanceEntity(val id: Int = 1, val value: Double, val at: Long)

@Entity(tableName = "energy_samples", primaryKeys = ["accountType", "roomId", "ts"])
data class EnergySampleEntity(
    val accountType: String,
    val roomId: String,
    val ts: Long,
    val kwh: Double,
)

@Dao
interface ScheduleDao {
    @Query("SELECT * FROM semesters") suspend fun semesters(): List<SemesterEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveSemesters(list: List<SemesterEntity>)
    @Query("SELECT * FROM periods") suspend fun periods(): List<PeriodEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun savePeriods(list: List<PeriodEntity>)
    @Query("SELECT * FROM course_sessions WHERE source = :source AND semesterId = :semesterId")
    suspend fun sessions(source: String, semesterId: Int): List<SessionEntity>
    @Query("DELETE FROM course_sessions WHERE source = :source AND semesterId = :semesterId")
    suspend fun deleteSessions(source: String, semesterId: Int)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveSessions(list: List<SessionEntity>)
    @Query("SELECT * FROM plans WHERE semesterId = :semesterId") suspend fun plans(semesterId: Int): List<PlanEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun savePlan(plan: PlanEntity)
    @Query("DELETE FROM plans WHERE code = :code AND semesterId = :semesterId") suspend fun deletePlan(code: String, semesterId: Int)
    @Query("SELECT lastFetchedAt FROM sync_state WHERE source = :source AND semesterId = :semesterId")
    suspend fun lastFetchedAt(source: String, semesterId: Int): Long?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun markFetched(state: SyncStateEntity)
    @Transaction
    suspend fun replaceSessions(source: String, semesterId: Int, list: List<SessionEntity>) {
        deleteSessions(source, semesterId)
        saveSessions(list)
    }
    @Query("DELETE FROM course_sessions") suspend fun clearSessions()
    @Query("DELETE FROM plans") suspend fun clearPlans()
    @Query("DELETE FROM sync_state") suspend fun clearSyncState()
    @Query("DELETE FROM semesters") suspend fun clearSemesters()
    @Query("DELETE FROM periods") suspend fun clearPeriods()

    @Transaction
    suspend fun saveSnapshot(state: SyncStateEntity, sessions: List<SessionEntity>, periods: List<PeriodEntity>) {
        replaceSessions(state.source, state.semesterId, sessions)
        if (periods.isNotEmpty()) {
            clearPeriods()
            savePeriods(periods)
        }
        markFetched(state)
    }

    @Transaction
    suspend fun clearAcademicCache() {
        clearSessions()
        clearSyncState()
    }

    @Transaction
    suspend fun clearAccountData() {
        clearAcademicCache()
        clearPlans()
        clearSemesters()
        clearPeriods()
    }
}

@Dao
interface FocusDao {
    @Query("SELECT * FROM focus_records") fun records(): Flow<List<FocusRecordEntity>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun addRecord(record: FocusRecordEntity)
    @Query("SELECT * FROM timer_snapshot WHERE id = 1") suspend fun timerSnapshot(): TimerSnapshotEntity?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveTimerSnapshot(snapshot: TimerSnapshotEntity)
    @Query("DELETE FROM focus_records") suspend fun clearRecords()
    @Query("DELETE FROM timer_snapshot") suspend fun clearSnapshot()
}

@Dao
interface CardDao {
    @Query("SELECT * FROM card_transactions") suspend fun transactions(): List<CardTransactionEntity>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addTransactions(list: List<CardTransactionEntity>)
    @Query("SELECT * FROM card_balance WHERE id = 1") suspend fun balance(): CardBalanceEntity?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveBalance(balance: CardBalanceEntity)
    @Query("DELETE FROM card_transactions") suspend fun clearTransactions()
    @Query("DELETE FROM card_balance") suspend fun clearBalance()
}

@Dao
interface EnergyDao {
    @Query("SELECT * FROM energy_samples WHERE accountType = :accountType AND roomId = :roomId ORDER BY ts")
    suspend fun samples(accountType: String, roomId: String): List<EnergySampleEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun addSample(sample: EnergySampleEntity)
    @Query("DELETE FROM energy_samples") suspend fun clear()
}

@Database(
    entities = [
        SemesterEntity::class, PeriodEntity::class, SessionEntity::class, PlanEntity::class,
        SyncStateEntity::class, FocusRecordEntity::class, TimerSnapshotEntity::class,
        CardTransactionEntity::class, CardBalanceEntity::class, EnergySampleEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class LightZDatabase : RoomDatabase() {
    abstract fun scheduleDao(): ScheduleDao
    abstract fun focusDao(): FocusDao
    abstract fun cardDao(): CardDao
    abstract fun energyDao(): EnergyDao
}
