package com.example.assistentevoz.orchestration

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

object LlmCircuitBreaker {

    private const val FAIL_THRESHOLD = 3
    private const val BLOCK_DURATION_MS = 2 * 60 * 1000L

    private data class State(
        val consecutiveFailures: AtomicInteger = AtomicInteger(0),
        @Volatile var blockedUntilMs: Long = 0L
    )

    private val states = ConcurrentHashMap<String, State>()

    private fun state(modelName: String): State {
        return states.getOrPut(modelName) { State() }
    }

    fun isBlocked(modelName: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        return nowMs < state(modelName).blockedUntilMs
    }

    fun remainingBlockMs(modelName: String, nowMs: Long = System.currentTimeMillis()): Long {
        val until = state(modelName).blockedUntilMs
        return (until - nowMs).coerceAtLeast(0L)
    }

    fun recordSuccess(modelName: String) {
        val st = state(modelName)
        st.consecutiveFailures.set(0)
        st.blockedUntilMs = 0L
    }

    fun recordFailure(modelName: String, nowMs: Long = System.currentTimeMillis()) {
        val st = state(modelName)
        val fails = st.consecutiveFailures.incrementAndGet()
        if (fails >= FAIL_THRESHOLD) {
            st.blockedUntilMs = nowMs + BLOCK_DURATION_MS
            st.consecutiveFailures.set(0)
        }
    }
}
