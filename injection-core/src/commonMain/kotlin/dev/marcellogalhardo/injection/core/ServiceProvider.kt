package dev.marcellogalhardo.injection.core

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlin.reflect.KType
import kotlin.reflect.typeOf

/**
 * Thread-safe, immutable service container created via [ServiceProvider].
 *
 * - Resolution (`get`, `getOrNull`, `getAll`, `contains`, `createScope`) is safe
 *   to call concurrently from multiple threads.
 * - Singleton and scoped factories run at most once per container/scope.
 * - Container guarantees thread-safe resolution, NOT thread-safe service implementations:
 *   singletons must handle their own concurrency.
 * - Resolving [ServiceProvider] or [ServiceScopeFactory] returns the current provider/factory.
 * - Calling [close] disposes all resolved [AutoCloseable] singletons and root transients
 *   in reverse creation order (LIFO).
 */
public interface ServiceProvider : ServiceScopeFactory, AutoCloseable {
    /** Returns last-registered service for [type] and optional [key], or throws if missing. */
    public fun get(type: KType, key: Any? = null): Any

    /** Returns last-registered service for [type] and optional [key], or null if missing. */
    public fun getOrNull(type: KType, key: Any? = null): Any?

    /** Returns all registered services for [type] and optional [key] in registration order. */
    public fun getAll(type: KType, key: Any? = null): List<Any>

    /** Returns true if a service is registered for [type] and optional [key], without creating it. */
    public fun contains(type: KType, key: Any? = null): Boolean
}

/**
 * Builds an immutable, thread-safe [ServiceProvider] from an existing [ServiceCollection].
 *
 * Snapshots [services] at creation time so later mutations to [services] do not affect this provider.
 *
 * @param validateScopes throws [IllegalStateException] if a [ServiceLifetime.SCOPED] service is
 *   resolved from the root provider or captured by a [ServiceLifetime.SINGLETON].
 * @param validateOnBuild validates every registered descriptor inside a temporary validation scope
 *   and throws [ServiceValidationException] with all collected failures. Because factories are
 *   Kotlin lambdas, each factory runs once during validation; temporary scoped and transient
 *   instances close before this function returns.
 */
public fun ServiceProvider(
    services: ServiceCollection,
    validateScopes: Boolean = false,
    validateOnBuild: Boolean = false,
    eventListener: ServiceEventListener = ServiceEventListener.None,
): ServiceProvider = DefaultServiceProvider(
    descriptors = services.toList(),
    validateScopes = validateScopes,
    validateOnBuild = validateOnBuild,
    eventListener = eventListener,
)

/**
 * Thrown by [ServiceProvider] when `validateOnBuild = true` finds one or more broken
 * service registrations.
 *
 * @property errors every validation failure collected across all registered descriptors.
 */
public class ServiceValidationException(
    public val errors: List<Throwable>,
) : IllegalStateException(
    buildString {
        append("Service provider validation failed with ${errors.size} error(s):")
        errors.forEachIndexed { idx, error ->
            append("\n  ${idx + 1}. ${error.message ?: error::class.simpleName}")
        }
    },
    errors.firstOrNull(),
)

/** Returns last-registered service of type [T] (and optional [key]), or throws if missing. */
@Suppress("UNCHECKED_CAST")
public inline fun <reified T : Any> ServiceProvider.get(key: Any? = null): T =
    get(typeOf<T>(), key) as T

/** Returns last-registered service of type [T] (and optional [key]), or null if missing. */
@Suppress("UNCHECKED_CAST")
public inline fun <reified T : Any> ServiceProvider.getOrNull(key: Any? = null): T? =
    getOrNull(typeOf<T>(), key) as T?

/** Returns all registered services of type [T] (and optional [key]) in registration order. */
@Suppress("UNCHECKED_CAST")
public inline fun <reified T : Any> ServiceProvider.getAll(key: Any? = null): List<T> =
    getAll(typeOf<T>(), key) as List<T>

/** Returns true if a service of type [T] (and optional [key]) is registered, without creating it. */
public inline fun <reified T : Any> ServiceProvider.contains(key: Any? = null): Boolean =
    contains(typeOf<T>(), key)

private val ServiceProviderType: KType = typeOf<ServiceProvider>()
private val ServiceScopeFactoryType: KType = typeOf<ServiceScopeFactory>()

private data class ResolutionFrame(
    val serviceKey: ServiceKey,
    val lifetime: ServiceLifetime,
)

/**
 * Root container holding immutable [ServiceDescriptor] table, singleton cache, and root disposables.
 */
internal class DefaultServiceProvider(
    descriptors: List<ServiceDescriptor>,
    private val validateScopes: Boolean,
    validateOnBuild: Boolean,
    private val eventListener: ServiceEventListener,
) : ServiceProvider {

    private val descriptorsByKey: Map<ServiceKey, List<ServiceDescriptor>> =
        descriptors.groupBy { it.serviceKey }
    private val allDescriptors: List<ServiceDescriptor> = descriptors.toList()

    private val rootLock = SynchronizedObject()
    private val singletonCache = IdentityDescriptorCache()
    private val rootDisposables = mutableListOf<AutoCloseable>()
    private var closed = false

    // Per-thread stack tracks active resolutions for cycle detection and captive-dependency checks.
    private val resolutionStack = threadLocalValue(::ResolutionStack)

    init {
        if (validateOnBuild) {
            validateAll()
        }
    }

    override fun get(type: KType, key: Any?): Any {
        return getOrNull(type, key)
            ?: throw IllegalStateException("No service registered for ${ServiceKey(type, key)}.")
    }

    override fun getOrNull(type: KType, key: Any?): Any? {
        ensureOpen()
        if (isSelfService(type, key)) return this
        val descriptor = descriptorsByKey[ServiceKey(type, key)]?.lastOrNull() ?: return null
        return resolveDescriptor(descriptor, scope = null)
    }

    override fun getAll(type: KType, key: Any?): List<Any> {
        ensureOpen()
        if (isSelfService(type, key)) return listOf(this)
        val list = descriptorsByKey[ServiceKey(type, key)].orEmpty()
        return list.map { resolveDescriptor(it, scope = null) }
    }

    override fun contains(type: KType, key: Any?): Boolean {
        ensureOpen()
        return isSelfService(type, key) || descriptorsByKey.containsKey(ServiceKey(type, key))
    }

    override fun createScope(): ServiceScope {
        ensureOpen()
        return DefaultServiceScope(this, eventListener, notifyLifecycle = true).also {
            eventListener.scopeCreated(it)
        }
    }

    override fun close() {
        val toClose = synchronized(rootLock) {
            if (closed) return
            closed = true
            val snapshot = rootDisposables.asReversed().toList()
            rootDisposables.clear()
            singletonCache.clear()
            snapshot
        }
        try {
            closeAll(toClose)
        } finally {
            eventListener.providerClosed()
        }
    }

    internal fun getInScope(
        scope: DefaultServiceScope,
        type: KType,
        key: Any?,
    ): Any {
        return getOrNullInScope(scope, type, key)
            ?: throw IllegalStateException("No service registered for ${ServiceKey(type, key)}.")
    }

    internal fun getOrNullInScope(
        scope: DefaultServiceScope,
        type: KType,
        key: Any?,
    ): Any? {
        ensureOpen()
        scope.ensureOpen()
        if (isSelfService(type, key)) return scope.serviceProvider
        val descriptor = descriptorsByKey[ServiceKey(type, key)]?.lastOrNull() ?: return null
        return resolveDescriptor(descriptor, scope = scope)
    }

    internal fun getAllInScope(
        scope: DefaultServiceScope,
        type: KType,
        key: Any?,
    ): List<Any> {
        ensureOpen()
        scope.ensureOpen()
        if (isSelfService(type, key)) return listOf(scope.serviceProvider)
        val list = descriptorsByKey[ServiceKey(type, key)].orEmpty()
        return list.map { resolveDescriptor(it, scope = scope) }
    }

    internal fun containsInScope(
        scope: DefaultServiceScope,
        type: KType,
        key: Any?,
    ): Boolean {
        ensureOpen()
        scope.ensureOpen()
        return isSelfService(type, key) || descriptorsByKey.containsKey(ServiceKey(type, key))
    }

    private fun isSelfService(type: KType, key: Any?): Boolean =
        key == null && (type == ServiceProviderType || type == ServiceScopeFactoryType)

    private fun resolveDescriptor(
        descriptor: ServiceDescriptor,
        scope: DefaultServiceScope?,
    ): Any {
        val stack = resolutionStack.get()

        if (validateScopes && descriptor.lifetime == ServiceLifetime.SCOPED) {
            val enclosingSingleton = stack.lastSingletonOrNull()
            if (enclosingSingleton != null) {
                throw IllegalStateException(
                    "Cannot consume scoped service ${descriptor.serviceKey} from singleton ${enclosingSingleton.serviceKey}.",
                )
            }
            if (scope == null) {
                throw IllegalStateException(
                    "Cannot resolve scoped service ${descriptor.serviceKey} from root ServiceProvider.",
                )
            }
        }

        return when (descriptor.lifetime) {
            ServiceLifetime.SINGLETON -> resolveSingleton(descriptor, stack)
            ServiceLifetime.SCOPED -> resolveScoped(descriptor, scope, stack)
            ServiceLifetime.TRANSIENT -> createInstance(descriptor, scope, stack, trackDisposable = true)
        }
    }

    private fun resolveSingleton(
        descriptor: ServiceDescriptor,
        stack: ResolutionStack,
    ): Any {
        synchronized(rootLock) {
            ensureOpenLocked()
            singletonCache[descriptor]?.let {
                eventListener.cacheHit(descriptor)
                return it
            }
            // Singletons always resolve dependencies against root so they cannot silently capture a scope.
            val created = createInstance(descriptor, scope = null, stack = stack, trackDisposable = true)
            singletonCache[descriptor] = created
            return created
        }
    }

    private fun resolveScoped(
        descriptor: ServiceDescriptor,
        scope: DefaultServiceScope?,
        stack: ResolutionStack,
    ): Any {
        // When validateScopes is false, resolving scoped from root falls back to root singleton cache.
        if (scope == null) {
            return resolveSingleton(descriptor, stack)
        }
        return scope.getOrCreate(
            descriptor = descriptor,
            onCacheHit = { eventListener.cacheHit(descriptor) },
        ) {
            createInstance(descriptor, scope = scope, stack = stack, trackDisposable = true)
        }
    }

    private fun createInstance(
        descriptor: ServiceDescriptor,
        scope: DefaultServiceScope?,
        stack: ResolutionStack,
        trackDisposable: Boolean,
    ): Any {
        if (stack.contains(descriptor.serviceKey)) {
            throw IllegalStateException("Circular dependency detected: ${stack.formatCycle(descriptor.serviceKey)}")
        }

        val activeProvider: ServiceProvider = scope?.serviceProvider ?: this
        stack.push(ResolutionFrame(descriptor.serviceKey, descriptor.lifetime))
        eventListener.createStart(descriptor)
        val created = try {
            descriptor.factory(activeProvider)
        } catch (t: Throwable) {
            eventListener.createFailed(descriptor, t)
            throw t
        } finally {
            stack.pop()
        }
        eventListener.createEnd(descriptor, created)

        if (trackDisposable && created is AutoCloseable) {
            if (scope != null && descriptor.lifetime != ServiceLifetime.SINGLETON) {
                scope.trackDisposable(created)
            } else {
                var closeImmediately = false
                synchronized(rootLock) {
                    if (closed) {
                        closeImmediately = true
                    } else {
                        val _ = rootDisposables.add(created)
                    }
                }
                if (closeImmediately) created.close()
            }
        }
        return created
    }

    private fun validateAll() {
        val errors = mutableListOf<Throwable>()
        val validationScope = DefaultServiceScope(this, eventListener, notifyLifecycle = false)
        try {
            for (descriptor in allDescriptors) {
                try {
                    val _ = resolveDescriptor(descriptor, scope = validationScope)
                } catch (t: Throwable) {
                    val _ = errors.add(t)
                }
            }
        } finally {
            validationScope.close()
        }
        if (errors.isNotEmpty()) {
            close()
            throw ServiceValidationException(errors)
        }
    }

    private fun ensureOpen() {
        synchronized(rootLock) {
            ensureOpenLocked()
        }
    }

    private fun ensureOpenLocked() {
        check(!closed) { "Cannot access a closed ServiceProvider." }
    }
}

internal class DefaultServiceScope(
    private val root: DefaultServiceProvider,
    private val eventListener: ServiceEventListener,
    private val notifyLifecycle: Boolean,
) : ServiceScope {

    private val scopeLock = SynchronizedObject()
    private val scopedCache = IdentityDescriptorCache()
    private val disposables = mutableListOf<AutoCloseable>()
    private var closed = false

    override val serviceProvider: ServiceProvider = object : ServiceProvider {
        override fun get(type: KType, key: Any?): Any =
            root.getInScope(this@DefaultServiceScope, type, key)

        override fun getOrNull(type: KType, key: Any?): Any? =
            root.getOrNullInScope(this@DefaultServiceScope, type, key)

        override fun getAll(type: KType, key: Any?): List<Any> =
            root.getAllInScope(this@DefaultServiceScope, type, key)

        override fun contains(type: KType, key: Any?): Boolean =
            root.containsInScope(this@DefaultServiceScope, type, key)

        override fun createScope(): ServiceScope = root.createScope()

        override fun close() {
            this@DefaultServiceScope.close()
        }
    }

    internal fun getOrCreate(
        descriptor: ServiceDescriptor,
        onCacheHit: () -> Unit,
        create: () -> Any,
    ): Any {
        synchronized(scopeLock) {
            ensureOpenLocked()
            scopedCache[descriptor]?.let {
                onCacheHit()
                return it
            }
            val created = create()
            scopedCache[descriptor] = created
            return created
        }
    }

    internal fun trackDisposable(closeable: AutoCloseable) {
        var closeImmediately = false
        synchronized(scopeLock) {
            if (closed) {
                closeImmediately = true
            } else {
                val _ = disposables.add(closeable)
            }
        }
        if (closeImmediately) closeable.close()
    }

    internal fun ensureOpen() {
        synchronized(scopeLock) {
            ensureOpenLocked()
        }
    }

    private fun ensureOpenLocked() {
        check(!closed) { "Cannot access a closed ServiceScope." }
    }

    override fun close() {
        val toClose = synchronized(scopeLock) {
            if (closed) return
            closed = true
            val snapshot = disposables.asReversed().toList()
            disposables.clear()
            scopedCache.clear()
            snapshot
        }
        try {
            closeAll(toClose)
        } finally {
            if (notifyLifecycle) {
                eventListener.scopeClosed(this)
            }
        }
    }
}

// Per-thread resolution stack: linear scan under 8 frames (zero HashSet alloc), O(1) HashSet at depth >= 8.
private class ResolutionStack {
    private val frames = ArrayList<ResolutionFrame>()
    private var activeKeys: HashSet<ServiceKey>? = null

    fun contains(key: ServiceKey): Boolean {
        val set = activeKeys
        if (set != null) return set.contains(key)
        for (i in 0 until frames.size) {
            if (frames[i].serviceKey == key) return true
        }
        return false
    }

    fun lastSingletonOrNull(): ResolutionFrame? {
        for (i in frames.lastIndex downTo 0) {
            val frame = frames[i]
            if (frame.lifetime == ServiceLifetime.SINGLETON) return frame
        }
        return null
    }

    fun push(frame: ResolutionFrame) {
        val _ = frames.add(frame)
        val set = activeKeys
        if (set != null) {
            val _ = set.add(frame.serviceKey)
        } else if (frames.size >= 8) {
            val promoted = HashSet<ServiceKey>(16)
            for (i in 0 until frames.size) {
                val _ = promoted.add(frames[i].serviceKey)
            }
            activeKeys = promoted
        }
    }

    fun pop() {
        val removed = frames.removeAt(frames.lastIndex)
        activeKeys?.let { val _ = it.remove(removed.serviceKey) }
    }

    fun formatCycle(key: ServiceKey): String {
        val sb = StringBuilder()
        for (i in 0 until frames.size) {
            sb.append(frames[i].serviceKey).append(" -> ")
        }
        sb.append(key)
        return sb.toString()
    }
}

// Identity map keyed by descriptor instance (ServiceDescriptor uses reference equality).
private class IdentityDescriptorCache {
    private val map = HashMap<ServiceDescriptor, Any>()
    operator fun get(key: ServiceDescriptor): Any? = map[key]
    operator fun set(key: ServiceDescriptor, value: Any) {
        val _ = map.put(key, value)
    }
    fun clear() = map.clear()
}

private fun closeAll(items: List<AutoCloseable>) {
    var firstFailure: Throwable? = null
    for (item in items) {
        try {
            item.close()
        } catch (t: Throwable) {
            if (firstFailure == null) firstFailure = t else firstFailure.addSuppressed(t)
        }
    }
    if (firstFailure != null) throw firstFailure
}
