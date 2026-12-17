# Injection

A minimal Kotlin Multiplatform implementation of [Microsoft.Extensions.DependencyInjection](https://learn.microsoft.com/en-us/dotnet/core/extensions/dependency-injection): zero-reflection, zero-codegen dependency injection that runs on any Kotlin target.

## Modules

- `injection-core`: `ServiceCollection`, `ServiceProvider`, `ServiceScope`, `ServiceScopeFactory`, `ServiceDescriptor`, `ServiceLifetime`, `ServiceEventListener`, `create`.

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

## License

MIT License. See [LICENSE](LICENSE).
