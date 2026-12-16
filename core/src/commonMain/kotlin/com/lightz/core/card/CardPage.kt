package com.lightz.core.card

import com.lightz.core.service.CardSource
import kotlinx.datetime.LocalDate

data class CardPage(val transactions: List<CardTransaction>, val hasMore: Boolean)

interface PagedCardSource : CardSource {
    suspend fun fetchPage(days: Int, page: Int): CardPage

    override suspend fun fetchRecent(days: Int): List<CardTransaction> {
        require(days > 0)
        val records = linkedMapOf<String, CardTransaction>()
        for (page in 1..100) {
            val batch = fetchPage(days, page)
            val previousSize = records.size
            for (transaction in batch.transactions) {
                require(transaction.journo.isNotBlank() && transaction.amount.isFinite())
                val previous = records[transaction.journo]
                require(previous == null || previous == transaction)
                records[transaction.journo] = transaction
            }
            if (!batch.hasMore) return records.values.toList()
            check(records.size > previousSize)
        }
        error("分页超过上限")
    }
}

data class CardReport(
    val transactions: List<CardTransaction>,
    val totals: CardTotals,
    val daily: Map<LocalDate, CardTotals>,
    val merchants: List<MerchantTotal>,
    val incomeSources: List<MerchantTotal>,
)
