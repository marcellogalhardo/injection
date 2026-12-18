package dev.marcellogalhardo.injection.core

internal actual fun <T> threadLocalValue(initial: () -> T): ThreadLocalValue<T> = object : ThreadLocalValue<T> {
    // JS and WasmJS run single-threaded per worker/realm.
    private val value = initial()

    override fun get(): T = value
}
