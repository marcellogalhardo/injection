# Injection

A Kotlin Multiplatform implementation of [Microsoft.Extensions.DependencyInjection](https://learn.microsoft.com/en-us/dotnet/core/extensions/dependency-injection): zero-reflection, zero-codegen [IoC Container](https://en.wikipedia.org/wiki/Inversion_of_control) that runs on any Kotlin target.

## Modules

- `injection-core`: `ServiceCollection`, `ServiceProvider`, `ServiceScope`, `ServiceScopeFactory`, `ServiceDescriptor`, `ServiceLifetime`, `ServiceEventListener`, `create`.
- `injection-compose`: Optional Compose Multiplatform bindings providing `LocalServiceProvider`, `rememberServiceScope`, and `retainServiceScope`.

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
import dev.marcellogalhardo.injection.core.create
import dev.marcellogalhardo.injection.core.get

val services = ServiceCollection()
    .addSingleton<Clock> { create(::SystemClock) }
    .addScoped<Session> { create(::Session) }
    .addTransient<Handler> { create(::Handler) }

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
import dev.marcellogalhardo.injection.compose.rememberServiceScope
import dev.marcellogalhardo.injection.core.get

@Composable
fun App(provider: ServiceProvider) {
    CompositionLocalProvider(LocalServiceProvider provides provider) {
        val clock = LocalServiceProvider.current.get<Clock>()

        // Composition-bound scope (closes on leave), or use retainServiceScope() to survive config changes:
        val scope = rememberServiceScope()
        CompositionLocalProvider(LocalServiceProvider provides scope.serviceProvider) {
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

JVM JMH microbenchmarks (Apple Silicon, JDK 25, `./gradlew :benchmarks:jvmBenchmark`).

### Primitives ([`InjectionBenchmark`](benchmarks/src/commonMain/kotlin/dev/marcellogalhardo/injection/benchmarks/InjectionBenchmark.kt))

| Benchmark | Description | Time |
|---|---|---|
| `singletonGet` | Steady-state cached singleton lookup | ~18.7 ns/op |
| `keyedSingletonGet` | Steady-state keyed singleton lookup | ~17.2 ns/op |
| `scopedGet` | Steady-state cached scoped lookup | ~20.7 ns/op |
| `transientGet` | New transient instance with scoped dependency | ~47.0 ns/op |
| `createConstructorRef` | Zero-reflection `create(::Service)` resolution (2 deps) | ~76.8 ns/op |
| `getAll` | Multi-registration lookup (3 implementations) | ~45.3 ns/op |
| `createScopeAndResolve` | Create scope, resolve scoped `AutoCloseable`, and close | ~79.8 ns/op |
| `buildProviderValidated` | Build provider with `validateScopes` and `validateOnBuild` | ~835 ns/op |

### Scaling ([`InjectionScalingBenchmark`](benchmarks/src/commonMain/kotlin/dev/marcellogalhardo/injection/benchmarks/InjectionScalingBenchmark.kt))

| Benchmark | Description | 1 | 10 | 100 | 1,000 | 10,000 |
|---|---|---|---|---|---|---|
| `singletonLookup` | Steady-state lookup in container with N services | 16.1 ns | 17.1 ns | 16.1 ns | 26.8 ns | 17.0 ns |
| `buildProvider` | Build `ServiceProvider` from N registrations | 24.0 ns | 165 ns | 1.76 us | 19.2 us | 174 us |
| `getAll` | Resolve N multi-bound singletons for one interface | 24.6 ns | 72.5 ns | 578 ns | 6.75 us | 79.7 us |

### Graph Depth ([`InjectionDepthBenchmark`](benchmarks/src/commonMain/kotlin/dev/marcellogalhardo/injection/benchmarks/InjectionDepthBenchmark.kt))

| Benchmark | Description | 1 | 10 | 50 | 200 |
|---|---|---|---|---|---|
| `transientChainResolve` | Resolve transient chain of depth N | 53.3 ns | 482 ns | 1.99 us | 8.27 us |
| `validateOnBuildChain` | `validateOnBuild` over transient chain of depth N | 437 ns | 4.85 us | 71.3 us | 1.06 ms |

## License

MIT License. See [LICENSE](LICENSE).
