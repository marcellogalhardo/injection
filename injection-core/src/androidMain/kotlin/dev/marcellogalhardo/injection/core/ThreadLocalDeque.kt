package dev.marcellogalhardo.injection.core

internal actual fun <T> threadLocalDeque(): ThreadLocalDeque<T> = object : ThreadLocalDeque<T> {
    private val local = object : ThreadLocal<ArrayDeque<T>>() {
        override fun initialValue(): ArrayDeque<T> = ArrayDeque()
    }

    override fun get(): ArrayDeque<T> = local.get() ?: ArrayDeque<T>().also(local::set)
}
