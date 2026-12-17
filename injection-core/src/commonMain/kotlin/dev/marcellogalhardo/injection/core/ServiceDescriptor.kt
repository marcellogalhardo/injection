package dev.marcellogalhardo.injection.core

import kotlin.reflect.KType

/**
 * Lookup key combining a service's reified [type] ([KType]) with an optional [key]
 * for keyed services. Using [KType] keeps closed generic types distinct (e.g. `Repo<A>` vs `Repo<B>`).
 */
internal data class ServiceKey(
    val type: KType,
    val key: Any? = null,
) {
    override fun toString(): String = if (key == null) {
        type.toString()
    } else {
        "$type(key=$key)"
    }
}

/**
 * Describes a service registration: its [type], optional [key], [lifetime], and [factory].
 */
public class ServiceDescriptor private constructor(
    public val type: KType,
    public val key: Any?,
    public val lifetime: ServiceLifetime,
    internal val factory: (ServiceProvider) -> Any,
) {
    internal val serviceKey: ServiceKey = ServiceKey(type, key)

    public companion object {
        public fun <T : Any> singleton(
            type: KType,
            key: Any? = null,
            factory: (ServiceProvider) -> T,
        ): ServiceDescriptor = ServiceDescriptor(
            type = type,
            key = key,
            lifetime = ServiceLifetime.SINGLETON,
            factory = factory,
        )

        public fun <T : Any> scoped(
            type: KType,
            key: Any? = null,
            factory: (ServiceProvider) -> T,
        ): ServiceDescriptor = ServiceDescriptor(
            type = type,
            key = key,
            lifetime = ServiceLifetime.SCOPED,
            factory = factory,
        )

        public fun <T : Any> transient(
            type: KType,
            key: Any? = null,
            factory: (ServiceProvider) -> T,
        ): ServiceDescriptor = ServiceDescriptor(
            type = type,
            key = key,
            lifetime = ServiceLifetime.TRANSIENT,
            factory = factory,
        )
    }
}
