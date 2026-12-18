package dev.marcellogalhardo.injection.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.remember
import androidx.compose.runtime.retain.RetainObserver
import androidx.compose.runtime.retain.retain
import androidx.compose.runtime.staticCompositionLocalOf
import dev.marcellogalhardo.injection.core.ServiceProvider
import dev.marcellogalhardo.injection.core.ServiceScope

/**
 * Provides the active [ServiceProvider] to a Compose tree.
 *
 * Throws [IllegalStateException] when read without an enclosing `CompositionLocalProvider`.
 */
public val LocalServiceProvider: ProvidableCompositionLocal<ServiceProvider> =
    staticCompositionLocalOf {
        error("No ServiceProvider provided in LocalServiceProvider.")
    }

/**
 * Creates and remembers a [ServiceScope] from [serviceProvider], closing it automatically when
 * this composable leaves the composition, when [serviceProvider] changes, or if composition is
 * abandoned.
 */
@Composable
public fun rememberServiceScope(
    serviceProvider: ServiceProvider = LocalServiceProvider.current,
): ServiceScope =
    remember(serviceProvider) { RememberedServiceScopeHolder(serviceProvider.createScope()) }.scope

/**
 * Creates and retains a [ServiceScope] from [serviceProvider] across configuration changes or
 * transient composition exits, closing it automatically when retired, when [serviceProvider]
 * changes, or if unused.
 */
@Composable
public fun retainServiceScope(
    serviceProvider: ServiceProvider = LocalServiceProvider.current,
): ServiceScope =
    retain(serviceProvider) { RetainedServiceScopeHolder(serviceProvider.createScope()) }.scope

private class RememberedServiceScopeHolder(val scope: ServiceScope) : RememberObserver {
    override fun onRemembered() = Unit
    override fun onForgotten() = scope.close()
    override fun onAbandoned() = scope.close()
}

private class RetainedServiceScopeHolder(val scope: ServiceScope) : RetainObserver {
    override fun onRetained() = Unit
    override fun onEnteredComposition() = Unit
    override fun onExitedComposition() = Unit
    override fun onRetired() = scope.close()
    override fun onUnused() = scope.close()
}
