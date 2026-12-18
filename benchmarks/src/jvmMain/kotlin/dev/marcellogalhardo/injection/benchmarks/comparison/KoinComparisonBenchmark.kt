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
import org.koin.core.Koin
import org.koin.core.module.dsl.factoryOf
import org.koin.core.qualifier.named
import org.koin.core.scope.Scope as KoinScope
import org.koin.dsl.koinApplication
import org.koin.dsl.module

/**
 * JVM JMH reference comparison between `injection-core` and Koin 4.0.4 (Apple Silicon, JDK 25).
 *
 * | Operation | `injection-core` | Koin 4.0.4 |
 * |---|---:|---:|
 * | `singletonGet` | 18.6 ns | 69.5 ns |
 * | `keyedSingletonGet` | 16.1 ns | 72.6 ns |
 * | `scopedGet` | 20.6 ns | 89.6 ns |
 * | `transientGet` | 47.8 ns | 318 ns |
 * | `create` / `factoryOf` (2 deps) | 64.7 ns | 443 ns |
 * | `createScopeAndResolve` | 78.7 ns | 519 ns |
 * | `build100` | 1.71 us | 11.3 us |
 */
@State(Scope.Benchmark)
open class KoinComparisonBenchmark {

    private class Clock
    private class Repo(val clock: Clock) : AutoCloseable {
        override fun close() = Unit
    }
    private class UseCase(val repo: Repo)
    private class CreatedUseCase(val clock: Clock, val repo: Repo)
    private class Item(val id: Int)
    private class RequestScopeTag

    private lateinit var injectionProvider: ServiceProvider
    private lateinit var injectionScope: ServiceScope
    private lateinit var injection100: ServiceCollection

    private lateinit var koin: Koin
    private lateinit var koinScope: KoinScope
    private val koin100Module = module {
        for (i in 0 until 100) {
            single(named(i.toString())) { Item(i) }
        }
    }
    private val utcQualifier = named("utc")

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

        val koinApp = koinApplication {
            modules(
                module {
                    single { Clock() }
                    single(utcQualifier) { Clock() }
                    scope<RequestScopeTag> {
                        scoped { Repo(get()) }
                        factory { UseCase(get()) }
                        factoryOf(::CreatedUseCase)
                    }
                },
            )
        }
        koin = koinApp.koin
        koinScope = koin.createScope<RequestScopeTag>("bench-scope")
        val _ = koin.get<Clock>()
        val _ = koin.get<Clock>(utcQualifier)
        val _ = koinScope.get<Repo>()
    }

    @TearDown
    fun tearDown() {
        injectionScope.close()
        injectionProvider.close()
        koinScope.close()
        koin.close()
    }

    @Benchmark
    fun injection_singletonGet(): Any = injectionProvider.get<Clock>()

    @Benchmark
    fun koin_singletonGet(): Any = koin.get<Clock>()

    @Benchmark
    fun injection_keyedSingletonGet(): Any = injectionProvider.get<Clock>(key = "utc")

    @Benchmark
    fun koin_keyedSingletonGet(): Any = koin.get<Clock>(utcQualifier)

    @Benchmark
    fun injection_scopedGet(): Any = injectionScope.serviceProvider.get<Repo>()

    @Benchmark
    fun koin_scopedGet(): Any = koinScope.get<Repo>()

    @Benchmark
    fun injection_transientGet(): Any = injectionScope.serviceProvider.get<UseCase>()

    @Benchmark
    fun koin_transientGet(): Any = koinScope.get<UseCase>()

    @Benchmark
    fun injection_createConstructorRef(): Any = injectionScope.serviceProvider.get<CreatedUseCase>()

    @Benchmark
    fun koin_factoryOf(): Any = koinScope.get<CreatedUseCase>()

    @Benchmark
    fun injection_createScopeAndResolve(): Any = injectionProvider.createScope().use { s ->
        s.serviceProvider.get<Repo>()
    }

    @Benchmark
    fun koin_createScopeAndResolve(): Any {
        val s = koin.createScope<RequestScopeTag>("tmp")
        return try {
            s.get<Repo>()
        } finally {
            s.close()
        }
    }

    @Benchmark
    fun injection_build100(): Any = ServiceProvider(injection100)

    @Benchmark
    fun koin_build100(): Any = koinApplication { modules(koin100Module) }
}
