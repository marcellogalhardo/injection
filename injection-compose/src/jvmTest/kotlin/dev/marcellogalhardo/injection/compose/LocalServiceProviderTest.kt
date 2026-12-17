package dev.marcellogalhardo.injection.compose

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
    fun serviceScopeProviderScopesAndDisposesOnLeave() = runCompositionTest {
        val root = ServiceProvider(
            services = ServiceCollection()
                .addSingleton { Clock() }
                .addScoped { Session() },
            validateScopes = true,
        )
        try {
            var showScope by mutableStateOf(true)
            var firstSession: Session? = null
            var secondSession: Session? = null

            setContent {
                CompositionLocalProvider(LocalServiceProvider provides root) {
                    if (showScope) {
                        ServiceScopeProvider {
                            firstSession = LocalServiceProvider.current.get<Session>()
                            secondSession = LocalServiceProvider.current.get<Session>()
                        }
                    }
                }
            }

            val initialSession = firstSession!!
            assertSame(initialSession, secondSession)
            assertFalse(initialSession.closed)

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
}
