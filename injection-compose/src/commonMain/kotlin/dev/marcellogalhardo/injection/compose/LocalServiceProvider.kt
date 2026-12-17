package dev.marcellogalhardo.injection.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import dev.marcellogalhardo.injection.core.ServiceProvider

/**
 * Provides the active [ServiceProvider] to a Compose tree.
 *
 * Throws [IllegalStateException] when read without an enclosing [CompositionLocalProvider].
 */
public val LocalServiceProvider: ProvidableCompositionLocal<ServiceProvider> =
    staticCompositionLocalOf {
        error("No ServiceProvider provided in LocalServiceProvider.")
    }

/**
 * Creates a [dev.marcellogalhardo.injection.core.ServiceScope] from [parent], binds its
 * `serviceProvider` into [LocalServiceProvider] for [content], and closes the scope
 * automatically when this composable leaves the composition.
 */
@Composable
public fun ServiceScopeProvider(
    parent: ServiceProvider = LocalServiceProvider.current,
    content: @Composable () -> Unit,
) {
    val scope = remember(parent) { parent.createScope() }
    DisposableEffect(scope) {
        onDispose { scope.close() }
    }
    CompositionLocalProvider(LocalServiceProvider provides scope.serviceProvider, content = content)
}
