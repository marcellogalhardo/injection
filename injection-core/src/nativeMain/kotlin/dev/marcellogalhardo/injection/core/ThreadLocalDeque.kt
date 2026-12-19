package dev.marcellogalhardo.injection.core

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import platform.posix.pthread_self

internal actual fun <T> threadLocalValue(initial: () -> T): ThreadLocalValue<T> = object : ThreadLocalValue<T> {
    private val lock = SynchronizedObject()
    private val values = HashMap<Any?, T>()

    override fun get(): T {
        val threadKey = pthread_self()
        return synchronized(lock) {
            values.getOrPut(threadKey, initial)
        }
    }
}
