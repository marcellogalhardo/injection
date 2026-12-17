package dev.marcellogalhardo.injection.core

/**
 * Isolated lifetime scope created by [ServiceProvider.createScope].
 *
 * Scoped services resolve once per [ServiceScope] and share that instance across resolutions
 * within the same scope. Calling [close] disposes every [AutoCloseable] scoped and transient
 * instance created inside this scope in reverse creation order (LIFO).
 *
 * Container resolution inside a scope is thread-safe, but avoid sharing mutable non-thread-safe
 * scoped instances across concurrent threads.
 */
public interface ServiceScope : AutoCloseable {
    /** Provider bound to this scope for resolving scoped, transient, and singleton services. */
    public val serviceProvider: ServiceProvider
}
