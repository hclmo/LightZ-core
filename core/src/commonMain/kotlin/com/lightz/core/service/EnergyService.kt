package com.lightz.core.service

import com.lightz.core.energy.DayUsage
import com.lightz.core.energy.EnergySample
import com.lightz.core.energy.EnergyStats
import com.lightz.core.storage.EnergyStore
import kotlinx.datetime.LocalDate

class EnergyRepository(
    private val store: EnergyStore,
    private val zoneOffsetMinutes: Int = 480,
) {
    suspend fun lightSamples(roomId: String): List<EnergySample> = store.samples("light", roomId)
    suspend fun acSamples(roomId: String): List<EnergySample> = store.samples("ac", roomId)

    suspend fun recordBalance(accountType: String, roomId: String, kwh: Double, at: Long) {
        store.addSample(accountType, roomId, EnergySample(at, kwh))
    }

    suspend fun dailyUsage(roomId: String): Map<LocalDate, DayUsage> =
        EnergyStats.mergeDaily(lightSamples(roomId), acSamples(roomId), zoneOffsetMinutes)

    suspend fun daysLeftLight(balanceKwh: Double, roomId: String, today: LocalDate): Double? =
        EnergyStats.daysLeftFor(balanceKwh, lightSamples(roomId), today = today, offsetMinutes = zoneOffsetMinutes)

    suspend fun daysLeftAc(balanceKwh: Double, roomId: String, today: LocalDate): Double? =
        EnergyStats.daysLeftFor(balanceKwh, acSamples(roomId), today = today, offsetMinutes = zoneOffsetMinutes)
}
