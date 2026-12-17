package dev.marcellogalhardo.injection.benchmarks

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

/** Depth benchmarks for transient dependency chains and build-time graph validation. */
@State(Scope.Benchmark)
open class InjectionDepthBenchmark {

    private class Node(val depth: Int, val child: Node?)

    @Param("1", "10", "50", "200")
    var depth: Int = 1

    private lateinit var chainCollection: ServiceCollection
    private lateinit var chainProvider: ServiceProvider

    @Setup
    fun setup() {
        val services = ServiceCollection()
        services.addTransient(key = 0) { Node(0, null) }
        for (i in 1..depth) {
            services.addTransient(key = i) { Node(i, get(key = i - 1)) }
        }
        chainCollection = services
        chainProvider = ServiceProvider(services)
    }

    @TearDown
    fun tearDown() {
        chainProvider.close()
    }

    @Benchmark
    fun transientChainResolve(): Any = chainProvider.get<Node>(key = depth)

    @Benchmark
    fun validateOnBuildChain(): Any = ServiceProvider(
        services = chainCollection,
        validateScopes = true,
        validateOnBuild = true,
    )
}
