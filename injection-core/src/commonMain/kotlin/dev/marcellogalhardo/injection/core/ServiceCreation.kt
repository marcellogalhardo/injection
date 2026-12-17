package dev.marcellogalhardo.injection.core

/**
 * Instantiates [R] by calling [constructor] with dependencies resolved automatically from this
 * [ServiceProvider] via [get]. Zero reflection, compile-time arity checked.
 *
 * Supports constructor references (`create(::MyService)`) up to 8 parameters. For constructors
 * with default parameters (which can match multiple arities), call the constructor directly
 * inside the factory lambda.
 */
public inline fun <reified R : Any> ServiceProvider.create(
    constructor: () -> R,
): R = constructor()

public inline fun <reified R : Any, reified T1 : Any> ServiceProvider.create(
    constructor: (T1) -> R,
): R = constructor(
    get(),
)

public inline fun <reified R : Any, reified T1 : Any, reified T2 : Any> ServiceProvider.create(
    constructor: (T1, T2) -> R,
): R = constructor(
    get(),
    get(),
)

public inline fun <reified R : Any, reified T1 : Any, reified T2 : Any, reified T3 : Any> ServiceProvider.create(
    constructor: (T1, T2, T3) -> R,
): R = constructor(
    get(),
    get(),
    get(),
)

public inline fun <
    reified R : Any,
    reified T1 : Any,
    reified T2 : Any,
    reified T3 : Any,
    reified T4 : Any,
> ServiceProvider.create(
    constructor: (T1, T2, T3, T4) -> R,
): R = constructor(
    get(),
    get(),
    get(),
    get(),
)

public inline fun <
    reified R : Any,
    reified T1 : Any,
    reified T2 : Any,
    reified T3 : Any,
    reified T4 : Any,
    reified T5 : Any,
> ServiceProvider.create(
    constructor: (T1, T2, T3, T4, T5) -> R,
): R = constructor(
    get(),
    get(),
    get(),
    get(),
    get(),
)

public inline fun <
    reified R : Any,
    reified T1 : Any,
    reified T2 : Any,
    reified T3 : Any,
    reified T4 : Any,
    reified T5 : Any,
    reified T6 : Any,
> ServiceProvider.create(
    constructor: (T1, T2, T3, T4, T5, T6) -> R,
): R = constructor(
    get(),
    get(),
    get(),
    get(),
    get(),
    get(),
)

public inline fun <
    reified R : Any,
    reified T1 : Any,
    reified T2 : Any,
    reified T3 : Any,
    reified T4 : Any,
    reified T5 : Any,
    reified T6 : Any,
    reified T7 : Any,
> ServiceProvider.create(
    constructor: (T1, T2, T3, T4, T5, T6, T7) -> R,
): R = constructor(
    get(),
    get(),
    get(),
    get(),
    get(),
    get(),
    get(),
)

public inline fun <
    reified R : Any,
    reified T1 : Any,
    reified T2 : Any,
    reified T3 : Any,
    reified T4 : Any,
    reified T5 : Any,
    reified T6 : Any,
    reified T7 : Any,
    reified T8 : Any,
> ServiceProvider.create(
    constructor: (T1, T2, T3, T4, T5, T6, T7, T8) -> R,
): R = constructor(
    get(),
    get(),
    get(),
    get(),
    get(),
    get(),
    get(),
    get(),
)
