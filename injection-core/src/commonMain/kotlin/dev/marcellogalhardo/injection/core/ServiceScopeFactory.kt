package dev.marcellogalhardo.injection.core

/**
 * Narrow factory for opening [ServiceScope]s without exposing full [ServiceProvider] lookup.
 *
 * Inject [ServiceScopeFactory] into singletons or entry points that need child scopes without
 * pulling arbitrary services from [ServiceProvider].
 */
public fun interface ServiceScopeFactory {
    /** Creates a new [ServiceScope] for resolving [ServiceLifetime.SCOPED] services. */
    public fun createScope(): ServiceScope
}
