package com.lightz.core.service

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class AccountWrites {
    private val lock = Mutex()
    private val closed = MutableStateFlow(false)
    val isClosed: Boolean get() = closed.value

    fun close() { closed.value = true }

    suspend fun <Result> write(action: suspend () -> Result): Result = lock.withLock {
        if (closed.value) throw CancellationException("Client closed")
        action()
    }

    suspend fun clear(action: suspend () -> Unit) = lock.withLock { action() }
}
