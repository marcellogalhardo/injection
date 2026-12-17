package dev.marcellogalhardo.injection.core

import kotlin.reflect.KType
import kotlin.reflect.typeOf

/**
 * Mutable list of [ServiceDescriptor]s used to configure and create a [ServiceProvider].
 *
 * - Implements [MutableList] directly so callers can inspect, reorder, or mutate descriptors.
 * - Use `add*` to append a registration (last wins on single resolution).
 * - Use `add*IfAbsent` for safe module defaults (skipped if `(type, key)` already exists).
 * - Pass an optional `key` for keyed services (`null` by default).
 *
 * [ServiceCollection] is not thread-safe; finish all registrations on one thread before calling
 * [ServiceProvider].
 */
public interface ServiceCollection : MutableList<ServiceDescriptor>

private class DefaultServiceCollection :
    ServiceCollection,
    MutableList<ServiceDescriptor> by mutableListOf()

/** Creates an empty [ServiceCollection]. */
public fun ServiceCollection(): ServiceCollection = DefaultServiceCollection()

/** Appends [descriptor] only if no registration exists yet for its type and key. */
@IgnorableReturnValue
public fun ServiceCollection.addIfAbsent(descriptor: ServiceDescriptor): ServiceCollection = apply {
    if (none { it.serviceKey == descriptor.serviceKey }) {
        val _ = add(descriptor)
    }
}

/** Removes all registrations matching [descriptor]'s type and key, then adds [descriptor]. */
@IgnorableReturnValue
public fun ServiceCollection.replace(descriptor: ServiceDescriptor): ServiceCollection = apply {
    val _ = removeAll { it.serviceKey == descriptor.serviceKey }
    val _ = add(descriptor)
}

/** Removes all registrations matching [type] and optional [key]. */
@IgnorableReturnValue
public fun ServiceCollection.removeAll(type: KType, key: Any? = null): ServiceCollection = apply {
    val target = ServiceKey(type, key)
    val _ = removeAll { it.serviceKey == target }
}

// --- Add extensions (unkeyed by default; pass key for keyed services) ---

@IgnorableReturnValue
public inline fun <reified T : Any> ServiceCollection.addSingleton(
    key: Any? = null,
    noinline factory: ServiceProvider.() -> T,
): ServiceCollection = apply {
    val _ = add(ServiceDescriptor.singleton(typeOf<T>(), key, factory))
}

@IgnorableReturnValue
public inline fun <reified T : Any> ServiceCollection.addScoped(
    key: Any? = null,
    noinline factory: ServiceProvider.() -> T,
): ServiceCollection = apply {
    val _ = add(ServiceDescriptor.scoped(typeOf<T>(), key, factory))
}

@IgnorableReturnValue
public inline fun <reified T : Any> ServiceCollection.addTransient(
    key: Any? = null,
    noinline factory: ServiceProvider.() -> T,
): ServiceCollection = apply {
    val _ = add(ServiceDescriptor.transient(typeOf<T>(), key, factory))
}

// --- AddIfAbsent extensions (safe defaults for library/module collections) ---

@IgnorableReturnValue
public inline fun <reified T : Any> ServiceCollection.addSingletonIfAbsent(
    key: Any? = null,
    noinline factory: ServiceProvider.() -> T,
): ServiceCollection = addIfAbsent(ServiceDescriptor.singleton(typeOf<T>(), key, factory))

@IgnorableReturnValue
public inline fun <reified T : Any> ServiceCollection.addScopedIfAbsent(
    key: Any? = null,
    noinline factory: ServiceProvider.() -> T,
): ServiceCollection = addIfAbsent(ServiceDescriptor.scoped(typeOf<T>(), key, factory))

@IgnorableReturnValue
public inline fun <reified T : Any> ServiceCollection.addTransientIfAbsent(
    key: Any? = null,
    noinline factory: ServiceProvider.() -> T,
): ServiceCollection = addIfAbsent(ServiceDescriptor.transient(typeOf<T>(), key, factory))
