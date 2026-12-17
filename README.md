# Injection

A Kotlin Multiplatform implementation of [Microsoft.Extensions.DependencyInjection](https://learn.microsoft.com/en-us/dotnet/core/extensions/dependency-injection): zero-reflection, zero-codegen DI container that runs on any Kotlin target.

## Modules

- `injection-core`: `ServiceCollection`, `ServiceProvider`, `ServiceScope`, `ServiceScopeFactory`, `ServiceDescriptor`, `ServiceLifetime`, `ServiceEventListener`, `create`.
- `injection-compose`: Optional Compose Multiplatform bindings providing `LocalServiceProvider` and `ServiceScopeProvider`.

All Android artifacts ship with bundled ART Baseline Profiles.

## Targets

- Android (`minSdk = 21`)
- JVM (JDK 11)
- iOS (`iosArm64`, `iosSimulatorArm64`)
- macOS (`macosArm64`)
- Web (`js`, `wasmJs`)

## Installation

```kotlin
dependencies {
    // Core Kotlin Multiplatform support
    implementation("dev.marcellogalhardo.injection:injection-core:{Tag}")

    // Compose Multiplatform bindings
    implementation("dev.marcellogalhardo.injection:injection-compose:{Tag}")
}
```

(Replace `{Tag}` with the [latest release version](https://github.com/marcellogalhardo/injection/releases))

## Quick Start

```kotlin
import dev.marcellogalhardo.injection.core.ServiceCollection
import dev.marcellogalhardo.injection.core.ServiceProvider
import dev.marcellogalhardo.injection.core.addScoped
import dev.marcellogalhardo.injection.core.addSingleton
import dev.marcellogalhardo.injection.core.addTransient
import dev.marcellogalhardo.injection.core.get

val services = ServiceCollection()
    .addSingleton<Clock> { SystemClock() }
    .addScoped<Session> { Session(get()) }
    .addTransient<Handler> { Handler(get(), get()) }

val provider = ServiceProvider(
    services = services,
    validateScopes = true,
    validateOnBuild = true,
)

val clock = provider.get<Clock>()

provider.createScope().use { scope ->
    val handler = scope.serviceProvider.get<Handler>()
    handler.run()
}

provider.close()
```

### Constructor References & Keyed Services

```kotlin
val services = ServiceCollection()
    .addSingleton<Clock>(key = "utc") { create(::UtcClock) }
    .addSingleton<Repository<String>> { create(::StringRepository) }
    .addSingleton<Service> { Service(get(key = "utc"), get()) }
```

### Compose Multiplatform

```kotlin
import androidx.compose.runtime.CompositionLocalProvider
import dev.marcellogalhardo.injection.compose.LocalServiceProvider
import dev.marcellogalhardo.injection.compose.ServiceScopeProvider
import dev.marcellogalhardo.injection.core.get

@Composable
fun App(provider: ServiceProvider) {
    CompositionLocalProvider(LocalServiceProvider provides provider) {
        val clock = LocalServiceProvider.current.get<Clock>()

        // Scoped services live for this subtree and close automatically on leave:
        ServiceScopeProvider {
            val session = LocalServiceProvider.current.get<Session>()
            Screen(clock, session)
        }
    }
}
```

### Lifecycle & Resolution Events

```kotlin
val listener = object : ServiceEventListener() {
    override fun createStart(descriptor: ServiceDescriptor) {
        println("Creating ${descriptor.serviceType}")
    }

    override fun createFailed(descriptor: ServiceDescriptor, error: Throwable) {
        println("Failed ${descriptor.serviceType}: ${error.message}")
    }
}

val provider = ServiceProvider(
    services = services,
    eventListener = listener,
)
```

## Design Highlights

- **Minimal surface**: same core primitives as `Microsoft.Extensions.DependencyInjection` (`ServiceCollection`, `ServiceProvider`, `ServiceScope`) with zero reflection, zero codegen, and explicit Kotlin factories (`create(::MyService)`).
- **Three lifetimes**: `SINGLETON`, `SCOPED`, and `TRANSIENT` with automatic LIFO `AutoCloseable` disposal.
- **Scope & build validation**: `validateScopes` catches captive scoped dependencies; `validateOnBuild` surfaces broken registrations up front.
- **Keyed & generic services**: `KType` keys keep `Repository<String>` and `Repository<Int>` distinct; optional `key` separates named bindings.
- **Lifecycle events**: optional `ServiceEventListener` observes service creation, cache hits, scopes, and disposal for logging or tracing.
- **Thread-safe**: concurrent singleton and scoped resolution synchronized via `kotlinx-atomicfu`.

## Benchmarks

JVM JMH microbenchmarks (Apple Silicon, JDK 25, `./gradlew :benchmarks:jvmBenchmark`):

| Benchmark | Description | Time |
|---|---|---|
| `singletonGet` | Steady-state cached singleton lookup | ~18.9 ns/op |
| `keyedSingletonGet` | Steady-state keyed singleton lookup | ~16.6 ns/op |
| `scopedGet` | Steady-state cached scoped lookup | ~22.2 ns/op |
| `transientGet` | New transient instance with scoped dependency | ~46.2 ns/op |
| `createScopeAndResolve` | Create scope, resolve scoped service, and close | ~76.3 ns/op |

## License

MIT License. See [LICENSE](LICENSE).
