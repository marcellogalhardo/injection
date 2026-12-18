package dev.marcellogalhardo.injection.benchmarks.comparison

import dev.marcellogalhardo.injection.core.ServiceCollection
import dev.marcellogalhardo.injection.core.ServiceProvider
import dev.marcellogalhardo.injection.core.addTransient
import dev.marcellogalhardo.injection.core.get
import kotlinx.benchmark.Benchmark
import kotlinx.benchmark.Param
import kotlinx.benchmark.Scope
import kotlinx.benchmark.Setup
import kotlinx.benchmark.State
import kotlinx.benchmark.TearDown
import org.kodein.di.DI
import org.kodein.di.DirectDI
import org.kodein.di.bindProvider
import org.kodein.di.direct
import org.kodein.di.instance

/**
 * JVM JMH depth reference between `injection-core` and Kodein-DI 7.25.0 (1 to 200 transient chain, Apple Silicon, JDK 25).
 *
 * | Operation | Library | 1 | 10 | 50 | 200 |
 * |---|---|---:|---:|---:|---:|
 * | `transientChainResolve` | `injection-core` | 53.9 ns | 489 ns | 2.00 us | 8.86 us |
 * | `transientChainResolve` | Kodein-DI 7.25.0 | 67.7 ns | 786 ns | 10.8 us | 138 us |
 */
@State(Scope.Benchmark)
open class KodeinDepthComparisonBenchmark {

    private class Node(val depth: Int, val child: Node?)

    @Param("1", "10", "50", "200")
    var depth: Int = 1

    private lateinit var injectionProvider: ServiceProvider
    private lateinit var kodein: DirectDI

    @Setup
    fun setup() {
        val services = ServiceCollection()
        services.addTransient(key = 0) { Node(0, null) }
        for (i in 1..depth) {
            services.addTransient(key = i) { Node(i, get(key = i - 1)) }
        }
        injectionProvider = ServiceProvider(services)

        kodein = DI {
            bindProvider(tag = 0) { Node(0, null) }
            for (i in 1..depth) {
                bindProvider(tag = i) { Node(i, instance(tag = i - 1)) }
            }
        }.direct
    }

    @TearDown
    fun tearDown() {
        injectionProvider.close()
    }

    @Benchmark
    fun injection_transientChainResolve(): Any = injectionProvider.get<Node>(key = depth)

    @Benchmark
    fun kodein_transientChainResolve(): Any = kodein.instance<Node>(tag = depth)
}
