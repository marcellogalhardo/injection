package dev.marcellogalhardo.injection.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.remember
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
): ServiceScope = remember(parent) { ServiceScopeHolder(parent.createScope()) }.scope

private class ServiceScopeHolder(val scope: ServiceScope) : RememberObserver {
    override fun onRemembered() = Unit
    override fun onForgotten() = scope.close()
    override fun onAbandoned() = scope.close()
}
