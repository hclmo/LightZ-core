package com.lightz.core.energy

import kotlinx.datetime.*

data class EnergySample(val ts: Long, val kwh: Double)

data class DayUsage(
    val light: Double = 0.0,
    val ac: Double = 0.0,
    val estimated: Boolean = false,
) {
    val total: Double get() = light + ac
}

object EnergyStats {

    const val DENSE_INTERVAL_MS = 6 * 60 * 60 * 1000L
    const val LOW_KWH = 10.0
    const val DAYS_LEFT_WINDOW_DAYS = 7
    const val DEFAULT_PRICE_PER_KWH = 0.568

    fun dayKey(ts: Long, offsetMinutes: Int): LocalDate =
        LocalDate.fromEpochDays((ts + offsetMinutes * 60000L).floorDiv(86400000L).toInt())

    fun dayStart(day: LocalDate, offsetMinutes: Int): Long =
        day.toEpochDays() * 86400000L - offsetMinutes * 60000L

    fun usageBetween(previous: EnergySample, current: EnergySample): Double =
        (previous.kwh - current.kwh).coerceAtLeast(0.0)

    fun daily(samples: List<EnergySample>, offsetMinutes: Int): Map<LocalDate, Double> {
        if (samples.size < 2) return emptyMap()
        val out = HashMap<LocalDate, Double>()
        val sorted = samples.sortedBy { it.ts }
        for (i in 1 until sorted.size) {
            val prev = sorted[i - 1]
            val curr = sorted[i]
            val used = usageBetween(prev, curr)
            if (used <= 0.0) continue
            val day = dayKey(curr.ts, offsetMinutes)
            out[day] = (out[day] ?: 0.0) + used
        }
        return out
    }

    fun estimatedDays(samples: List<EnergySample>, offsetMinutes: Int): Set<LocalDate> {
        if (samples.size < 2) return emptySet()
        val out = HashSet<LocalDate>()
        val sorted = samples.sortedBy { it.ts }
        for (i in 1 until sorted.size) {
            val prev = sorted[i - 1]
            val curr = sorted[i]
            if (usageBetween(prev, curr) <= 0.0) continue
            val day = dayKey(curr.ts, offsetMinutes)
            val spansDays = dayKey(prev.ts, offsetMinutes) != day
            val longGap = curr.ts - prev.ts > DENSE_INTERVAL_MS
            if (spansDays || longGap) out.add(day)
        }
        return out
    }

    fun mergeDaily(
        light: List<EnergySample>,
        ac: List<EnergySample>,
        offsetMinutes: Int,
    ): Map<LocalDate, DayUsage> {
        val lightDaily = daily(light, offsetMinutes)
        val acDaily = daily(ac, offsetMinutes)
        val estimated = estimatedDays(light, offsetMinutes) + estimatedDays(ac, offsetMinutes)
        return (lightDaily.keys + acDaily.keys).associateWith { day ->
            DayUsage(
                light = lightDaily[day] ?: 0.0,
                ac = acDaily[day] ?: 0.0,
                estimated = day in estimated,
            )
        }
    }

    fun series(
        daily: Map<LocalDate, DayUsage>,
        today: LocalDate,
        days: Int,
    ): List<Pair<LocalDate, DayUsage>> =
        (days - 1 downTo 0).map { offset ->
            val day = today.minus(DatePeriod(days = offset))
            day to (daily[day] ?: DayUsage())
        }

    fun averageDaily(daily: Map<LocalDate, DayUsage>): Double =
        averageDailyKwh(daily.mapValues { it.value.total })

    fun averageDailyKwh(daily: Map<LocalDate, Double>): Double {
        val days = daily.values.filter { it > 0.0 }
        if (days.isEmpty()) return 0.0
        return days.sum() / days.size
    }

    fun daysLeft(balanceKwh: Double, averageDaily: Double): Double? =
        if (averageDaily <= 0.0) null else (balanceKwh / averageDaily).coerceAtLeast(0.0)

    fun recentDailyAverage(
        samples: List<EnergySample>,
        days: Int = DAYS_LEFT_WINDOW_DAYS,
        today: LocalDate,
        offsetMinutes: Int,
    ): Double {
        if (days <= 0) return 0.0
        val since = dayStart(today.minus(DatePeriod(days = days - 1)), offsetMinutes)
        return averageDailyKwh(daily(samples.filter { it.ts >= since }, offsetMinutes))
    }

    fun daysLeftFor(
        balanceKwh: Double,
        samples: List<EnergySample>,
        days: Int = DAYS_LEFT_WINDOW_DAYS,
        today: LocalDate,
        offsetMinutes: Int,
    ): Double? = daysLeft(balanceKwh, recentDailyAverage(samples, days, today, offsetMinutes))

    fun cost(kwh: Double, pricePerKwh: Double): Double = kwh * pricePerKwh
}
