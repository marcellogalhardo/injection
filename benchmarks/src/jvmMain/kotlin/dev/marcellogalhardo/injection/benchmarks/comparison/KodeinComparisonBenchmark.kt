package dev.marcellogalhardo.injection.benchmarks.comparison

import dev.marcellogalhardo.injection.core.ServiceCollection
import dev.marcellogalhardo.injection.core.ServiceProvider
import dev.marcellogalhardo.injection.core.ServiceScope
import dev.marcellogalhardo.injection.core.addScoped
import dev.marcellogalhardo.injection.core.addSingleton
import dev.marcellogalhardo.injection.core.addTransient
import dev.marcellogalhardo.injection.core.create
import dev.marcellogalhardo.injection.core.get
import kotlinx.benchmark.Benchmark
import kotlinx.benchmark.Scope
import kotlinx.benchmark.Setup
import kotlinx.benchmark.State
import kotlinx.benchmark.TearDown
import org.kodein.di.DI
import org.kodein.di.DirectDI
import org.kodein.di.bind
import org.kodein.di.bindProvider
import org.kodein.di.bindSingleton
import org.kodein.di.bindings.Scope as KodeinScope
import org.kodein.di.bindings.ScopeRegistry
import org.kodein.di.bindings.StandardScopeRegistry
import org.kodein.di.direct
import org.kodein.di.instance
import org.kodein.di.new
import org.kodein.di.on
import org.kodein.di.scoped
import org.kodein.di.singleton

/**
 * JVM JMH reference comparison between `injection-core` and Kodein-DI 7.25.0 (Apple Silicon, JDK 25).
 *
 * | Operation | `injection-core` | Kodein-DI 7.25.0 |
 * |---|---:|---:|
 * | `singletonGet` | 18.5 ns | 45.2 ns |
 * | `keyedSingletonGet` | 16.0 ns | 43.4 ns |
 * | `scopedGet` | 20.4 ns | 49.9 ns |
 * | `transientGet` | 54.0 ns | 108 ns |
 * | `create` / `new` (2 deps) | 75.3 ns | 156 ns |
 * | `createScopeAndResolve` | 88.8 ns | 166 ns |
 * | `build100` | 1.84 us | 13.7 us |
 */
@State(Scope.Benchmark)
open class KodeinComparisonBenchmark {

    private class Clock
    private class Repo(val clock: Clock) : AutoCloseable {
        override fun close() = Unit
    }
    private class UseCase(val repo: Repo)
    private class CreatedUseCase(val clock: Clock, val repo: Repo)
    private class Item(val id: Int)

    private class RequestContext {
        val registry: ScopeRegistry = StandardScopeRegistry()
    }

    private object RequestScope : KodeinScope<RequestContext> {
        override fun getRegistry(context: RequestContext): ScopeRegistry = context.registry
    }

    private lateinit var injectionProvider: ServiceProvider
    private lateinit var injectionScope: ServiceScope
    private lateinit var injection100: ServiceCollection

    private lateinit var kodein: DirectDI
    private lateinit var kodeinScoped: DirectDI
    private lateinit var requestCtx: RequestContext

    @Setup
    fun setup() {
        val services = ServiceCollection()
            .addSingleton { Clock() }
            .addSingleton(key = "utc") { Clock() }
            .addScoped { Repo(get()) }
            .addTransient { UseCase(get()) }
            .addTransient { create(::CreatedUseCase) }
        injectionProvider = ServiceProvider(services)
        injectionScope = injectionProvider.createScope()
        val _ = injectionProvider.get<Clock>()
        val _ = injectionProvider.get<Clock>(key = "utc")
        val _ = injectionScope.serviceProvider.get<Repo>()

        injection100 = ServiceCollection().apply {
            for (i in 0 until 100) {
                addSingleton(key = i) { Item(i) }
            }
        }

        val scopedDi = DI {
            bindSingleton { Clock() }
            bindSingleton(tag = "utc") { Clock() }
            bind<Repo>() with scoped(RequestScope).singleton { Repo(instance()) }
            bindProvider { UseCase(instance()) }
            bindProvider { new(::CreatedUseCase) }
        }
        kodein = scopedDi.direct
        requestCtx = RequestContext()
        kodeinScoped = scopedDi.on(requestCtx).direct
        val _ = kodein.instance<Clock>()
        val _ = kodein.instance<Clock>(tag = "utc")
        val _ = kodeinScoped.instance<Repo>()
    }

    @TearDown
    fun tearDown() {
        injectionScope.close()
        injectionProvider.close()
        requestCtx.registry.clear()
    }

    @Benchmark
    fun injection_singletonGet(): Any = injectionProvider.get<Clock>()

    @Benchmark
    fun kodein_singletonGet(): Any = kodein.instance<Clock>()

    @Benchmark
    fun injection_keyedSingletonGet(): Any = injectionProvider.get<Clock>(key = "utc")

    @Benchmark
    fun kodein_keyedSingletonGet(): Any = kodein.instance<Clock>(tag = "utc")

    @Benchmark
    fun injection_scopedGet(): Any = injectionScope.serviceProvider.get<Repo>()

    @Benchmark
    fun kodein_scopedGet(): Any = kodeinScoped.instance<Repo>()

    @Benchmark
    fun injection_transientGet(): Any = injectionScope.serviceProvider.get<UseCase>()

    @Benchmark
    fun kodein_transientGet(): Any = kodeinScoped.instance<UseCase>()

    @Benchmark
    fun injection_createConstructorRef(): Any = injectionScope.serviceProvider.get<CreatedUseCase>()

    @Benchmark
    fun kodein_newConstructorRef(): Any = kodeinScoped.instance<CreatedUseCase>()

    @Benchmark
    fun injection_createScopeAndResolve(): Any = injectionProvider.createScope().use { s ->
        s.serviceProvider.get<Repo>()
    }

    @Benchmark
    fun kodein_createScopeAndResolve(): Any {
        val ctx = RequestContext()
        return try {
            kodein.on(ctx).instance<Repo>()
        } finally {
            ctx.registry.clear()
        }
    }

    @Benchmark
    fun injection_build100(): Any = ServiceProvider(injection100)

    @Benchmark
    fun kodein_build100(): Any = DI {
        for (i in 0 until 100) {
            bindSingleton(tag = i) { Item(i) }
        }
    }
}
