package com.lightz.core.sync

object SyncPolicy {
    const val TTL_MS = 12L * 60 * 60 * 1000

    fun shouldRefresh(now: Long, lastFetchedAt: Long?, ttlMs: Long = TTL_MS): Boolean {
        if (lastFetchedAt == null || lastFetchedAt <= 0L) return true
        if (now < lastFetchedAt) return true
        return now - lastFetchedAt >= ttlMs
    }
}

enum class SyncState {
    NEVER_SYNCED,
    EMPTY_CONFIRMED,
    HAS_DATA,
}

data class Snapshot<T>(
    val state: SyncState,
    val data: T?,
    val lastFetchedAt: Long?,
    val lastError: SyncError?,
    val isRefreshing: Boolean = false,
)

sealed class SyncError {
    abstract val message: String

    object RouteUnavailable : SyncError() {
        override val message = "当前网络无法访问，请检查连接或切换访问方式"
    }

    object ServiceUnavailable : SyncError() {
        override val message = "服务暂不可用，请稍后重试"
    }

    object AuthorizationRequired : SyncError() {
        override val message = "需要重新连接教务"
    }

    object AccessDenied : SyncError() {
        override val message = "无权读取该数据"
    }

    object WebOnly : SyncError() {
        override val message = "该功能仅支持网页访问"
    }

    object InvalidData : SyncError() {
        override val message = "数据格式变化，暂不更新缓存"
    }

    class Unknown(val detail: String) : SyncError() {
        override val message = detail
    }
}
