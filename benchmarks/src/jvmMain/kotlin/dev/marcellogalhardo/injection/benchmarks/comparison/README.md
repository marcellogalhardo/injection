# JVM Reference Benchmarks

Internal JVM JMH benchmarks for exploring design trade-offs and identifying optimization opportunities in `injection`, using [Koin](https://github.com/InsertKoinIO/koin) (`4.0.4`) and [Kodein-DI](https://github.com/kosi-libs/Kodein) (`7.25.0`) as reference baselines.

Each library optimizes for different goals (for example, Koin provides rich framework integrations and runtime module loading, and Kodein-DI provides flexible `TypeToken` and variance matching). These numbers are strictly exploratory to evaluate choices like `KType` vs `KClass` keys and catch internal bottlenecks in `injection` (such as the O(depth^2) cycle scan that led to `ResolutionStack`).

Measured on Apple Silicon, JDK 25 (`avgt`, lower is faster). Excluded from the default `:benchmarks:jvmBenchmark` task; run explicitly with:

```bash
./gradlew :benchmarks:jvmTypeKeyBenchmark
./gradlew :benchmarks:jvmKoinBenchmark
./gradlew :benchmarks:jvmKodeinBenchmark
```

## Type Keys: `KType` vs `KClass`

`injection` keys registrations by `KType` (`typeOf<T>()`) rather than `KClass<*>` so generic types like `Repository<String>` and `Repository<Int>` stay distinct without manual qualifiers.

Full `ServiceProvider` comparison (`injection` with standard `KType` vs temporarily patched to `KClass<*>`, `jvmFastBenchmark`):

| Benchmark | `KType` | `KClass` |
|---|---:|---:|
| `singletonGet` | 19.5 ns | 11.2 ns |
| `keyedSingletonGet` | 16.5 ns | 12.6 ns |
| `scopedGet` | 21.7 ns | 13.0 ns |
| `transientGet` | 57.1 ns | 33.5 ns |
| `createConstructorRef` (2 deps) | 90.3 ns | 52.3 ns |
| `getAll` (3 plugins) | 46.1 ns | 25.8 ns |
| `createScopeAndResolve` | 90.3 ns | 70.2 ns |
| `buildProviderValidated` | 636 ns | 581 ns |
| `singletonLookup` (10k services) | 18.5 ns | 14.6 ns |
| `buildProvider` (10k services) | 192 us | 172 us |
| `getAll` (10k services) | 77.6 us | 78.6 us |
| `transientChainResolve` (depth 200) | 8.99 us | 7.27 us |
| `validateOnBuildChain` (depth 200) | 1.08 ms | 772 us |

Isolated map lookup cost (`TypeKeyComparisonBenchmark`):

| Lookup | `KClass` map | `KType` map | `ServiceProvider.get` (`KType`) |
|---|---:|---:|---:|
| Simple (`Clock`) | 3.83 ns | 10.8 ns | 18.6 ns |
| Keyed simple (`Clock`, `"utc"`) | 5.86 ns | 12.2 ns | 16.0 ns |
| Generic (`Repo<String>`) | 5.98 ns (manual key) | 22.5 ns | 29.4 ns |
| Nested generic (`Map<String, List<Int>>`) | erased | 66.8 ns | 92.6 ns |

| Aspect | `KClass<*>` (Koin) | `TypeToken<T>` (Kodein-DI) | `KType` / `typeOf<T>()` (`injection`) |
|---|---|---|---|
| **Generic arguments** | Erased (`Repo<String>` and `Repo<Int>` collide without qualifiers) | Preserved | Preserved (`Repo<String>` and `Repo<Int>` are distinct keys) |
| **Key creation cost** | Constant `KClass` reference | Allocates/matches `TypeToken` | Allocates `TypeReference` (often scalar-replaced by JVM JIT) |
| **R8 / KMP compatibility** | Safe across all targets | Safe across all targets | Safe across all targets (compiles to plain `Class` literals) |
| **Trade-off** | Lowest raw key cost, requires manual qualifiers for generics | Rich generic/variance matching, heavier lookup tree | O(1) map lookup with full generic keys (+4–9 ns over `KClass` for simple types) |

## Primitives

| Operation | `injection` | Kodein-DI 7.25.0 | Koin 4.0.4 |
|---|---:|---:|---:|
| `singletonGet` | 18.5 ns | 45.2 ns | 69.5 ns |
| `keyedSingletonGet` | 16.0 ns | 43.4 ns | 72.6 ns |
| `scopedGet` | 20.4 ns | 49.9 ns | 89.6 ns |
| `transientGet` | 47.8–54.0 ns | 108 ns | 318 ns |
| `create` / `new` / `factoryOf` (2 deps) | 64.7–75.3 ns | 156 ns | 443 ns |
| `createScopeAndResolve` | 78.7–88.8 ns | 166 ns | 519 ns |
| `build100` | 1.71–1.84 us | 13.7 us | 11.3 us |

## Scaling (1 to 10,000 services)

| Operation | Library | 1 | 10 | 100 | 1,000 | 10,000 |
|---|---|---:|---:|---:|---:|---:|
| `singletonLookup` | `injection` | 16.2–16.7 ns | 15.8–16.6 ns | 15.9–16.6 ns | 18.1–19.2 ns | 16.9–21.0 ns |
| `singletonLookup` | Kodein-DI 7.25.0 | 49.0 ns | 43.4 ns | 54.4 ns | 54.2 ns | 55.5 ns |
| `singletonLookup` | Koin 4.0.4 | 71.9 ns | 75.1 ns | 73.3 ns | 81.1 ns | 85.0 ns |
| `buildProvider` | `injection` | 23.9–26.7 ns | 158–168 ns | 1.73–1.89 us | 19.2–20.4 us | 189–202 us |
| `buildProvider` | Kodein-DI 7.25.0 | 236 ns | 1.24 us | 13.7 us | 126 us | 1.24 ms |
| `buildProvider` | Koin 4.0.4 | 260 ns | 1.05 us | 13.5 us | 114 us | 1.30 ms |
| `getAll` | `injection` | 23.4–28.2 ns | 70.6–72.4 ns | 564–580 ns | 5.93–6.25 us | 101 us |
| `getAll` | Kodein-DI 7.25.0 | 163 ns | 405 ns | 3.31 us | 47.3 us | 507 us |
| `getAll` | Koin 4.0.4 | 85.7 ns | 356 ns | 3.33 us | 37.1 us | 555 us |

## Graph Depth (1 to 200 transient chain)

| Operation | Library | 1 | 10 | 50 | 200 |
|---|---|---:|---:|---:|---:|
| `transientChainResolve` | `injection` | 53.9–55.0 ns | 475–489 ns | 2.00–2.35 us | 8.77–8.86 us |
| `transientChainResolve` | Kodein-DI 7.25.0 | 67.7 ns | 786 ns | 10.8 us | 138 us |
| `transientChainResolve` | Koin 4.0.4 | 326 ns | 1.69 us | 9.27 us | 36.1 us |
