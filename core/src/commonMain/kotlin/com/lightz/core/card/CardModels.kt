package com.lightz.core.card

import com.lightz.core.schedule.WeekMath
import com.lightz.core.schedule.WeekStartDay
import kotlinx.datetime.*

data class CardTransaction(
    val journo: String,
    val summary: String,
    val merchantName: String,
    val dateText: String,
    val ts: Long,
    val amount: Double,
    val isRefund: Boolean,
    val tradeType: String,
) {
    val isSpend: Boolean get() = amount < 0
    val isIncome: Boolean get() = amount > 0
}

data class CardTotals(
    val spend: Double = 0.0,
    val income: Double = 0.0,
    val count: Int = 0,
) {
    val net: Double get() = income - spend

    operator fun plus(other: CardTotals) = CardTotals(
        spend = spend + other.spend,
        income = income + other.income,
        count = count + other.count,
    )

    companion object {
        val ZERO = CardTotals()
    }
}

data class MerchantTotal(val name: String, val totals: CardTotals)

data class CardSummary(
    val today: CardTotals = CardTotals.ZERO,
    val week: CardTotals = CardTotals.ZERO,
    val month: CardTotals = CardTotals.ZERO,
    val year: CardTotals = CardTotals.ZERO,
    val allTime: CardTotals = CardTotals.ZERO,
    val byMerchant: List<MerchantTotal> = emptyList(),
    val incomeSources: List<MerchantTotal> = emptyList(),
) {
    val hasTransactions: Boolean get() = allTime.count > 0
}

object CardStats {

    fun dayKey(ts: Long, offsetMinutes: Int): LocalDate {
        val shifted = ts + offsetMinutes * 60000L
        return LocalDate.fromEpochDays(shifted.floorDiv(86400000L).toInt())
    }

    fun dayStart(day: LocalDate, offsetMinutes: Int): Long =
        day.toEpochDays() * 86400000L - offsetMinutes * 60000L

    fun dayEnd(day: LocalDate, offsetMinutes: Int): Long = dayStart(day.plus(DatePeriod(days = 1)), offsetMinutes)

    fun weekStart(day: LocalDate): LocalDate = WeekMath.startOfWeek(day, WeekStartDay.MONDAY)

    fun monthStart(day: LocalDate): LocalDate = LocalDate(day.year, day.monthNumber, 1)

    fun yearStart(day: LocalDate): LocalDate = LocalDate(day.year, 1, 1)

    fun inRange(records: List<CardTransaction>, fromMs: Long, toMs: Long): List<CardTransaction> =
        records.filter { it.ts >= fromMs && it.ts < toMs }

    fun report(records: List<CardTransaction>, fromMs: Long, toMs: Long, offsetMinutes: Int): CardReport? {
        require(fromMs < toMs)
        val selected = inRange(records, fromMs, toMs).distinctBy { it.journo }
            .sortedWith(compareByDescending<CardTransaction> { it.ts }.thenBy { it.journo })
        if (selected.isEmpty()) return null
        return CardReport(
            transactions = selected,
            totals = totals(selected),
            daily = selected.groupBy { dayKey(it.ts, offsetMinutes) }.mapValues { totals(it.value) },
            merchants = merchantSpend(selected),
            incomeSources = incomeSources(selected),
        )
    }

    fun totals(records: List<CardTransaction>): CardTotals {
        var spend = 0.0
        var income = 0.0
        records.forEach { r ->
            if (r.amount < 0) spend += -r.amount else if (r.amount > 0) income += r.amount
        }
        return CardTotals(spend = spend, income = income, count = records.size)
    }

    fun merchantSpend(records: List<CardTransaction>, limit: Int = 8): List<MerchantTotal> =
        records.groupBy { it.merchantName.ifBlank { UNKNOWN_MERCHANT } }
            .map { (name, group) -> MerchantTotal(name, totals(group)) }
            .filter { it.totals.spend > 0.0 }
            .sortedWith(
                compareByDescending<MerchantTotal> { it.totals.spend }
                    .thenByDescending { it.totals.count },
            )
            .take(limit)

    fun incomeSources(records: List<CardTransaction>, limit: Int = 6): List<MerchantTotal> =
        records.groupBy { it.merchantName.ifBlank { UNKNOWN_MERCHANT } }
            .map { (name, group) -> MerchantTotal(name, totals(group)) }
            .filter { it.totals.income > 0.0 }
            .sortedWith(
                compareByDescending<MerchantTotal> { it.totals.income }
                    .thenByDescending { it.totals.count },
            )
            .take(limit)

    fun byMerchant(records: List<CardTransaction>, limit: Int = 8): List<MerchantTotal> =
        merchantSpend(records, limit)

    const val UNKNOWN_MERCHANT = "未知商户"

    fun dailySpend(records: List<CardTransaction>, offsetMinutes: Int): Map<LocalDate, Double> {
        val out = HashMap<LocalDate, Double>()
        records.filter { it.amount < 0 }.forEach { r ->
            val day = dayKey(r.ts, offsetMinutes)
            out[day] = (out[day] ?: 0.0) + (-r.amount)
        }
        return out
    }

    fun summarize(records: List<CardTransaction>, now: Long, offsetMinutes: Int): CardSummary {
        val today = dayKey(now, offsetMinutes)
        return CardSummary(
            today = totals(inRange(records, dayStart(today, offsetMinutes), dayEnd(today, offsetMinutes))),
            week = totals(inRange(records, dayStart(weekStart(today), offsetMinutes), dayEnd(today, offsetMinutes))),
            month = totals(inRange(records, dayStart(monthStart(today), offsetMinutes), dayEnd(today, offsetMinutes))),
            year = totals(inRange(records, dayStart(yearStart(today), offsetMinutes), dayEnd(today, offsetMinutes))),
            allTime = totals(records),
            byMerchant = merchantSpend(records),
            incomeSources = incomeSources(records),
        )
    }

    fun money(yuan: Double): String = "%.2f".format(yuan)

    fun signedMoney(yuan: Double): String = when {
        yuan < 0 -> "-%.2f".format(-yuan)
        else -> "+%.2f".format(yuan)
    }

    fun parseTs(text: String, offsetMinutes: Int): Long {
        val m = Regex("^(\\d{4})-(\\d{2})-(\\d{2}) (\\d{2}):(\\d{2}):(\\d{2})$").find(text.trim()) ?: return 0L
        val (y, mo, d, h, mi, s) = m.destructured
        val local = LocalDate(y.toInt(), mo.toInt(), d.toInt())
        return local.toEpochDays() * 86400000L +
            (h.toInt() * 3600L + mi.toInt() * 60L + s.toInt()) * 1000L - offsetMinutes * 60000L
    }
}
