package com.lightz.core

import com.lightz.core.card.*
import kotlinx.datetime.LocalDate
import kotlin.test.*

class CardTest {

    private fun tx(journo: String, merchant: String, amount: Double, ts: Long = 0) =
        CardTransaction(journo, "消费", merchant, "2026-09-19 17:45:17", ts, amount, false, "消费")

    @Test
    fun cardTransaction_flags() {
        assertTrue(tx("1", "食堂", -10.0).isSpend)
        assertTrue(tx("2", "微信", 100.0).isIncome)
    }

    @Test
    fun totals() {
        val records = listOf(
            tx("1", "食堂", -10.0),
            tx("2", "超市", -20.0),
            tx("3", "微信", 100.0),
        )
        val t = CardStats.totals(records)
        assertEquals(30.0, t.spend, 0.001)
        assertEquals(100.0, t.income, 0.001)
        assertEquals(70.0, t.net, 0.001)
        assertEquals(3, t.count)
    }

    @Test
    fun merchantSpend() {
        val records = listOf(
            tx("1", "食堂", -10.0),
            tx("2", "食堂", -20.0),
            tx("3", "超市", -5.0),
            tx("4", "微信", 100.0),
        )
        val list = CardStats.merchantSpend(records)
        assertEquals(2, list.size)
        assertEquals("食堂", list[0].name)
        assertEquals(30.0, list[0].totals.spend, 0.001)
    }

    @Test
    fun incomeSources() {
        val records = listOf(
            tx("1", "微信", 100.0),
            tx("2", "支付宝", 50.0),
            tx("3", "食堂", -10.0),
        )
        val list = CardStats.incomeSources(records)
        assertEquals(2, list.size)
        assertEquals("微信", list[0].name)
    }

    @Test
    fun money() {
        assertEquals("12.34", CardStats.money(12.34))
        assertEquals("0.00", CardStats.money(0.0))
    }

    @Test
    fun signedMoney() {
        assertEquals("-10.00", CardStats.signedMoney(-10.0))
        assertEquals("+100.00", CardStats.signedMoney(100.0))
    }

    @Test
    fun parseTs() {
        val ts = CardStats.parseTs("2026-09-19 17:45:17", 480)
        assertTrue(ts > 0)
        val ts2 = CardStats.parseTs("invalid", 480)
        assertEquals(0L, ts2)
    }
}
