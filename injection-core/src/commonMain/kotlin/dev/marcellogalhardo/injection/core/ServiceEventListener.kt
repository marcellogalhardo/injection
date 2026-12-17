package dev.marcellogalhardo.injection.core

/**
 * Observe-only lifecycle and resolution callbacks for [ServiceProvider].
 *
 * Subclass this abstract class to plug in logging, tracing, or metrics without modifying
 * service implementations. New callbacks may be added with empty default bodies.
 *
 * Callbacks run synchronously on the resolving or closing thread; keep them fast and
 * non-blocking.
 */
public abstract class ServiceEventListener {
    /** Called right before a service factory runs to create an instance. */
    public open fun createStart(descriptor: ServiceDescriptor) {}

    /** Called after a service factory returns [instance]. */
    public open fun createEnd(descriptor: ServiceDescriptor, instance: Any) {}

    /** Called if a service factory throws [error]. */
    public open fun createFailed(descriptor: ServiceDescriptor, error: Throwable) {}

    /** Called when a cached `SINGLETON` or `SCOPED` instance is returned without running its factory. */
    public open fun cacheHit(descriptor: ServiceDescriptor) {}

    /** Called when [ServiceProvider.createScope] creates [scope]. */
    public open fun scopeCreated(scope: ServiceScope) {}

    /** Called when [scope] finishes closing. */
    public open fun scopeClosed(scope: ServiceScope) {}

    /** Called when the root [ServiceProvider] finishes closing. */
    public open fun providerClosed() {}

    public companion object {
        /** No-op default listener. */
        public val NONE: ServiceEventListener = object : ServiceEventListener() {}
    }
}
