package dev.marcellogalhardo.injection.benchmarks

import dev.marcellogalhardo.injection.core.ServiceCollection
import dev.marcellogalhardo.injection.core.ServiceProvider
import dev.marcellogalhardo.injection.core.ServiceScope
import dev.marcellogalhardo.injection.core.addScoped
import dev.marcellogalhardo.injection.core.addSingleton
import dev.marcellogalhardo.injection.core.addTransient
import dev.marcellogalhardo.injection.core.create
import dev.marcellogalhardo.injection.core.get
import dev.marcellogalhardo.injection.core.getAll
import kotlinx.benchmark.Benchmark
import kotlinx.benchmark.Scope
import kotlinx.benchmark.Setup
import kotlinx.benchmark.State
import kotlinx.benchmark.TearDown

/** Microbenchmarks for core resolution primitives, constructor references, and scope lifecycle. */
@State(Scope.Benchmark)
open class InjectionBenchmark {

    private interface Plugin
    private class PluginA : Plugin
    private class PluginB : Plugin
    private class PluginC : Plugin

    private class Clock
    private class Repo(val clock: Clock) : AutoCloseable {
        override fun close() = Unit
    }
    private class UseCase(val repo: Repo)
    private class CreatedUseCase(val clock: Clock, val repo: Repo)

    private lateinit var collection: ServiceCollection
    private lateinit var provider: ServiceProvider
    private lateinit var scope: ServiceScope

    @Setup
    fun setup() {
        collection = ServiceCollection()
            .addSingleton { Clock() }
            .addSingleton(key = "utc") { Clock() }
            .addScoped { Repo(get()) }
            .addTransient { UseCase(get()) }
            .addTransient { create(::CreatedUseCase) }
            .addSingleton<Plugin> { PluginA() }
            .addSingleton<Plugin> { PluginB() }
            .addSingleton<Plugin> { PluginC() }
        provider = ServiceProvider(collection)
        scope = provider.createScope()
        // Prime singleton and scoped caches for steady-state reads.
        val _ = provider.get<Clock>()
        val _ = provider.get<Clock>(key = "utc")
        val _ = provider.getAll<Plugin>()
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
    fun createConstructorRef(): Any = scope.serviceProvider.get<CreatedUseCase>()

    @Benchmark
    fun getAll(): Any = provider.getAll<Plugin>()

    @Benchmark
    fun createScopeAndResolve(): Any = provider.createScope().use { s ->
        s.serviceProvider.get<Repo>()
    }

    @Benchmark
    fun buildProviderValidated(): Any = ServiceProvider(
        services = collection,
        validateScopes = true,
        validateOnBuild = true,
    ).use { it }
}
