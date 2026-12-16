package com.lightz.core.service

import com.lightz.core.energy.DayUsage
import com.lightz.core.energy.EnergyBinding
import com.lightz.core.energy.EnergyMeter
import com.lightz.core.energy.EnergySample
import com.lightz.core.energy.EnergySampleResult
import com.lightz.core.energy.EnergySampling
import com.lightz.core.energy.EnergySamplingPlan
import com.lightz.core.energy.EnergySource
import com.lightz.core.energy.EnergyStats
import com.lightz.core.storage.EnergyStore
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.LocalDate

data class EnergyMeterReport(
    val latest: EnergySample?,
    val lowBalance: Boolean?,
    val daysLeft: Double?,
    val readings: List<EnergySample>,
    val daily: Map<LocalDate, Double>,
    val estimated: Set<LocalDate>,
    val total: Double?,
)

class EnergyRepository(
    private val store: EnergyStore,
    private val zoneOffsetMinutes: Int = 480,
) {
    internal val writes = AccountWrites()
    private val sampling = Mutex()

    suspend fun samplingPlan(binding: EnergyBinding, now: Long): EnergySamplingPlan {
        val latest = store.samples(binding.meter.key, binding.roomId).maxByOrNull { it.ts }
        return EnergySampling.plan(latest, now)
    }

    suspend fun sampleIfDue(
        binding: EnergyBinding,
        source: EnergySource,
        now: Long,
        stillAuthorized: () -> Boolean,
    ): EnergySampleResult = sampling.withLock {
        if (writes.isClosed || !stillAuthorized()) return@withLock EnergySampleResult.UNAVAILABLE
        if (!samplingPlan(binding, now).due) return@withLock EnergySampleResult.NOT_DUE
        val value = source.readKwh(binding) ?: return@withLock EnergySampleResult.UNAVAILABLE
        if (!value.isFinite()) return@withLock EnergySampleResult.UNAVAILABLE
        writes.write {
            val previous = samplingPlan(binding, now)
            currentCoroutineContext().ensureActive()
            if (!stillAuthorized()) return@write EnergySampleResult.UNAVAILABLE
            if (!previous.due) return@write EnergySampleResult.NOT_DUE
            store.addSample(binding.meter.key, binding.roomId, EnergySample(now, value))
            if (value <= EnergyStats.LOW_KWH && previous.lowBalance != true) EnergySampleResult.LOW_BALANCE
            else EnergySampleResult.SAVED
        }
    }

    suspend fun lightSamples(roomId: String): List<EnergySample> = store.samples("light", roomId)
    suspend fun acSamples(roomId: String): List<EnergySample> = store.samples("ac", roomId)

    suspend fun meterReport(binding: EnergyBinding, fromMs: Long, toMs: Long, now: Long): EnergyMeterReport {
        require(fromMs < toMs)
        val samples = store.samples(binding.meter.key, binding.roomId).filter { it.ts <= now }.sortedByDescending { it.ts }
        val latest = samples.firstOrNull()
        val readings = samples.filter { it.ts >= fromMs && it.ts < toMs }
        val daily = EnergyStats.daily(readings, zoneOffsetMinutes)
        return EnergyMeterReport(
            latest = latest,
            lowBalance = EnergySampling.plan(latest, now).lowBalance,
            daysLeft = latest?.let {
                EnergyStats.daysLeftFor(it.kwh, samples, today = EnergyStats.dayKey(now, zoneOffsetMinutes),
                    offsetMinutes = zoneOffsetMinutes)
            },
            readings = readings,
            daily = daily,
            estimated = EnergyStats.estimatedDays(readings, zoneOffsetMinutes),
            total = daily.values.takeIf { it.isNotEmpty() }?.sum(),
        )
    }

    suspend fun recordBalance(accountType: String, roomId: String, kwh: Double, at: Long) = writes.write {
        require(EnergyMeter.entries.any { it.key == accountType } && roomId.isNotBlank() && kwh.isFinite())
        store.addSample(accountType, roomId, EnergySample(at, kwh))
    }

    suspend fun dailyUsage(roomId: String): Map<LocalDate, DayUsage> =
        EnergyStats.mergeDaily(lightSamples(roomId), acSamples(roomId), zoneOffsetMinutes)

    suspend fun daysLeftLight(balanceKwh: Double, roomId: String, today: LocalDate): Double? =
        EnergyStats.daysLeftFor(balanceKwh, lightSamples(roomId), today = today, offsetMinutes = zoneOffsetMinutes)

    suspend fun daysLeftAc(balanceKwh: Double, roomId: String, today: LocalDate): Double? =
        EnergyStats.daysLeftFor(balanceKwh, acSamples(roomId), today = today, offsetMinutes = zoneOffsetMinutes)
}
