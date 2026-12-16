package com.lightz.core

import com.lightz.core.card.CardPage
import com.lightz.core.card.CardStats
import com.lightz.core.card.CardTransaction
import com.lightz.core.card.PagedCardSource
import com.lightz.core.energy.EnergyBinding
import com.lightz.core.energy.EnergyMeter
import com.lightz.core.energy.EnergySample
import com.lightz.core.energy.EnergySampleResult
import com.lightz.core.energy.EnergySource
import com.lightz.core.energy.EnergyStats
import com.lightz.core.service.CardRepository
import com.lightz.core.service.EnergyRepository
import com.lightz.core.storage.CardStore
import com.lightz.core.storage.EnergyStore
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReadOnlyServicesTest {
    private class Cards : CardStore {
        val records = mutableListOf<CardTransaction>()
        private var balance: Double? = null
        override suspend fun transactions() = records.toList()
        override suspend fun addTransactions(list: List<CardTransaction>) { records += list }
        override suspend fun balance() = balance
        override suspend fun saveBalance(value: Double, at: Long) { balance = value }
        override suspend fun clear() { records.clear(); balance = null }
    }

    private class Meters : EnergyStore {
        private val samples = mutableMapOf<Pair<String, String>, MutableList<EnergySample>>()
        override suspend fun samples(accountType: String, roomId: String) = samples[accountType to roomId].orEmpty()
        override suspend fun addSample(accountType: String, roomId: String, sample: EnergySample) {
            samples.getOrPut(accountType to roomId) { mutableListOf() }.add(sample)
        }
        override suspend fun clear() = samples.clear()
    }

    @Test
    fun manualLedgerKeepsIndependentBalanceAndSeparatesMeterRanges() = runTest {
        val card = CardRepository(Cards())
        card.recordBalance(16.0)
        card.recordTransaction("示例", 2.0, 1000, false)
        card.recordTransaction("示例", 4.0, 1000, true)
        assertEquals(16.0, card.balance())
        assertEquals(2.0, card.report(1000, 2000)?.totals?.net)
        assertEquals("1970-01-01 08:00:01", card.transactions().first().dateText)
        val energy = EnergyRepository(Meters())
        val meter = EnergyBinding("local", EnergyMeter.LIGHT)
        energy.recordBalance("light", "local", 15.0, 1000)
        energy.recordBalance("light", "local", 8.0, 2000)
        energy.recordBalance("ac", "local", 20.0, 2000)
        assertNull(energy.meterReport(meter, 2000, 3000, 3000).total)
        val range = energy.meterReport(meter, 1000, 3000, 3000)
        assertEquals(7.0, range.total)
        assertEquals(true, range.lowBalance)
        assertEquals(8.0, range.latest?.kwh)
    }

    @Test
    fun incrementalPagesOverlapAndReportsUseExclusiveEnd() = runTest {
        val start = CardStats.dayStart(LocalDate(2026, 9, 1), 480)
        val next = start + 86_400_000L
        val spend = CardTransaction("first", "", "示例", "", start, -2.0, false, "")
        val income = spend.copy(journo = "second", ts = next, amount = 5.0)
        val store = Cards()
        var looping = false
        var balance = 7.0
        val source = object : PagedCardSource {
            override suspend fun fetchBalance() = balance
            override suspend fun fetchPage(days: Int, page: Int) = when {
                looping -> CardPage(listOf(spend.copy(journo = "incomplete")), true)
                page == 1 -> CardPage(listOf(income), true)
                else -> CardPage(listOf(income, spend), false)
            }
        }
        val repository = CardRepository(store, source)
        assertNull(repository.balance())
        assertNull(repository.report(start, next))
        assertFalse(repository.summary(start).hasTransactions)
        repeat(2) { assertTrue(repository.refresh()) }
        assertEquals(2, store.records.size)
        assertEquals(listOf(spend), repository.report(start, next)?.transactions)
        val report = requireNotNull(repository.report(start, next + 1))
        assertEquals(2, report.daily.size)
        assertEquals(3.0, report.totals.net)
        assertEquals(2.0, report.merchants.single().totals.spend)
        assertEquals(5.0, report.incomeSources.single().totals.income)
        looping = true
        balance = 9.0
        assertFalse(repository.refresh())
        assertEquals(2, store.records.size)
        assertEquals(7.0, repository.balance())
    }

    @Test
    fun samplingChecksAuthorizationBeforeReadAndWriteAndSeparatesMeters() = runTest {
        val repository = EnergyRepository(Meters())
        val light = EnergyBinding("sample", EnergyMeter.LIGHT)
        val ac = EnergyBinding("sample", EnergyMeter.AC)
        var reads = 0
        var authorized = false
        var kwh = EnergyStats.LOW_KWH
        val source = EnergySource { reads++; kwh }
        val interval = EnergyStats.DENSE_INTERVAL_MS
        assertNull(repository.samplingPlan(light, 0).lowBalance)
        assertEquals(EnergySampleResult.UNAVAILABLE, repository.sampleIfDue(light, source, 0) { authorized })
        assertEquals(0, reads)
        authorized = true
        val revoked = EnergySource { authorized = false; 5.0 }
        assertEquals(EnergySampleResult.UNAVAILABLE, repository.sampleIfDue(light, revoked, 0) { authorized })
        assertTrue(repository.lightSamples("sample").isEmpty())
        assertEquals(EnergySampleResult.LOW_BALANCE, repository.sampleIfDue(light, source, 0) { true })
        assertEquals(EnergySampleResult.NOT_DUE, repository.sampleIfDue(light, source, interval - 1) { true })
        assertEquals(1, reads)
        assertEquals(EnergySampleResult.SAVED, repository.sampleIfDue(light, source, interval) { true })
        kwh = 40.0
        assertEquals(EnergySampleResult.SAVED, repository.sampleIfDue(ac, source, interval) { true })
        assertEquals(40.0, repository.acSamples("sample").single().kwh)
        assertEquals(EnergySampleResult.SAVED, repository.sampleIfDue(light, source, 2 * interval) { true })
        kwh = 2.0
        assertEquals(EnergySampleResult.LOW_BALANCE, repository.sampleIfDue(light, source, 3 * interval) { true })
        kwh = Double.NaN
        assertEquals(EnergySampleResult.UNAVAILABLE, repository.sampleIfDue(light, source, 4 * interval) { true })
        assertEquals(4, repository.lightSamples("sample").size)
    }
}
