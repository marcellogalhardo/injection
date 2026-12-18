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
 * Creates and remembers a [ServiceScope] from [parent], closing it automatically when this
 * composable leaves the composition, when [parent] changes, or if composition is abandoned.
 */
@Composable
public fun rememberServiceScope(
    parent: ServiceProvider = LocalServiceProvider.current,
): ServiceScope = remember(parent) { RememberedServiceScopeHolder(parent.createScope()) }.scope

/**
 * Creates and retains a [ServiceScope] from [parent] across configuration changes or transient
 * composition exits, closing it automatically when retired, when [parent] changes, or if unused.
 */
@Composable
public fun retainServiceScope(
    parent: ServiceProvider = LocalServiceProvider.current,
): ServiceScope = retain(parent) { RetainedServiceScopeHolder(parent.createScope()) }.scope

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
