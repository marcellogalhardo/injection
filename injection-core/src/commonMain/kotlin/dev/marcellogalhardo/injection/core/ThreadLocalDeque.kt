package dev.marcellogalhardo.injection.core

/**
 * Per-thread stack storage for active resolution frames (cycle detection and scope validation).
 */
internal interface ThreadLocalDeque<T> {
    fun get(): ArrayDeque<T>
}

internal expect fun <T> threadLocalDeque(): ThreadLocalDeque<T>
