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
import org.koin.core.Koin
import org.koin.core.module.Module
import org.koin.core.qualifier.StringQualifier
import org.koin.core.qualifier.named
import org.koin.dsl.bind
import org.koin.dsl.koinApplication
import org.koin.dsl.module

/**
 * JVM JMH scaling reference between `injection-core` and Koin 4.0.4 (1 to 10,000 services, Apple Silicon, JDK 25).
 *
 * | Operation | Library | 1 | 10 | 100 | 1,000 | 10,000 |
 * |---|---|---:|---:|---:|---:|---:|
 * | `singletonLookup` | `injection-core` | 16.7 ns | 15.8 ns | 16.6 ns | 18.1 ns | 16.9 ns |
 * | `singletonLookup` | Koin 4.0.4 | 71.9 ns | 75.1 ns | 73.3 ns | 81.1 ns | 85.0 ns |
 * | `buildProvider` | `injection-core` | 23.9 ns | 158 ns | 1.73 us | 19.2 us | 189 us |
 * | `buildProvider` | Koin 4.0.4 | 260 ns | 1.05 us | 13.5 us | 114 us | 1.30 ms |
 * | `getAll` | `injection-core` | 28.2 ns | 70.6 ns | 564 ns | 5.93 us | 101 us |
 * | `getAll` | Koin 4.0.4 | 85.7 ns | 356 ns | 3.33 us | 37.1 us | 555 us |
 */
@State(Scope.Benchmark)
open class KoinScalingComparisonBenchmark {

    private class Service(val id: Int)
    private interface Plugin
    private class PluginImpl(val id: Int) : Plugin

    @Param("1", "10", "100", "1000", "10000")
    var count: Int = 1

    private lateinit var injectionKeyedCollection: ServiceCollection
    private lateinit var injectionKeyedProvider: ServiceProvider
    private lateinit var injectionMultiProvider: ServiceProvider
    private var targetKey: Int = 0

    private lateinit var koinKeyedModule: Module
    private lateinit var koinKeyed: Koin
    private lateinit var koinMulti: Koin
    private lateinit var targetQualifier: StringQualifier

    @Setup
    fun setup() {
        targetKey = count / 2
        targetQualifier = named(targetKey.toString())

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

        koinKeyedModule = module {
            for (i in 0 until count) {
                single(named(i.toString())) { Service(i) }
            }
        }
        koinKeyed = koinApplication { modules(koinKeyedModule) }.koin
        val _ = koinKeyed.get<Service>(targetQualifier)

        val koinMultiModule = module {
            for (i in 0 until count) {
                single(named("p$i")) { PluginImpl(i) } bind Plugin::class
            }
        }
        koinMulti = koinApplication { modules(koinMultiModule) }.koin
        check(koinMulti.getAll<Plugin>().size == count)
    }

    @TearDown
    fun tearDown() {
        injectionKeyedProvider.close()
        injectionMultiProvider.close()
        koinKeyed.close()
        koinMulti.close()
    }

    @Benchmark
    fun injection_singletonLookup(): Any = injectionKeyedProvider.get<Service>(key = targetKey)

    @Benchmark
    fun koin_singletonLookup(): Any = koinKeyed.get<Service>(targetQualifier)

    @Benchmark
    fun injection_buildProvider(): Any = ServiceProvider(injectionKeyedCollection)

    @Benchmark
    fun koin_buildProvider(): Any = koinApplication { modules(koinKeyedModule) }

    @Benchmark
    fun injection_getAll(): Any = injectionMultiProvider.getAll<Plugin>()

    @Benchmark
    fun koin_getAll(): Any = koinMulti.getAll<Plugin>()
}
