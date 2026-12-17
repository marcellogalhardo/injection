package dev.marcellogalhardo.injection.core

import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ConcurrencyTest {

    private class Counter(val id: Int)
    private class ScopedDep(val id: Int)

    @Test
    fun concurrentResolutionInvokesSingletonAndScopedFactoriesOnce() {
        val singletonCreations = AtomicInteger(0)
        val scopedCreations = AtomicInteger(0)
        val services = ServiceCollection()
            .addSingleton { Counter(singletonCreations.incrementAndGet()) }
            .addScoped { ScopedDep(scopedCreations.incrementAndGet()) }
        val provider = ServiceProvider(services)

        val threads = 16
        val ready = CountDownLatch(threads)
        val go = CountDownLatch(1)
        val done = CountDownLatch(threads)
        val singletons = Collections.synchronizedList(mutableListOf<Counter>())
        val scopedItems = Collections.synchronizedList(mutableListOf<ScopedDep>())

        provider.createScope().use { scope ->
            repeat(threads) {
                Thread {
                    ready.countDown()
                    go.await()
                    val _ = singletons.add(scope.serviceProvider.get<Counter>())
                    val _ = scopedItems.add(scope.serviceProvider.get<ScopedDep>())
                    done.countDown()
                }.start()
            }
            ready.await()
            go.countDown()
            done.await()
        }

        assertEquals(1, singletonCreations.get())
        assertEquals(1, scopedCreations.get())
        assertEquals(threads, singletons.size)
        assertEquals(threads, scopedItems.size)
        assertTrue(singletons.all { it === singletons.first() })
        assertTrue(scopedItems.all { it === scopedItems.first() })
        provider.close()
    }
}
