package com.lightz.core.android.work

/**
 * 小组件下次刷新延迟。只算 delay，不注册 AppWidget。
 */
object WidgetRefreshPlanner {
    const val MIN_DELAY_MS = 60_000L
    const val MAX_DELAY_MS = 6 * 60 * 60 * 1000L

    fun delayUntil(nextRefreshAtEpochMs: Long, nowEpochMs: Long): Long {
        val raw = nextRefreshAtEpochMs - nowEpochMs
        if (raw <= 0L) return MIN_DELAY_MS
        return raw.coerceIn(MIN_DELAY_MS, MAX_DELAY_MS)
    }
}
