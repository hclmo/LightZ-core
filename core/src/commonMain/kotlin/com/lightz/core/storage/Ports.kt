package com.lightz.core.storage

import com.lightz.core.card.CardTransaction
import com.lightz.core.energy.EnergySample
import com.lightz.core.focus.FocusRecord
import com.lightz.core.focus.TimerSnapshot
import com.lightz.core.plans.Plan
import com.lightz.core.schedule.Period
import com.lightz.core.schedule.Semester
import com.lightz.core.schedule.Session
import kotlinx.coroutines.flow.Flow

/** 课表存储：教务层按 source+semester 原子替换，自定义日程独立保留。 */
interface ScheduleStore {
    suspend fun semesters(): List<Semester>
    suspend fun saveSemesters(list: List<Semester>)
    suspend fun periods(): List<Period>
    suspend fun savePeriods(list: List<Period>)
    suspend fun sessions(source: String, semesterId: Int): List<Session>
    suspend fun replaceSessions(source: String, semesterId: Int, list: List<Session>)
    suspend fun plans(semesterId: Int): List<Plan>
    suspend fun savePlan(plan: Plan)
    suspend fun deletePlan(code: String, semesterId: Int)
    suspend fun lastFetchedAt(source: String, semesterId: Int): Long?
    suspend fun markFetched(source: String, semesterId: Int, at: Long)
    suspend fun saveSnapshot(source: String, semesterId: Int, list: List<Session>, periods: List<Period>, at: Long) {
        replaceSessions(source, semesterId, list)
        if (periods.isNotEmpty()) savePeriods(periods)
        markFetched(source, semesterId, at)
    }
    suspend fun clearAcademicCache()
    suspend fun clearAccountData()
}

/** 校园卡流水。 */
interface CardStore {
    suspend fun transactions(): List<CardTransaction>
    suspend fun addTransactions(list: List<CardTransaction>)
    suspend fun balance(): Double?
    suspend fun saveBalance(value: Double, at: Long)
    suspend fun clear()
}

/** 电量采样（照明/空调分表）。 */
interface EnergyStore {
    suspend fun samples(accountType: String, roomId: String): List<EnergySample>
    suspend fun addSample(accountType: String, roomId: String, sample: EnergySample)
    suspend fun clear()
}

/** 专注记录与计时器快照。 */
interface FocusStore {
    fun records(): Flow<List<FocusRecord>>
    suspend fun addRecord(record: FocusRecord)
    suspend fun timerSnapshot(): TimerSnapshot?
    suspend fun saveTimerSnapshot(snapshot: TimerSnapshot)
    suspend fun clear()
}

/** 键值偏好。 */
interface KeyValueStore {
    suspend fun getString(key: String): String?
    suspend fun putString(key: String, value: String)
    suspend fun remove(key: String)
}

/** 网络层：由平台/接入实现注入，core 不依赖具体 HTTP 库。 */
interface NetworkClient {
    suspend fun get(url: String, headers: Map<String, String> = emptyMap()): NetworkResponse
    suspend fun post(url: String, body: String, headers: Map<String, String> = emptyMap()): NetworkResponse
}

data class NetworkResponse(
    val status: Int,
    val body: String,
    val headers: Map<String, String> = emptyMap(),
)


/**
 * 已登录页面会话。青果部分 Cookie 为 HttpOnly，普通 HTTP 客户端读不到，
 * 由平台在用户已打开的官方页面上代为请求。未就绪时返回 null，不抛出含 Cookie 的异常。
 */
interface AuthenticatedPage {
    suspend fun fetch(path: String): String?
    suspend fun post(path: String, form: Map<String, String>): String?
    fun landedOnHost(host: String): Boolean
}
