package dev.marcellogalhardo.injection.core

/**
 * Controls how long a resolved service instance lives inside a [ServiceProvider].
 *
 * Container resolution is thread-safe for every lifetime, but resolved instances are not
 * automatically thread-safe:
 * - [SINGLETON] implementations must be thread-safe because all threads share one instance.
 * - [SCOPED] and [TRANSIENT] instances are not safe to share across concurrent threads unless
 *   their own implementation synchronizes access.
 */
public enum class ServiceLifetime {
    /**
     * One shared instance per root [ServiceProvider].
     * Created at most once on first resolution; must be thread-safe.
     * Disposed in LIFO order when root [ServiceProvider.close] runs.
     */
    SINGLETON,

    /**
     * One shared instance per [ServiceScope].
     * Created at most once per scope and disposed in LIFO order when [ServiceScope.close] runs.
     * With `validateScopes = true`, resolving a scoped service from root or
     * inside a [SINGLETON] throws [IllegalStateException].
     */
    SCOPED,

    /**
     * New instance created on every resolution call.
     * If it implements [AutoCloseable], the active [ServiceScope] (or root provider if resolved
     * from root) tracks and closes it in LIFO order.
     */
    TRANSIENT,
}
