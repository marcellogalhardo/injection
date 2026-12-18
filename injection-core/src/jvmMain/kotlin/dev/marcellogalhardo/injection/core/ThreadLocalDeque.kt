package dev.marcellogalhardo.injection.core

internal actual fun <T> threadLocalValue(initial: () -> T): ThreadLocalValue<T> = object : ThreadLocalValue<T> {
    private val local = ThreadLocal.withInitial(initial)

    override fun get(): T = local.get()
}
