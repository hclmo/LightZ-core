package com.lightz.core.energy

enum class EnergyMeter(val key: String) {
    LIGHT("light"), AC("ac")
}

class EnergyBinding(val roomId: String, val meter: EnergyMeter) {
    init { require(roomId.isNotBlank()) }
}

fun interface EnergySource {
    suspend fun readKwh(binding: EnergyBinding): Double?
}

enum class EnergySampleResult {
    NOT_DUE, UNAVAILABLE, SAVED, LOW_BALANCE
}

data class EnergySamplingPlan(
    val nextAt: Long,
    val due: Boolean,
    val lowBalance: Boolean?,
)

object EnergySampling {
    fun plan(latest: EnergySample?, now: Long): EnergySamplingPlan {
        val next = latest?.let { it.ts + EnergyStats.DENSE_INTERVAL_MS } ?: now
        return EnergySamplingPlan(next, now >= next, latest?.let { it.kwh <= EnergyStats.LOW_KWH })
    }
}
