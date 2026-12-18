package dev.marcellogalhardo.injection.compose

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.retain.LocalRetainedValuesStore
import androidx.compose.runtime.retain.ManagedRetainedValuesStore
import androidx.compose.runtime.setValue
import dev.marcellogalhardo.injection.core.ServiceCollection
import dev.marcellogalhardo.injection.core.ServiceProvider
import dev.marcellogalhardo.injection.core.addScoped
import dev.marcellogalhardo.injection.core.addSingleton
import dev.marcellogalhardo.injection.core.get
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

class LocalServiceProviderTest {

    private class Clock(val label: String = "system")

    private class Session : AutoCloseable {
        var closed: Boolean = false
        override fun close() {
            closed = true
        }
    }

    @Test
    fun readingWithoutProviderThrows() {
        assertFailsWith<IllegalStateException> {
            runCompositionTest {
                setContent {
                    val _ = LocalServiceProvider.current
                }
            }
        }
    }

    @Test
    fun compositionLocalProvidesSingletonService() = runCompositionTest {
        val provider = ServiceProvider(ServiceCollection().addSingleton { Clock("utc") })
        try {
            var resolved: Clock? = null
            setContent {
                CompositionLocalProvider(LocalServiceProvider provides provider) {
                    resolved = LocalServiceProvider.current.get<Clock>()
                }
            }
            assertEquals("utc", resolved?.label)
            assertSame(provider.get<Clock>(), resolved)
        } finally {
            provider.close()
        }
    }

    @Test
    fun rememberServiceScopeScopesAndDisposesOnLeave() = runCompositionTest {
        val root = ServiceProvider(
            services = ServiceCollection()
                .addSingleton { Clock() }
                .addScoped { Session() },
            validateScopes = true,
        )
        try {
            var showScope by mutableStateOf(true)
            var tick by mutableStateOf(0)
            var firstSession: Session? = null
            var secondSession: Session? = null

            setContent {
                CompositionLocalProvider(LocalServiceProvider provides root) {
                    if (showScope) {
                        val _ = tick
                        val scope = rememberServiceScope()
                        firstSession = scope.serviceProvider.get<Session>()
                        secondSession = scope.serviceProvider.get<Session>()
                    }
                }
            }

            val initialSession = firstSession!!
            assertSame(initialSession, secondSession)
            assertFalse(initialSession.closed)

            // Recomposition reuses the same scope and scoped instance.
            tick = 1
            advanceFrame()
            assertSame(initialSession, firstSession)
            assertFalse(initialSession.closed)

            // Leaving composition closes the scope and its AutoCloseable services.
            showScope = false
            advanceFrame()
            assertTrue(initialSession.closed)

            // Re-entering creates a fresh scope and fresh Session instance.
            showScope = true
            advanceFrame()
            assertNotSame(initialSession, firstSession)
            assertSame(firstSession, secondSession)
            assertFalse(firstSession.closed)
        } finally {
            root.close()
        }
    }

    @Test
    fun retainServiceScopeSurvivesRetainedExitAndDisposesOnRetire() = runCompositionTest {
        val root = ServiceProvider(
            services = ServiceCollection()
                .addSingleton { Clock() }
                .addScoped { Session() },
            validateScopes = true,
        )
        val store = ManagedRetainedValuesStore()
        try {
            var showScope by mutableStateOf(true)
            var currentSession: Session? = null

            setContent {
                CompositionLocalProvider(
                    LocalRetainedValuesStore provides store,
                    LocalServiceProvider provides root,
                ) {
                    if (showScope) {
                        val scope = retainServiceScope()
                        currentSession = scope.serviceProvider.get<Session>()
                    }
                }
            }

            val retainedSession = currentSession!!
            assertFalse(retainedSession.closed)

            // Transient exit while retaining (e.g. config change) keeps scope alive.
            store.enableRetainingExitedValues()
            showScope = false
            advanceFrame()
            assertFalse(retainedSession.closed)

            // Re-entering composition restores the exact same scope and Session instance.
            showScope = true
            advanceFrame()
            store.disableRetainingExitedValues()
            assertSame(retainedSession, currentSession)
            assertFalse(retainedSession.closed)

            // Permanent exit retires the scope and closes AutoCloseable services.
            showScope = false
            advanceFrame()
            assertTrue(retainedSession.closed)
        } finally {
            store.dispose()
            root.close()
        }
    }
}
