package dev.marcellogalhardo.injection.core

/** Per-thread lazily initialized holder used for active resolution cycle detection. */
internal interface ThreadLocalValue<T> {
    fun get(): T
}

internal expect fun <T> threadLocalValue(initial: () -> T): ThreadLocalValue<T>
