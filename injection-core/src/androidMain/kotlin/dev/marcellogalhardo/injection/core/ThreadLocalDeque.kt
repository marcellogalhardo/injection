package dev.marcellogalhardo.injection.core

internal actual fun <T> threadLocalValue(initial: () -> T): ThreadLocalValue<T> = object : ThreadLocalValue<T> {
    private val local = object : ThreadLocal<T>() {
        override fun initialValue(): T = initial()
    }

    override fun get(): T = local.get() ?: initial().also(local::set)
}
