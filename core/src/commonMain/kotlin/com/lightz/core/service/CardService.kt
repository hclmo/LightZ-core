package com.lightz.core.service

import com.lightz.core.card.CardStats
import com.lightz.core.card.CardReport
import com.lightz.core.card.CardSummary
import com.lightz.core.card.CardTransaction
import com.lightz.core.storage.CardStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.datetime.Clock
import kotlinx.datetime.FixedOffsetTimeZone
import kotlinx.datetime.Instant
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.toLocalDateTime
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

interface CardSource {
    suspend fun fetchBalance(): Double
    suspend fun fetchRecent(days: Int): List<CardTransaction>
}

class CardRepository(
    private val store: CardStore,
    private val source: CardSource? = null,
    private val zoneOffsetMinutes: Int = 480,
) {
    internal val writes = AccountWrites()

    suspend fun transactions(): List<CardTransaction> = store.transactions().distinctBy { it.journo }
        .sortedWith(compareByDescending<CardTransaction> { it.ts }.thenBy { it.journo })

    suspend fun balance(): Double? = store.balance()

    suspend fun recordBalance(value: Double) = writes.write {
        check(source == null)
        require(value.isFinite())
        store.saveBalance(value, Clock.System.now().toEpochMilliseconds())
    }

    @OptIn(ExperimentalUuidApi::class)
    suspend fun recordTransaction(merchant: String, amount: Double, at: Long, income: Boolean) = writes.write {
        check(source == null)
        require(merchant.isNotBlank() && amount.isFinite() && amount > 0)
        val local = Instant.fromEpochMilliseconds(at).toLocalDateTime(FixedOffsetTimeZone(UtcOffset(minutes = zoneOffsetMinutes)))
        val record = CardTransaction(
            journo = "manual-${Uuid.random()}", summary = "手动记录", merchantName = merchant.trim(),
            dateText = local.toString().replace('T', ' '), ts = at,
            amount = if (income) amount else -amount, isRefund = false,
            tradeType = if (income) "收入" else "支出",
        )
        store.addTransactions(listOf(record))
    }

    suspend fun summary(now: Long): CardSummary = CardStats.summarize(transactions(), now, zoneOffsetMinutes)

    suspend fun report(fromMs: Long, toMs: Long): CardReport? =
        CardStats.report(transactions(), fromMs, toMs, zoneOffsetMinutes)

    suspend fun refresh(days: Int = 7): Boolean {
        require(days > 0)
        val src = source ?: return false
        if (writes.isClosed) return false
        return try {
            val list = src.fetchRecent(days)
            require(list.all { it.journo.isNotBlank() && it.amount.isFinite() })
            val balance = src.fetchBalance()
            require(balance.isFinite())
            writes.write {
                currentCoroutineContext().ensureActive()
                val known = store.transactions().mapTo(mutableSetOf()) { it.journo }
                val additions = list.filter { known.add(it.journo) }
                if (additions.isNotEmpty()) store.addTransactions(additions)
                store.saveBalance(balance, Clock.System.now().toEpochMilliseconds())
            }
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            false
        }
    }
}
