package com.lightz.core

import com.lightz.core.energy.*
import kotlinx.datetime.LocalDate
import kotlin.test.*

class EnergyTest {

    private fun sample(dayOffset: Int, kwh: Double): EnergySample {
        val day = LocalDate(2026, 9, 1).toEpochDays() + dayOffset
        return EnergySample(day * 86400000L, kwh)
    }

    @Test
    fun usageBetween() {
        assertEquals(5.0, EnergyStats.usageBetween(sample(0, 100.0), sample(1, 95.0)), 0.001)
        assertEquals(0.0, EnergyStats.usageBetween(sample(0, 100.0), sample(1, 105.0)), 0.001)
    }

    @Test
    fun daily() {
        val samples = listOf(sample(0, 100.0), sample(1, 95.0), sample(2, 90.0))
        val daily = EnergyStats.daily(samples, 480).mapValues { it.value }
        assertEquals(2, daily.size)
        assertEquals(5.0, daily[LocalDate(2026, 9, 2)]!!, 0.001)
        assertEquals(5.0, daily[LocalDate(2026, 9, 3)]!!, 0.001)
    }

    @Test
    fun daily_skipsCharge() {
        val samples = listOf(sample(0, 100.0), sample(1, 150.0), sample(2, 145.0))
        val daily = EnergyStats.daily(samples, 480).mapValues { it.value }
        assertEquals(1, daily.size)
        assertEquals(5.0, daily[LocalDate(2026, 9, 3)]!!, 0.001)
    }

    @Test
    fun estimatedDays() {
        val samples = listOf(sample(0, 100.0), sample(1, 95.0))
        val est = EnergyStats.estimatedDays(samples, 480)
        assertEquals(1, est.size)
    }

    @Test
    fun missingDaysSpreadConsumptionWithoutCountingRechargeOrFutureSamples() {
        val samples = listOf(sample(0, 40.0), sample(3, 28.0), sample(4, 50.0), sample(5, 5.0))
        val usage = EnergyStats.mergeDaily(samples.take(4), emptyList(), 480)
        assertEquals(4.0, usage.getValue(LocalDate(2026, 9, 2)).light)
        assertTrue(usage.getValue(LocalDate(2026, 9, 3)).estimated)
        assertFalse(LocalDate(2026, 9, 5) in usage)
        assertEquals(4.0, EnergyStats.recentDailyAverage(samples, 2, LocalDate(2026, 9, 4), 480))
    }

    @Test
    fun averageDailyKwh() {
        val daily = mapOf(LocalDate(2026, 9, 1) to 5.0, LocalDate(2026, 9, 2) to 10.0, LocalDate(2026, 9, 3) to 0.0)
        assertEquals(7.5, EnergyStats.averageDailyKwh(daily), 0.001)
    }

    @Test
    fun daysLeft() {
        assertEquals(20.0, EnergyStats.daysLeft(100.0, 5.0)!!, 0.001)
        assertNull(EnergyStats.daysLeft(100.0, 0.0))
    }

    @Test
    fun cost() {
        assertEquals(2.84, EnergyStats.cost(5.0, 0.568), 0.001)
    }
}
