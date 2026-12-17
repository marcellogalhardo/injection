package dev.marcellogalhardo.injection.core

import kotlin.reflect.typeOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class ServiceProviderTest {

    private interface Greeting
    private class HelloGreeting : Greeting
    private class HiGreeting : Greeting

    private interface Repository<T> {
        fun label(): String
    }

    private class StringRepository : Repository<String> {
        override fun label(): String = "string"
    }

    private class IntRepository : Repository<Int> {
        override fun label(): String = "int"
    }

    private class Counter(val id: Int)
    private class ScopedDep(val id: Int)
    private class SingletonUsingScoped(val dep: ScopedDep)
    private class NeedsMissing(val missing: Greeting)
    private class CycleA(val b: CycleB)
    private class CycleB(val a: CycleA)
    private class ChainA(val b: ChainB)
    private class ChainB(val c: ChainC)
    private class ChainC(val a: ChainA)
    private class TransientUsingScoped(val dep: ScopedDep)
    private class SingletonUsingTransientScoped(val mid: TransientUsingScoped)
    private class Dep1
    private class Dep2
    private class Dep3
    private class Dep4
    private class Dep5
    private class Dep6
    private class Dep7
    private class Dep8
    private class EightDepService(
        val d1: Dep1,
        val d2: Dep2,
        val d3: Dep3,
        val d4: Dep4,
        val d5: Dep5,
        val d6: Dep6,
        val d7: Dep7,
        val d8: Dep8,
    )
    private class MultiDepService(
        val greeting: Greeting,
        val stringRepo: Repository<String>,
        val intRepo: Repository<Int>,
    )

    private class FailingCloseResource(
        val name: String,
        private val closedLog: MutableList<String>,
    ) : AutoCloseable {
        override fun close() {
            val _ = closedLog.add(name)
            throw RuntimeException("close failed: $name")
        }
    }

    private class TrackedResource(
        val name: String,
        private val closedLog: MutableList<String>,
    ) : AutoCloseable {
        override fun close() {
            val _ = closedLog.add(name)
        }
    }

    @Test
    fun singletonScopedAndTransientLifetimesBehaveCorrectly() {
        var singletonCount = 0
        var scopedCount = 0
        var transientCount = 0

        val provider = createProvider {
            addSingleton { Counter(++singletonCount) }
            addScoped<Counter>(key = "scoped") { Counter(++scopedCount) }
            addTransient<Counter>(key = "transient") { Counter(++transientCount) }
        }

        val s1 = provider.get<Counter>()
        val s2 = provider.get<Counter>()
        assertSame(s1, s2)
        assertEquals(1, singletonCount)

        provider.createScope().use { scope1 ->
            val sc1a = scope1.serviceProvider.get<Counter>(key = "scoped")
            val sc1b = scope1.serviceProvider.get<Counter>(key = "scoped")
            assertSame(sc1a, sc1b)
            assertSame(s1, scope1.serviceProvider.get<Counter>())

            val t1 = scope1.serviceProvider.get<Counter>(key = "transient")
            val t2 = scope1.serviceProvider.get<Counter>(key = "transient")
            assertNotSame(t1, t2)
            assertEquals(2, transientCount)

            provider.createScope().use { scope2 ->
                val sc2 = scope2.serviceProvider.get<Counter>(key = "scoped")
                assertNotSame(sc1a, sc2)
            }
        }
        assertEquals(2, scopedCount)
        provider.close()
    }

    @Test
    fun keyedServicesAndMultipleRegistrationsWorkAsExpected() {
        val provider = createProvider {
            addSingleton<Greeting> { HelloGreeting() }
            addSingleton<Greeting> { HiGreeting() }
            addSingleton<Greeting>(key = "hello") { HelloGreeting() }
            addSingleton<Greeting>(key = "hi") { HiGreeting() }
        }

        // Last registration wins for single resolution; getAll returns all in order.
        assertTrue(provider.get<Greeting>() is HiGreeting)
        val all = provider.getAll<Greeting>()
        assertEquals(2, all.size)
        assertTrue(all[0] is HelloGreeting)
        assertTrue(all[1] is HiGreeting)

        // Keyed services resolve independently.
        assertTrue(provider.get<Greeting>(key = "hello") is HelloGreeting)
        assertTrue(provider.get<Greeting>(key = "hi") is HiGreeting)
        assertNull(provider.getOrNull<Greeting>(key = "unknown"))
        provider.close()
    }

    @Test
    fun closedGenericTypesResolveIndependentlyViaKType() {
        val provider = createProvider(validateOnBuild = true) {
            addSingleton<Repository<String>> { StringRepository() }
            addSingleton<Repository<Int>> { IntRepository() }
            addSingleton<List<String>> { listOf("a", "b") }
            addSingleton<List<Int>> { listOf(1, 2, 3) }
            addSingleton<Repository<String>>(key = "alt") { StringRepository() }
        }

        assertEquals("string", provider.get<Repository<String>>().label())
        assertEquals("int", provider.get<Repository<Int>>().label())
        assertEquals(listOf("a", "b"), provider.get<List<String>>())
        assertEquals(listOf(1, 2, 3), provider.get<List<Int>>())
        assertNotSame(
            provider.get<Repository<String>>(),
            provider.get<Repository<String>>(key = "alt"),
        )
        assertNull(provider.getOrNull<Repository<Double>>())
        provider.close()
    }

    @Test
    fun collectionComposesAddAllRemoveAllAndAddIfAbsent() {
        val greetingModule = ServiceCollection().apply {
            addSingleton<Greeting> { HiGreeting() }
            addSingletonIfAbsent<Greeting> { HelloGreeting() }
            addSingletonIfAbsent<Greeting>(key = "primary") { HelloGreeting() }
            addSingletonIfAbsent<Greeting>(key = "primary") { HiGreeting() }
        }
        val repoModule = ServiceCollection().apply {
            addSingleton<Repository<Int>> { IntRepository() }
        }
        val removedModule = ServiceCollection().apply {
            addSingleton<Repository<String>> { StringRepository() }
        }

        val provider = createProvider(validateOnBuild = true) {
            addAll(greetingModule)
            addAll(repoModule)
            addAll(removedModule)
            removeAll(removedModule)
        }

        assertTrue(provider.get<Greeting>() is HiGreeting)
        assertEquals(1, provider.getAll<Greeting>().size)
        assertTrue(provider.get<Greeting>(key = "primary") is HelloGreeting)
        assertEquals(1, provider.getAll<Greeting>(key = "primary").size)
        assertEquals("int", provider.get<Repository<Int>>().label())
        assertNull(provider.getOrNull<Repository<String>>())
        provider.close()
    }

    @Test
    fun validateScopesRejectsRootScopedResolutionAndCaptiveDependencies() {
        val provider = createProvider(validateScopes = true) {
            addScoped { ScopedDep(1) }
            addSingleton { SingletonUsingScoped(get()) }
        }

        // Direct scoped resolution from root fails.
        assertFailsWith<IllegalStateException> {
            val _ = provider.get<ScopedDep>()
        }

        // Singleton capturing a scoped service fails even when triggered from inside a scope.
        provider.createScope().use { scope ->
            val _ = scope.serviceProvider.get<ScopedDep>() // valid
            assertFailsWith<IllegalStateException> {
                val _ = scope.serviceProvider.get<SingletonUsingScoped>()
            }
        }
        provider.close()
    }

    @Test
    fun validateOnBuildCatchesMissingAndCaptiveDependenciesAtStartup() {
        val error = assertFailsWith<ServiceValidationException> {
            val _ = createProvider(validateScopes = true, validateOnBuild = true) {
                addScoped { ScopedDep(1) }
                addSingleton { SingletonUsingScoped(get()) }
                addTransient { NeedsMissing(get()) }
            }
        }

        assertEquals(2, error.errors.size)
        assertTrue(error.message!!.contains("Cannot consume scoped service"))
        assertTrue(error.message!!.contains("No service registered"))
    }

    @Test
    fun validateOnBuildSucceedsForValidGraphAndDisposesTemporaryValidationScope() {
        val closed = mutableListOf<String>()
        val provider = createProvider(validateScopes = true, validateOnBuild = true) {
            addSingleton { TrackedResource("singleton", closed) }
            addScoped<TrackedResource>(key = "scoped") { TrackedResource("scoped", closed) }
            addTransient<TrackedResource>(key = "transient") { TrackedResource("transient", closed) }
        }

        // Temporary validation scope closed scoped & transient, while singleton stays alive.
        assertEquals(listOf("transient", "scoped"), closed)

        provider.close()
        assertEquals(listOf("transient", "scoped", "singleton"), closed)
    }

    @Test
    fun circularDependencyThrowsClearError() {
        val error = assertFailsWith<IllegalStateException> {
            val _ = createProvider(validateOnBuild = true) {
                addSingleton { CycleA(get()) }
                addSingleton { CycleB(get()) }
            }
        }
        assertTrue(error.message!!.contains("Circular dependency detected"))
    }

    @Test
    fun autoCloseableInstancesDisposeInLifoOrderAndClosedProviderThrows() {
        val closed = mutableListOf<String>()

        val provider = createProvider {
            addSingleton<TrackedResource>(key = "s1") { TrackedResource("s1", closed) }
            addSingleton<TrackedResource>(key = "s2") { TrackedResource("s2", closed) }
            addScoped<TrackedResource>(key = "sc1") { TrackedResource("sc1", closed) }
            addTransient<TrackedResource>(key = "t1") { TrackedResource("t1", closed) }
        }

        val _ = provider.get<TrackedResource>(key = "s1")
        val _ = provider.get<TrackedResource>(key = "s2")

        provider.createScope().use { scope ->
            val _ = scope.serviceProvider.get<TrackedResource>(key = "sc1")
            val _ = scope.serviceProvider.get<TrackedResource>(key = "t1")
        }
        // Scope closed transient then scoped (LIFO).
        assertEquals(listOf("t1", "sc1"), closed)

        provider.close()
        // Root closed s2 then s1 (LIFO).
        assertEquals(listOf("t1", "sc1", "s2", "s1"), closed)

        assertFailsWith<IllegalStateException> {
            val _ = provider.get<TrackedResource>(key = "s1")
        }
    }

    @Test
    fun serviceProviderResolvesItselfInRootAndScope() {
        val provider = createProvider {}
        assertSame(provider, provider.get<ServiceProvider>())
        provider.createScope().use { scope ->
            assertSame(scope.serviceProvider, scope.serviceProvider.get<ServiceProvider>())
        }
        provider.close()
    }

    @Test
    fun createResolvesConstructorReferencesIncludingGenerics() {
        val provider = createProvider(validateOnBuild = true) {
            addSingleton<Greeting> { create(::HelloGreeting) }
            addSingleton<Repository<String>> { create(::StringRepository) }
            addSingleton<Repository<Int>> { create(::IntRepository) }
            addSingleton { create(::MultiDepService) }
        }

        val service = provider.get<MultiDepService>()
        assertTrue(service.greeting is HelloGreeting)
        assertEquals("string", service.stringRepo.label())
        assertEquals("int", service.intRepo.label())
        provider.close()
    }

    @Test
    fun createFailsValidationWhenConstructorDependencyIsMissing() {
        val error = assertFailsWith<ServiceValidationException> {
            val _ = createProvider(validateOnBuild = true) {
                addTransient { create(::NeedsMissing) }
            }
        }
        assertEquals(1, error.errors.size)
        assertTrue(error.message!!.contains("No service registered"))
    }

    @Test
    fun replaceAndRemoveAllByTypeRespectKeys() {
        val provider = createProvider {
            addSingleton<Greeting> { HelloGreeting() }
            addSingleton<Greeting> { HiGreeting() }
            addSingleton<Greeting>(key = "kept") { HelloGreeting() }
            addSingleton<Greeting>(key = "removed") { HiGreeting() }

            replace(ServiceDescriptor.singleton(typeOf<Greeting>()) { HelloGreeting() })
            removeAll(typeOf<Greeting>(), key = "removed")
        }

        // Default unkeyed Greeting was replaced with a single HelloGreeting.
        val defaults = provider.getAll<Greeting>()
        assertEquals(1, defaults.size)
        assertTrue(defaults.single() is HelloGreeting)
        // Other keys stayed intact or removed as requested.
        assertTrue(provider.get<Greeting>(key = "kept") is HelloGreeting)
        assertNull(provider.getOrNull<Greeting>(key = "removed"))
        provider.close()
    }

    @Test
    fun addScopedIfAbsentAndAddTransientIfAbsentSkipExisting() {
        var scopedCount = 0
        var transientCount = 0
        val provider = createProvider {
            addScoped { ScopedDep(++scopedCount) }
            addScopedIfAbsent { ScopedDep(999) }
            addTransient { Counter(++transientCount) }
            addTransientIfAbsent { Counter(999) }
            addScopedIfAbsent<ScopedDep>(key = "k") { ScopedDep(42) }
            addScopedIfAbsent<ScopedDep>(key = "k") { ScopedDep(100) }
        }

        provider.createScope().use { scope ->
            assertEquals(1, scope.serviceProvider.get<ScopedDep>().id)
            assertEquals(42, scope.serviceProvider.get<ScopedDep>(key = "k").id)
            assertEquals(1, scope.serviceProvider.get<Counter>().id)
            assertEquals(2, scope.serviceProvider.get<Counter>().id)
        }
        provider.close()
    }

    @Test
    fun closedScopeThrowsAndDoubleCloseIsIdempotent() {
        val closed = mutableListOf<String>()
        val provider = createProvider {
            addSingleton<TrackedResource>(key = "root") { TrackedResource("root", closed) }
            addScoped<TrackedResource>(key = "scoped") { TrackedResource("scoped", closed) }
        }

        val _ = provider.get<TrackedResource>(key = "root")
        val scope = provider.createScope()
        val _ = scope.serviceProvider.get<TrackedResource>(key = "scoped")
        scope.close()
        scope.close() // idempotent

        assertFailsWith<IllegalStateException> {
            val _ = scope.serviceProvider.get<TrackedResource>(key = "scoped")
        }

        provider.close()
        provider.close() // idempotent
        assertEquals(listOf("scoped", "root"), closed)

        assertFailsWith<IllegalStateException> {
            val _ = provider.createScope()
        }
    }

    @Test
    fun disposalClosesAllRemainingResourcesWhenOneCloseThrows() {
        val closed = mutableListOf<String>()
        val provider = createProvider {
            addSingleton<AutoCloseable>(key = "first") { TrackedResource("first", closed) }
            addSingleton<AutoCloseable>(key = "boom1") { FailingCloseResource("boom1", closed) }
            addSingleton<AutoCloseable>(key = "boom2") { FailingCloseResource("boom2", closed) }
        }

        val _ = provider.get<AutoCloseable>(key = "first")
        val _ = provider.get<AutoCloseable>(key = "boom1")
        val _ = provider.get<AutoCloseable>(key = "boom2")

        val failure = assertFailsWith<RuntimeException> {
            provider.close()
        }
        // All 3 closed in LIFO order despite 2 throwing; second error attached as suppressed.
        assertEquals(listOf("boom2", "boom1", "first"), closed)
        assertTrue(failure.message!!.contains("boom2"))
        assertEquals(1, failure.suppressedExceptions.size)
        assertTrue(failure.suppressedExceptions.first().message!!.contains("boom1"))
    }

    @Test
    fun validateScopesFalseAllowsScopedResolutionFromRoot() {
        val closed = mutableListOf<String>()
        val provider = createProvider(validateScopes = false) {
            addScoped { TrackedResource("root-scoped", closed) }
        }

        val r1 = provider.get<TrackedResource>()
        val r2 = provider.get<TrackedResource>()
        assertSame(r1, r2)

        provider.close()
        assertEquals(listOf("root-scoped"), closed)
    }

    @Test
    fun validateScopesCatchesIndirectCaptiveDependencyThroughTransient() {
        val error = assertFailsWith<ServiceValidationException> {
            val _ = createProvider(validateScopes = true, validateOnBuild = true) {
                addScoped { ScopedDep(1) }
                addTransient { create(::TransientUsingScoped) }
                addSingleton { create(::SingletonUsingTransientScoped) }
            }
        }
        assertEquals(1, error.errors.size)
        assertTrue(error.message!!.contains("Cannot consume scoped service"))
    }

    @Test
    fun threeNodeCycleAtRuntimeCleansResolutionStackForLaterCalls() {
        val provider = createProvider {
            addSingleton { create(::ChainA) }
            addSingleton { create(::ChainB) }
            addSingleton { create(::ChainC) }
            addSingleton<Greeting> { HelloGreeting() }
        }

        val err = assertFailsWith<IllegalStateException> {
            val _ = provider.get<ChainA>()
        }
        assertTrue(err.message!!.contains("Circular dependency detected"))
        assertTrue(err.message!!.contains("ChainA"))
        assertTrue(err.message!!.contains("ChainB"))
        assertTrue(err.message!!.contains("ChainC"))

        // Resolution stack was cleaned in finally so unrelated services still resolve cleanly.
        assertTrue(provider.get<Greeting>() is HelloGreeting)
        provider.close()
    }

    @Test
    fun validateOnBuildDisposesAlreadyCreatedSingletonsWhenBuildFails() {
        val closed = mutableListOf<String>()
        assertFailsWith<ServiceValidationException> {
            val _ = createProvider(validateOnBuild = true) {
                addSingleton { TrackedResource("created-before-failure", closed) }
                addSingleton { create(::NeedsMissing) }
            }
        }
        assertEquals(listOf("created-before-failure"), closed)
    }

    @Test
    fun createSupportsEightParametersAndScopedLifetime() {
        val provider = createProvider(validateScopes = true, validateOnBuild = true) {
            addSingleton { create(::Dep1) }
            addSingleton { create(::Dep2) }
            addSingleton { create(::Dep3) }
            addSingleton { create(::Dep4) }
            addScoped { create(::Dep5) }
            addScoped { create(::Dep6) }
            addTransient { create(::Dep7) }
            addTransient { create(::Dep8) }
            addScoped { create(::EightDepService) }
        }

        provider.createScope().use { scope ->
            val a = scope.serviceProvider.get<EightDepService>()
            val b = scope.serviceProvider.get<EightDepService>()
            assertSame(a, b)
            assertSame(a.d1, provider.get<Dep1>())
        }
        provider.close()
    }

    @Test
    fun nestedScopeIsIndependentAndGetServicesCachesScopedDescriptorsSeparately() {
        val provider = createProvider(validateScopes = true) {
            addScoped<Greeting> { HelloGreeting() }
            addScoped<Greeting> { HiGreeting() }
        }

        val scope1 = provider.createScope()
        val scope2 = scope1.serviceProvider.createScope()

        val list1a = scope1.serviceProvider.getAll<Greeting>()
        val list1b = scope1.serviceProvider.getAll<Greeting>()
        val list2 = scope2.serviceProvider.getAll<Greeting>()

        assertEquals(2, list1a.size)
        assertSame(list1a[0], list1b[0])
        assertSame(list1a[1], list1b[1])
        assertNotSame(list1a[0], list2[0])
        assertNotSame(list1a[1], list2[1])

        // Closing scope1 does not close scope2.
        scope1.close()
        assertEquals(2, scope2.serviceProvider.getAll<Greeting>().size)
        assertTrue(scope2.serviceProvider.getAll<Counter>().isEmpty())
        scope2.close()
        provider.close()
    }

    @Test
    fun mutatingSourceCollectionAfterBuildDoesNotAffectBuiltProvider() {
        val module = ServiceCollection().apply {
            addSingleton<Greeting> { HelloGreeting() }
        }
        val provider = createProvider {
            addAll(module)
        }

        // Mutate module after provider was built.
        module.replace(ServiceDescriptor.singleton(typeOf<Greeting>()) { HiGreeting() })
        assertTrue(provider.get<Greeting>() is HelloGreeting)
        provider.close()
    }

    @Test
    fun eventListenerObservesCreationCacheHitsScopesAndClose() {
        val events = mutableListOf<String>()
        val listener = object : ServiceEventListener() {
            override fun createStart(descriptor: ServiceDescriptor) {
                val _ = events.add("createStart:${descriptor.lifetime}:${descriptor.key ?: "default"}")
            }

            override fun createEnd(descriptor: ServiceDescriptor, instance: Any) {
                val _ = events.add("createEnd:${descriptor.lifetime}:${descriptor.key ?: "default"}")
            }

            override fun createFailed(descriptor: ServiceDescriptor, error: Throwable) {
                val _ = events.add("createFailed:${descriptor.key ?: "default"}:${error.message}")
            }

            override fun cacheHit(descriptor: ServiceDescriptor) {
                val _ = events.add("cacheHit:${descriptor.lifetime}:${descriptor.key ?: "default"}")
            }

            override fun scopeCreated(scope: ServiceScope) {
                val _ = events.add("scopeCreated")
            }

            override fun scopeClosed(scope: ServiceScope) {
                val _ = events.add("scopeClosed")
            }

            override fun providerClosed() {
                val _ = events.add("providerClosed")
            }
        }

        val provider = createProvider(validateScopes = true, eventListener = listener) {
            addSingleton<Counter>(key = "s") { Counter(1) }
            addScoped<ScopedDep>(key = "sc") { ScopedDep(2) }
            addTransient<String>(key = "boom") { error("broken") }
        }

        val _ = provider.get<Counter>(key = "s")
        val _ = provider.get<Counter>(key = "s")

        provider.createScope().use { scope ->
            val _ = scope.serviceProvider.get<ScopedDep>(key = "sc")
            val _ = scope.serviceProvider.get<ScopedDep>(key = "sc")
            val _ = assertFailsWith<IllegalStateException> {
                val _ = scope.serviceProvider.get<String>(key = "boom")
            }
        }
        provider.close()

        assertEquals(
            listOf(
                "createStart:SINGLETON:s",
                "createEnd:SINGLETON:s",
                "cacheHit:SINGLETON:s",
                "scopeCreated",
                "createStart:SCOPED:sc",
                "createEnd:SCOPED:sc",
                "cacheHit:SCOPED:sc",
                "createStart:TRANSIENT:boom",
                "createFailed:boom:broken",
                "scopeClosed",
                "providerClosed",
            ),
            events,
        )
    }

    @Test
    fun validateOnBuildDoesNotEmitScopeLifecycleEventsForInternalValidationScope() {
        val events = mutableListOf<String>()
        val listener = object : ServiceEventListener() {
            override fun createStart(descriptor: ServiceDescriptor) {
                val _ = events.add("createStart:${descriptor.lifetime}")
            }

            override fun scopeCreated(scope: ServiceScope) {
                val _ = events.add("scopeCreated")
            }

            override fun scopeClosed(scope: ServiceScope) {
                val _ = events.add("scopeClosed")
            }
        }

        val provider = createProvider(
            validateScopes = true,
            validateOnBuild = true,
            eventListener = listener,
        ) {
            addSingleton<Counter> { Counter(1) }
            addScoped<ScopedDep> { ScopedDep(2) }
        }

        assertEquals(listOf("createStart:SINGLETON", "createStart:SCOPED"), events)
        provider.close()
    }

    @Test
    fun eventListenerEmitsNestedCreateStartEndInStackOrder() {
        val events = mutableListOf<String>()
        val listener = object : ServiceEventListener() {
            override fun createStart(descriptor: ServiceDescriptor) {
                val _ = events.add("start:${descriptor.type.classifier}")
            }

            override fun createEnd(descriptor: ServiceDescriptor, instance: Any) {
                val _ = events.add("end:${descriptor.type.classifier}")
            }
        }

        val provider = createProvider(eventListener = listener) {
            addSingleton<Greeting> { HelloGreeting() }
            addSingleton<NeedsMissing> { create(::NeedsMissing) }
        }

        val _ = provider.get<NeedsMissing>()
        provider.close()

        assertEquals(
            listOf(
                "start:${NeedsMissing::class}",
                "start:${Greeting::class}",
                "end:${Greeting::class}",
                "end:${NeedsMissing::class}",
            ),
            events,
        )
    }

    @Test
    fun eventListenerEmitsCloseOnceEvenOnRepeatedCloseOrDisposableFailure() {
        var scopeClosedCount = 0
        var providerClosedCount = 0
        val listener = object : ServiceEventListener() {
            override fun scopeClosed(scope: ServiceScope) {
                scopeClosedCount++
            }

            override fun providerClosed() {
                providerClosedCount++
            }
        }

        val provider = createProvider(eventListener = listener) {
            addSingleton<AutoCloseable>(key = "root") {
                AutoCloseable { throw IllegalStateException("root close boom") }
            }
            addScoped<AutoCloseable>(key = "scoped") {
                AutoCloseable { throw IllegalStateException("scope close boom") }
            }
        }

        val _ = provider.get<AutoCloseable>(key = "root")
        val scope = provider.createScope()
        val _ = scope.serviceProvider.get<AutoCloseable>(key = "scoped")

        val _ = assertFailsWith<IllegalStateException> { scope.close() }
        scope.close() // second close is a no-op
        assertEquals(1, scopeClosedCount)

        val _ = assertFailsWith<IllegalStateException> { provider.close() }
        provider.close() // second close is a no-op
        assertEquals(1, providerClosedCount)
    }

    @Test
    fun eventListenerObservesValidationFailureAndProviderClose() {
        val events = mutableListOf<String>()
        val listener = object : ServiceEventListener() {
            override fun createFailed(descriptor: ServiceDescriptor, error: Throwable) {
                val _ = events.add("createFailed:${descriptor.key ?: "default"}")
            }

            override fun providerClosed() {
                val _ = events.add("providerClosed")
            }
        }

        val _ = assertFailsWith<ServiceValidationException> {
            val _ = createProvider(validateOnBuild = true, eventListener = listener) {
                addSingleton<NeedsMissing>(key = "broken") { NeedsMissing(get()) }
            }
        }

        assertEquals(listOf("createFailed:broken", "providerClosed"), events)
    }

    @Test
    fun containsChecksRegistrationWithoutRunningFactory() {
        var created = 0
        val provider = createProvider(validateScopes = true) {
            addSingleton<Counter> {
                created++
                Counter(1)
            }
            addScoped<ScopedDep>(key = "k") {
                created++
                ScopedDep(2)
            }
            addSingleton<Repository<String>> {
                created++
                StringRepository()
            }
        }

        assertTrue(provider.contains<Counter>())
        assertTrue(provider.contains<ScopedDep>(key = "k"))
        assertTrue(provider.contains<Repository<String>>())
        assertTrue(provider.contains<ServiceProvider>())
        assertTrue(provider.contains<ServiceScopeFactory>())

        assertTrue(!provider.contains<Greeting>())
        assertTrue(!provider.contains<ScopedDep>())
        assertTrue(!provider.contains<ScopedDep>(key = "other"))
        assertTrue(!provider.contains<Repository<Int>>())
        assertTrue(!provider.contains<ServiceProvider>(key = "x"))
        assertTrue(!provider.contains<ServiceScopeFactory>(key = "x"))
        assertEquals(0, created)

        provider.createScope().use { scope ->
            assertTrue(scope.serviceProvider.contains<ScopedDep>(key = "k"))
            assertTrue(scope.serviceProvider.contains<ServiceScopeFactory>())
            assertTrue(!scope.serviceProvider.contains<Greeting>())
        }
        assertEquals(0, created)

        provider.close()
        val _ = assertFailsWith<IllegalStateException> {
            val _ = provider.contains<Counter>()
        }
    }

    @Test
    fun serviceScopeFactoryResolvesAndCreatesIsolatedScopes() {
        var nextId = 0
        val provider = createProvider(validateScopes = true, validateOnBuild = true) {
            addScoped { ScopedDep(++nextId) }
        }
        nextId = 0 // reset after validateOnBuild's temporary validation scope

        val factory = provider.get<ServiceScopeFactory>()
        assertSame(provider, factory)

        val id1 = factory.createScope().use { it.serviceProvider.get<ScopedDep>().id }
        val id2 = factory.createScope().use { it.serviceProvider.get<ScopedDep>().id }
        assertEquals(1, id1)
        assertEquals(2, id2)

        provider.createScope().use { scope ->
            val scopedFactory = scope.serviceProvider.get<ServiceScopeFactory>()
            val id3 = scopedFactory.createScope().use { it.serviceProvider.get<ScopedDep>().id }
            assertEquals(3, id3)
        }
        provider.close()
    }

    @Test
    fun serviceProviderFromServiceCollectionSnapshotsDescriptors() {
        val services = ServiceCollection()
            .addSingleton<Greeting> { HelloGreeting() }
            .addSingleton<Counter> { Counter(42) }

        assertEquals(2, services.size)

        val provider = ServiceProvider(services, validateScopes = true, validateOnBuild = true)

        // Mutating the collection after building must not affect the provider.
        services.clear()
        assertEquals(0, services.size)
        assertTrue(provider.get<Greeting>() is HelloGreeting)
        assertEquals(42, provider.get<Counter>().id)
        provider.close()
    }
}

private fun createProvider(
    validateScopes: Boolean = false,
    validateOnBuild: Boolean = false,
    eventListener: ServiceEventListener = ServiceEventListener.NONE,
    configure: ServiceCollection.() -> Unit,
): ServiceProvider = ServiceProvider(
    services = ServiceCollection().apply(configure),
    validateScopes = validateScopes,
    validateOnBuild = validateOnBuild,
    eventListener = eventListener,
)
