package dev.marcellogalhardo.injection.core

internal actual fun <T> threadLocalDeque(): ThreadLocalDeque<T> = object : ThreadLocalDeque<T> {
    private val local = ThreadLocal.withInitial { ArrayDeque<T>() }

    override fun get(): ArrayDeque<T> = local.get()
}
