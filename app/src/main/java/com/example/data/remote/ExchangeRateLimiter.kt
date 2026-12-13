package com.example.data.remote

import com.example.domain.model.ExchangeType
import kotlinx.coroutines.delay
import java.util.concurrent.ConcurrentHashMap

class ExchangeRateLimiter {
    private val blockedUntilMs = ConcurrentHashMap<ExchangeType, Long>()
    private val lastRequestMs = ConcurrentHashMap<ExchangeType, Long>()

    suspend fun awaitSlot(exchange: ExchangeType, minSpacingMs: Long = 120L) {
        val now = System.currentTimeMillis()
        val blockedUntil = blockedUntilMs[exchange] ?: 0L
        if (blockedUntil > now) {
            delay((blockedUntil - now).coerceAtMost(10_000L))
        }
        val last = lastRequestMs[exchange] ?: 0L
        val elapsed = System.currentTimeMillis() - last
        if (elapsed < minSpacingMs) {
            delay(minSpacingMs - elapsed)
        }
        lastRequestMs[exchange] = System.currentTimeMillis()
    }

    fun reportRateLimited(exchange: ExchangeType, retryAfterSeconds: Long = 5L) {
        val backoffMs = (retryAfterSeconds.coerceIn(2L, 60L)) * 1000L
        blockedUntilMs[exchange] = System.currentTimeMillis() + backoffMs
    }

    fun isTemporarilyBlocked(exchange: ExchangeType): Boolean {
        return (blockedUntilMs[exchange] ?: 0L) > System.currentTimeMillis()
    }
}
