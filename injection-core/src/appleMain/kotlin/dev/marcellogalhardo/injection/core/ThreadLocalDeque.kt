package dev.marcellogalhardo.injection.core

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import platform.posix.pthread_self

internal actual fun <T> threadLocalDeque(): ThreadLocalDeque<T> = object : ThreadLocalDeque<T> {
    private val lock = SynchronizedObject()
    private val stacks = HashMap<Any?, ArrayDeque<T>>()

    override fun get(): ArrayDeque<T> {
        val threadKey = pthread_self()
        return synchronized(lock) {
            stacks.getOrPut(threadKey) { ArrayDeque() }
        }
    }
}
