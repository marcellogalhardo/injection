package dev.marcellogalhardo.injection.benchmarks.comparison

import dev.marcellogalhardo.injection.core.ServiceCollection
import dev.marcellogalhardo.injection.core.ServiceProvider
import dev.marcellogalhardo.injection.core.addSingleton
import dev.marcellogalhardo.injection.core.get
import kotlinx.benchmark.Benchmark
import kotlinx.benchmark.Scope
import kotlinx.benchmark.Setup
import kotlinx.benchmark.State
import kotlinx.benchmark.TearDown
import kotlin.reflect.KClass
import kotlin.reflect.KType
import kotlin.reflect.typeOf

/**
 * JVM JMH microbenchmark comparing `KClass` vs `KType` (`typeOf`) map lookup cost (Apple Silicon, JDK 25).
 *
 * | Lookup | `KClass` map | `KType` map | `ServiceProvider.get` |
 * |---|---:|---:|---:|
 * | Simple (`Clock`) | 3.83 ns | 10.8 ns | 18.6 ns |
 * | Keyed simple (`Clock`, `"utc"`) | 5.86 ns | 12.2 ns | 16.0 ns |
 * | Generic (`Repo<String>`) | 5.98 ns (manual key) | 22.5 ns | 29.4 ns |
 * | Nested generic (`Map<String, List<Int>>`) | erased | 66.8 ns | 92.6 ns |
 */
@State(Scope.Benchmark)
open class TypeKeyComparisonBenchmark {

    private class Clock
    private class Repo<T>

    private data class KClassKey(val kclass: KClass<*>, val key: Any?)
    private data class KTypeKey(val ktype: KType, val key: Any?)

    private lateinit var kclassMap: Map<KClassKey, Any>
    private lateinit var ktypeMap: Map<KTypeKey, Any>
    private lateinit var provider: ServiceProvider

    @Setup
    fun setup() {
        val clock = Clock()
        val utcClock = Clock()
        val stringRepo = Repo<String>()
        val nestedMap: Map<String, List<Int>> = mapOf("a" to listOf(1))

        kclassMap = mapOf(
            KClassKey(Clock::class, null) to clock,
            KClassKey(Clock::class, "utc") to utcClock,
            KClassKey(Repo::class, "string") to stringRepo,
        )

        ktypeMap = mapOf(
            KTypeKey(typeOf<Clock>(), null) to clock,
            KTypeKey(typeOf<Clock>(), "utc") to utcClock,
            KTypeKey(typeOf<Repo<String>>(), null) to stringRepo,
            KTypeKey(typeOf<Map<String, List<Int>>>(), null) to nestedMap,
        )

        val services = ServiceCollection()
            .addSingleton { clock }
            .addSingleton(key = "utc") { utcClock }
            .addSingleton<Repo<String>> { stringRepo }
            .addSingleton<Map<String, List<Int>>> { nestedMap }
        provider = ServiceProvider(services)
        val _ = provider.get<Clock>()
        val _ = provider.get<Clock>(key = "utc")
        val _ = provider.get<Repo<String>>()
        val _ = provider.get<Map<String, List<Int>>>()
    }

    @TearDown
    fun tearDown() {
        provider.close()
    }

    @Benchmark
    fun kclass_simpleLookup(): Any = kclassMap.getValue(KClassKey(Clock::class, null))

    @Benchmark
    fun ktype_simpleLookup(): Any = ktypeMap.getValue(KTypeKey(typeOf<Clock>(), null))

    @Benchmark
    fun kclass_keyedLookup(): Any = kclassMap.getValue(KClassKey(Clock::class, "utc"))

    @Benchmark
    fun ktype_keyedLookup(): Any = ktypeMap.getValue(KTypeKey(typeOf<Clock>(), "utc"))

    @Benchmark
    fun kclass_genericWithKey(): Any = kclassMap.getValue(KClassKey(Repo::class, "string"))

    @Benchmark
    fun ktype_genericLookup(): Any = ktypeMap.getValue(KTypeKey(typeOf<Repo<String>>(), null))

    @Benchmark
    fun ktype_nestedGenericLookup(): Any = ktypeMap.getValue(KTypeKey(typeOf<Map<String, List<Int>>>(), null))

    @Benchmark
    fun provider_simpleGet(): Any = provider.get<Clock>()

    @Benchmark
    fun provider_genericGet(): Any = provider.get<Repo<String>>()

    @Benchmark
    fun provider_nestedGenericGet(): Any = provider.get<Map<String, List<Int>>>()
}
