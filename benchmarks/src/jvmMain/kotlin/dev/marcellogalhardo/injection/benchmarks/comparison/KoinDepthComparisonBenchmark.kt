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
import org.koin.core.Koin
import org.koin.core.qualifier.StringQualifier
import org.koin.core.qualifier.named
import org.koin.dsl.koinApplication
import org.koin.dsl.module

/**
 * JVM JMH depth reference between `injection-core` and Koin 4.0.4 (1 to 200 transient chain, Apple Silicon, JDK 25).
 *
 * | Operation | Library | 1 | 10 | 50 | 200 |
 * |---|---|---:|---:|---:|---:|
 * | `transientChainResolve` | `injection-core` | 55.0 ns | 475 ns | 2.35 us | 8.77 us |
 * | `transientChainResolve` | Koin 4.0.4 | 326 ns | 1.69 us | 9.27 us | 36.1 us |
 */
@State(Scope.Benchmark)
open class KoinDepthComparisonBenchmark {

    private class Node(val depth: Int, val child: Node?)

    @Param("1", "10", "50", "200")
    var depth: Int = 1

    private lateinit var injectionProvider: ServiceProvider
    private lateinit var koin: Koin
    private lateinit var depthQualifier: StringQualifier

    @Setup
    fun setup() {
        val services = ServiceCollection()
        services.addTransient(key = 0) { Node(0, null) }
        for (i in 1..depth) {
            services.addTransient(key = i) { Node(i, get(key = i - 1)) }
        }
        injectionProvider = ServiceProvider(services)

        val qualifiers = Array(depth + 1) { named("n$it") }
        depthQualifier = qualifiers[depth]
        koin = koinApplication {
            modules(
                module {
                    factory(qualifiers[0]) { Node(0, null) }
                    for (i in 1..depth) {
                        val prev = qualifiers[i - 1]
                        factory(qualifiers[i]) { Node(i, get(prev)) }
                    }
                },
            )
        }.koin
    }

    @TearDown
    fun tearDown() {
        injectionProvider.close()
        koin.close()
    }

    @Benchmark
    fun injection_transientChainResolve(): Any = injectionProvider.get<Node>(key = depth)

    @Benchmark
    fun koin_transientChainResolve(): Any = koin.get<Node>(depthQualifier)
}
