package com.lightz.core.service

import com.lightz.core.card.CardStats
import com.lightz.core.card.CardSummary
import com.lightz.core.card.CardTransaction
import com.lightz.core.storage.CardStore

interface CardSource {
    suspend fun fetchBalance(): Double
    suspend fun fetchRecent(days: Int): List<CardTransaction>
}

class CardRepository(
    private val store: CardStore,
    private val source: CardSource? = null,
    private val zoneOffsetMinutes: Int = 480,
) {
    suspend fun transactions(): List<CardTransaction> = store.transactions()

    suspend fun balance(): Double? = store.balance()

    suspend fun summary(now: Long): CardSummary = CardStats.summarize(store.transactions(), now, zoneOffsetMinutes)

    suspend fun refresh(days: Int = 7): Boolean {
        val src = source ?: return false
        return try {
            val list = src.fetchRecent(days)
            store.addTransactions(list)
            store.saveBalance(src.fetchBalance(), 0L)
            true
        } catch (e: Exception) {
            false
        }
    }
}
