package com.lightz.core.android.storage

import com.lightz.core.card.CardTransaction
import com.lightz.core.energy.EnergySample
import com.lightz.core.focus.FocusRecord
import com.lightz.core.focus.TimerSnapshot
import com.lightz.core.plans.Plan
import com.lightz.core.schedule.Period
import com.lightz.core.schedule.Semester
import com.lightz.core.schedule.Session
import com.lightz.core.storage.CardStore
import com.lightz.core.storage.EnergyStore
import com.lightz.core.storage.FocusStore
import com.lightz.core.storage.KeyValueStore
import com.lightz.core.storage.ScheduleStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** 内存课表存储：进程存活期间有效，用于开发预览与单元测试。 */
class InMemoryScheduleStore : ScheduleStore {
    private val semesters = mutableListOf<Semester>()
    private val periods = mutableListOf<Period>()
    private val sessions = mutableMapOf<Pair<String, Int>, MutableList<Session>>()
    private val plans = mutableMapOf<Int, MutableList<Plan>>()
    private val fetched = mutableMapOf<Pair<String, Int>, Long>()

    override suspend fun semesters() = semesters.toList()
    override suspend fun saveSemesters(list: List<Semester>) { semesters.clear(); semesters += list }
    override suspend fun periods() = periods.toList()
    override suspend fun savePeriods(list: List<Period>) { periods.clear(); periods += list }
    override suspend fun sessions(source: String, semesterId: Int) = sessions[source to semesterId]?.toList() ?: emptyList()
    override suspend fun replaceSessions(source: String, semesterId: Int, list: List<Session>) {
        sessions[source to semesterId] = list.toMutableList()
    }
    override suspend fun plans(semesterId: Int) = plans[semesterId]?.toList() ?: emptyList()
    override suspend fun savePlan(plan: Plan) {
        val list = plans.getOrPut(plan.semesterId) { mutableListOf() }
        list.removeAll { it.code == plan.code }
        list += plan
    }
    override suspend fun deletePlan(code: String, semesterId: Int) {
        plans[semesterId]?.removeAll { it.code == code }
    }
    override suspend fun lastFetchedAt(source: String, semesterId: Int) = fetched[source to semesterId]
    override suspend fun markFetched(source: String, semesterId: Int, at: Long) { fetched[source to semesterId] = at }
    override suspend fun clearAcademicCache() { sessions.clear(); fetched.clear() }
    override suspend fun clearAccountData() {
        clearAcademicCache()
        semesters.clear()
        periods.clear()
        plans.clear()
    }
}

class InMemoryFocusStore : FocusStore {
    private val records = MutableStateFlow<List<FocusRecord>>(emptyList())
    private var snapshot: TimerSnapshot? = null
    override fun records(): Flow<List<FocusRecord>> = records
    override suspend fun addRecord(record: FocusRecord) { records.value = records.value + record }
    override suspend fun timerSnapshot(): TimerSnapshot? = snapshot
    override suspend fun saveTimerSnapshot(snapshot: TimerSnapshot) { this.snapshot = snapshot }
    override suspend fun clear() { records.value = emptyList(); snapshot = null }
}

class InMemoryCardStore : CardStore {
    private val transactions = mutableListOf<CardTransaction>()
    private var balance: Double? = null
    override suspend fun transactions() = transactions.toList()
    override suspend fun addTransactions(list: List<CardTransaction>) {
        val existing = transactions.map { it.journo }.toSet()
        transactions += list.filter { it.journo !in existing }
    }
    override suspend fun balance() = balance
    override suspend fun saveBalance(value: Double, at: Long) { balance = value }
    override suspend fun clear() { transactions.clear(); balance = null }
}

class InMemoryEnergyStore : EnergyStore {
    private val samples = mutableMapOf<Pair<String, String>, MutableList<EnergySample>>()
    override suspend fun samples(accountType: String, roomId: String) = samples[accountType to roomId]?.toList() ?: emptyList()
    override suspend fun addSample(accountType: String, roomId: String, sample: EnergySample) {
        samples.getOrPut(accountType to roomId) { mutableListOf() } += sample
    }
    override suspend fun clear() { samples.clear() }
}

class InMemoryKeyValueStore : KeyValueStore {
    private val map = mutableMapOf<String, String>()
    override suspend fun getString(key: String) = map[key]
    override suspend fun putString(key: String, value: String) { map[key] = value }
    override suspend fun remove(key: String) { map.remove(key) }
}
