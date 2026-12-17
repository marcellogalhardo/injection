package dev.marcellogalhardo.injection.core

internal actual fun <T> threadLocalDeque(): ThreadLocalDeque<T> = object : ThreadLocalDeque<T> {
    // JS and WasmJS run single-threaded per worker/realm.
    private val stack = ArrayDeque<T>()

    override fun get(): ArrayDeque<T> = stack
}
