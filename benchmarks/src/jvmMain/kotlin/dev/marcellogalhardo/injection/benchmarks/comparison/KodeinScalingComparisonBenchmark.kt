package dev.marcellogalhardo.injection.benchmarks.comparison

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
import org.kodein.di.DI
import org.kodein.di.DirectDI
import org.kodein.di.allInstances
import org.kodein.di.bindSet
import org.kodein.di.bindSingleton
import org.kodein.di.direct
import org.kodein.di.inBindSet
import org.kodein.di.instance
import org.kodein.di.singleton

/**
 * JVM JMH scaling reference between `injection-core` and Kodein-DI 7.25.0 (1 to 10,000 services, Apple Silicon, JDK 25).
 *
 * | Operation | Library | 1 | 10 | 100 | 1,000 | 10,000 |
 * |---|---|---:|---:|---:|---:|---:|
 * | `singletonLookup` | `injection-core` | 16.2 ns | 16.6 ns | 15.9 ns | 19.2 ns | 21.0 ns |
 * | `singletonLookup` | Kodein-DI 7.25.0 | 49.0 ns | 43.4 ns | 54.4 ns | 54.2 ns | 55.5 ns |
 * | `buildProvider` | `injection-core` | 26.7 ns | 168 ns | 1.89 us | 20.4 us | 202 us |
 * | `buildProvider` | Kodein-DI 7.25.0 | 236 ns | 1.24 us | 13.7 us | 126 us | 1.24 ms |
 * | `getAll` | `injection-core` | 23.4 ns | 72.4 ns | 580 ns | 6.25 us | 101 us |
 * | `getAll` | Kodein-DI 7.25.0 | 163 ns | 405 ns | 3.31 us | 47.3 us | 507 us |
 */
@State(Scope.Benchmark)
open class KodeinScalingComparisonBenchmark {

    private class Service(val id: Int)
    private interface Plugin
    private class PluginImpl(val id: Int) : Plugin

    @Param("1", "10", "100", "1000", "10000")
    var count: Int = 1

    private lateinit var injectionKeyedCollection: ServiceCollection
    private lateinit var injectionKeyedProvider: ServiceProvider
    private lateinit var injectionMultiProvider: ServiceProvider
    private var targetKey: Int = 0

    private lateinit var kodeinKeyed: DirectDI
    private lateinit var kodeinMulti: DirectDI

    @Setup
    fun setup() {
        targetKey = count / 2

        val keyed = ServiceCollection()
        for (i in 0 until count) {
            keyed.addSingleton(key = i) { Service(i) }
        }
        injectionKeyedCollection = keyed
        injectionKeyedProvider = ServiceProvider(keyed)
        val _ = injectionKeyedProvider.get<Service>(key = targetKey)

        val multi = ServiceCollection()
        for (i in 0 until count) {
            multi.addSingleton<Plugin> { PluginImpl(i) }
        }
        injectionMultiProvider = ServiceProvider(multi)
        check(injectionMultiProvider.getAll<Plugin>().size == count)

        kodeinKeyed = DI {
            for (i in 0 until count) {
                bindSingleton(tag = i) { Service(i) }
            }
        }.direct
        val _ = kodeinKeyed.instance<Service>(tag = targetKey)

        kodeinMulti = DI {
            bindSet<Plugin>()
            inBindSet<Plugin> {
                for (i in 0 until count) {
                    add { singleton { PluginImpl(i) } }
                }
            }
        }.direct
        check(kodeinMulti.instance<Set<Plugin>>().size == count)
    }

    @TearDown
    fun tearDown() {
        injectionKeyedProvider.close()
        injectionMultiProvider.close()
    }

    @Benchmark
    fun injection_singletonLookup(): Any = injectionKeyedProvider.get<Service>(key = targetKey)

    @Benchmark
    fun kodein_singletonLookup(): Any = kodeinKeyed.instance<Service>(tag = targetKey)

    @Benchmark
    fun injection_buildProvider(): Any = ServiceProvider(injectionKeyedCollection)

    @Benchmark
    fun kodein_buildProvider(): Any = DI {
        for (i in 0 until count) {
            bindSingleton(tag = i) { Service(i) }
        }
    }

    @Benchmark
    fun injection_getAll(): Any = injectionMultiProvider.getAll<Plugin>()

    @Benchmark
    fun kodein_getAll(): Any = kodeinMulti.instance<Set<Plugin>>()
}
