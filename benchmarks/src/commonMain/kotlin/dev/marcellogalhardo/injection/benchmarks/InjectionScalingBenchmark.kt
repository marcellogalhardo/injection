package dev.marcellogalhardo.injection.benchmarks

import dev.marcellogalhardo.injection.core.ServiceCollection
import dev.marcellogalhardo.injection.core.ServiceProvider
import dev.marcellogalhardo.injection.core.addSingleton
import dev.marcellogalhardo.injection.core.get
import dev.marcellogalhardo.injection.core.getAll
import kotlinx.benchmark.Benchmark
import kotlinx.benchmark.Param
import kotlinx.benchmark.Scope
import kotlinx.benchmark.Setup
import kotlinx.benchmark.State
import kotlinx.benchmark.TearDown

/** Scaling benchmarks across container sizes from 1 to 10,000 registered services. */
@State(Scope.Benchmark)
open class InjectionScalingBenchmark {

    private class Service(val id: Int)
    private interface Plugin
    private class PluginImpl(val id: Int) : Plugin

    @Param("1", "10", "100", "1000", "10000")
    var count: Int = 1

    private lateinit var keyedCollection: ServiceCollection
    private lateinit var keyedProvider: ServiceProvider
    private lateinit var multiProvider: ServiceProvider
    private var targetKey: Int = 0

    @Setup
    fun setup() {
        targetKey = count / 2

        val keyed = ServiceCollection()
        for (i in 0 until count) {
            keyed.addSingleton(key = i) { Service(i) }
        }
        keyedCollection = keyed
        keyedProvider = ServiceProvider(keyed)
        // Prime target singleton for steady-state O(1) lookup.
        val _ = keyedProvider.get<Service>(key = targetKey)

        val multi = ServiceCollection()
        for (i in 0 until count) {
            multi.addSingleton<Plugin> { PluginImpl(i) }
        }
        multiProvider = ServiceProvider(multi)
        val _ = multiProvider.getAll<Plugin>()
    }

    @TearDown
    fun tearDown() {
        keyedProvider.close()
        multiProvider.close()
    }

    @Benchmark
    fun singletonLookup(): Any = keyedProvider.get<Service>(key = targetKey)

    @Benchmark
    fun buildProvider(): Any = ServiceProvider(keyedCollection)

    @Benchmark
    fun getAll(): Any = multiProvider.getAll<Plugin>()
}
