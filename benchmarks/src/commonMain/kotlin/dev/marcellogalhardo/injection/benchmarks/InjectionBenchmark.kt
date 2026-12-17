package dev.marcellogalhardo.injection.benchmarks

import dev.marcellogalhardo.injection.core.ServiceCollection
import dev.marcellogalhardo.injection.core.ServiceProvider
import dev.marcellogalhardo.injection.core.ServiceScope
import dev.marcellogalhardo.injection.core.addScoped
import dev.marcellogalhardo.injection.core.addSingleton
import dev.marcellogalhardo.injection.core.addTransient
import dev.marcellogalhardo.injection.core.get
import kotlinx.benchmark.Benchmark
import kotlinx.benchmark.Scope
import kotlinx.benchmark.Setup
import kotlinx.benchmark.State
import kotlinx.benchmark.TearDown

/** Microbenchmarks for singleton, scoped, transient, keyed, and scope-creation resolution. */
@State(Scope.Benchmark)
open class InjectionBenchmark {

    private class Clock
    private class Repo(val clock: Clock)
    private class UseCase(val repo: Repo)

    private lateinit var provider: ServiceProvider
    private lateinit var scope: ServiceScope

    @Setup
    fun setup() {
        val services = ServiceCollection()
            .addSingleton { Clock() }
            .addSingleton(key = "utc") { Clock() }
            .addScoped { Repo(get()) }
            .addTransient { UseCase(get()) }
        provider = ServiceProvider(services)
        scope = provider.createScope()
        // Prime singleton and scoped caches for steady-state reads.
        val _ = provider.get<Clock>()
        val _ = provider.get<Clock>(key = "utc")
        val _ = scope.serviceProvider.get<Repo>()
    }

    @TearDown
    fun tearDown() {
        scope.close()
        provider.close()
    }

    @Benchmark
    fun singletonGet(): Any = provider.get<Clock>()

    @Benchmark
    fun keyedSingletonGet(): Any = provider.get<Clock>(key = "utc")

    @Benchmark
    fun scopedGet(): Any = scope.serviceProvider.get<Repo>()

    @Benchmark
    fun transientGet(): Any = scope.serviceProvider.get<UseCase>()

    @Benchmark
    fun createScopeAndResolve(): Any = provider.createScope().use { s ->
        s.serviceProvider.get<Repo>()
    }
}
