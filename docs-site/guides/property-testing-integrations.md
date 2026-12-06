---
layout: page
title: Property Testing Integrations
permalink: /guides/property-testing-integrations/
---

# Property Testing Integrations

Use the property-testing module when random-data-generator generators should feed Kotest test data.

## Kotest

`random-data-generator-kotest-extensions` comes from [random-data-generator-kotlin](https://github.com/frikit/random-data-generator-kotlin); the [Kotlin page]({{ '/kotlin/' | relative_url }}) names its version, which
the snippets below call `rdgKotlinVersion`.

```kotlin
repositories {
    mavenCentral()
}

dependencies {
    testImplementation("io.github.frikit:random-data-generator-kotest-extensions:$rdgKotlinVersion")
}
```

The module brings `kotest-property` transitively at the Kotest version it is built and tested with;
keep your other Kotest modules on that same version.

Usage:

```kotlin
import io.github.frikit.rdg.generator.GeneratorConfig
import io.github.frikit.rdg.generator.user.EmailGenerator
import io.github.frikit.rdg.kotest.rdgArb
import io.kotest.property.checkAll

val emailArb = rdgArb(GeneratorConfig.defaults()) { config ->
    EmailGenerator(config)
}

checkAll(emailArb) { email ->
    require(email.contains("@"))
}
```

`rdgArb(config) { ... }` creates a fresh generator for every Kotest random-source draw. A
failing Kotest seed therefore reproduces the same fixture sequence without sharing mutable
random-data-generator generator state between cases. There is no `Generator.toArb()` bridge, no
`rdgArb { ... }` without a configuration and no `rdgObjectArb`: one shared mutable generator could
not support host-controlled replay or parallel property tests.

For object generation:

```kotlin
import io.github.frikit.rdg.generator.GeneratorConfig
import io.github.frikit.rdg.kotest.rdgReplayObjectArb

val userArb = rdgReplayObjectArb<UserDto>(
    GeneratorConfig.builder().seed(42L).build()
)
```

The configuration's seed parents every sample seed: for the same Kotest seed, `seed(42L)`
and `seed(43L)` produce different, individually reproducible streams, and an unseeded
configuration behaves like `seed(0L)`. Kotest's seed still selects the samples, so replay needs
both the Kotest seed and the configuration (or its recipe, which records the seed).

Every other setting of the configuration reaches each sample as it is, also an `objectOverride`, an exclusion
or an `objectSubtype` mapping. A recipe cannot carry those, so such a configuration replays only when it is
built again in code, with the same Kotest seed. The seed replays what the library draws: the generator of an
override is the same object in every sample, and nothing resets it, so one that keeps state, such as a counter
or a random source of its own, gives a replay other values unless the test builds it again in the state it
started from. A configuration whose random source a seed cannot replace, a caller-owned, secure or
factory-backed one, is rejected when `rdgArb` or `rdgReplayObjectArb` creates the `Arb`.

`rdgReplayObjectArb<T>()` gives what core's `ObjectGenerator` gives for `T`, which differs from the Kotlin
DSL's `rdg<T>()` in two ways:

- A data class or another immutable Kotlin class is built by the construction adapter of
  `random-data-generator-kotlin-dsl`, which the Kotest module does not bring. Add both modules to sample such
  a class; without the DSL module a sample fails with a message that names it.
- With the default configuration a property keeps the value that its class initializes it with, so
  `var name: String = ""` stays `""` in every sample. Pass a configuration built with
  `objectOverrideDefaultInitialization(true)` to generate such properties, as the DSL does.

`T` is a class with properties to fill: the type arguments of a generic `T` do not reach object generation, so
a member whose type is a type parameter needs an override, and a `String`, a number, a collection or an enum is
sampled with `rdgArb` and a generator of the value. A sample that fails for either reason says so.

## Shrinking for bounded primitives and selections

Bounded primitives and list selections have shrinking-aware adapters:

```kotlin
import io.github.frikit.rdg.kotest.rdgIntArb
import io.github.frikit.rdg.kotest.rdgPickArb

checkAll(rdgIntArb(0, 1000)) { value ->
    require(value < 1000)
}

checkAll(rdgPickArb(listOf("basic", "premium", "enterprise"))) { plan ->
    require(plan.isNotEmpty())
}
```

- `rdgIntArb(min, max)`, `rdgLongArb(min, max)`, and `rdgDoubleArb(min, max)` generate
  random-data-generator's half-open `[min, max)` range, expose the attainable bounds (plus `-1`, `0`, and `1`
  when inside the range) as Kotest edge cases, and shrink only to in-range values. Kotest shrinks toward zero,
  so in a range that lies below zero `rdgIntArb` and `rdgLongArb` also propose the endpoint nearest zero and
  the values next to the failing one on that side: a failing `-97` from `rdgIntArb(-100, -90)` gets the
  candidates `-91` to `-96`. `rdgDoubleArb` rejects a range whose width is not finite, such as
  `rdgDoubleArb(0.0, Double.POSITIVE_INFINITY)`, when the `Arb` is created.
- `rdgPickArb(source)` picks one element, uses the first element as the edge case, and shrinks
  toward elements earlier in `source`.

Kotest's `RandomSource` owns determinism for these adapters: replaying a failing Kotest seed
reproduces the same values, and a `GeneratorConfig` seed is deliberately not consulted.

## Types that cannot be structurally shrunk

Object fixtures (`rdgReplayObjectArb`), semantic values such as emails, names, addresses, and
identifiers, and any `rdgArb` factory output have no structural shrinker: random-data-generator generates
them as opaque values, so there is no meaningful "smaller" fixture to propose. On failure these
adapters rely on Kotest seed replay instead of shrinking.

The module depends on `random-data-generator-core` transitively.

## Failure Recipes and Supported Versions

`checkAllWithRecipe(config, arb) { ... }` rethrows a failing property with the portable random-data-generator
recipe of the configuration appended below Kotest's own seed report, so a CI failure carries both
replay halves; `rdgKotestRecipe(config)` returns the same value-free recipe directly. That
recipe reads the configuration's clock when the failure is reported, and the appended header says
so; use the overload below for time-sensitive properties.

The property and the optional `PropTestConfig` are those of Kotest's `checkAll`: the property runs with
Kotest's `PropertyContext` as its receiver, so `collect` and `classify` work in it, and the call returns that
context. Pass the seed that a failure printed as `PropTestConfig(seed = …)` to replay it, through either
overload:

```kotlin
checkAllWithRecipe(GeneratorConfig.defaults(), emailArb, PropTestConfig(seed = 1234L)) { email ->
    classify(email.endsWith(".test"), "test domain", "other domain")
    require(email.contains("@"))
}
```

A generator that throws while a sample is drawn stops Kotest before it reports a seed. `checkAllWithRecipe`
rethrows that failure as an `AssertionError` with the exception as its cause, and with the exception,
"Repeat this test by using seed …" and the recipe in its message. A cancellation that a generator throws while
a sample is drawn is rethrown as it is. A cancellation inside the property is Kotest's to report, as in
`checkAll`: Kotest reports it as a failed property, which is rethrown with the recipe like any other failure.

A configuration that has no recipe, such as one with an override, does not stop the test: the failure then
says `none:` and the reason in the recipe's place, and the Kotest seed replays it with the same configuration
built in code.

## Temporal replay with one snapshot

Let `checkAllWithRecipe` take the snapshot: pass an Arb factory instead of an Arb. The
clock of `config` is captured once with `snapshotClock()`, the factory builds the Arb from that
snapshot, and the failure recipe records the same instant:

```kotlin
checkAllWithRecipe(GeneratorConfig.builder().seed(42L).build(), { session ->
    rdgArb(session) { sample -> Generator { DateGenerator(sample).future(7) } }
}) { date ->
    // Assert the application contract here.
}
```

An optional `PropTestConfig` argument pins Kotest's seed or iteration count on replay, for example
`checkAllWithRecipe(config, factory, PropTestConfig(seed = 1234L)) { ... }`.

With the Arb-based overload, build the configuration once with `snapshotClock()` before creating
the Arb, and pass the same configuration to `checkAllWithRecipe`:

```kotlin
val session = GeneratorConfig.defaults().snapshotClock()
val arb = rdgArb(session) { sample ->
    Generator { DateGenerator(sample).future(7) }
}
checkAllWithRecipe(session, arb) { date ->
    // Assert the application contract here.
}
```

The snapshot is shared across property samples. Kotest's seed controls sample randomness, while
the random-data-generator recipe records configuration including the captured clock. Snapshotting only in the
failure handler or passing a different configuration to the Arb cannot reproduce temporal data.
