---
layout: page
title: Kotlin
permalink: /kotlin/
---

# random-data-generator for Kotlin

Kotlin code can call `random-data-generator-core` directly. The
[random-data-generator-kotlin](https://github.com/frikit/random-data-generator-kotlin) repository adds a Kotlin DSL
and Kotest extensions.

No version is released yet; the first of each module will be `0.1.0`. Every module runs on Java 17 or later and is
compiled for JVM target 17 and Kotlin 2.2, so a Kotlin 2.1 or later compiler reads it.

## Modules

| Artifact | What it adds |
|:---|:---|
| `random-data-generator-kotlin-dsl` | `rdg<T>()`, `rdgList` and `rdgGenerator` with typed rules, and `rdgConfig`; its construction adapter builds data classes, value classes, sealed types and objects through their Kotlin form |
| `random-data-generator-kotest-extensions` | `rdgArb`, `rdgReplayObjectArb` and range `Arb`s that replay from the Kotest seed, and `checkAllWithRecipe`, which adds the configuration's recipe to a failure |

These modules version on their own; this page names their version, and the guides refer to it as
`rdgKotlinVersion`. Each brings `random-data-generator-core`; the 0.1.x line depends on core 0.1.x. The Kotest module also
brings `kotest-property` at the Kotest version it is built and tested with; keep your other Kotest modules on that
version. No bill of materials covers these modules, so declare each module's version.

```kotlin
val rdgKotlinVersion = "0.1.0"

dependencies {
    testImplementation("io.github.frikit:random-data-generator-kotlin-dsl:$rdgKotlinVersion")
    testImplementation("io.github.frikit:random-data-generator-kotest-extensions:$rdgKotlinVersion")
}
```

```xml
<dependency>
  <groupId>io.github.frikit</groupId>
  <artifactId>random-data-generator-kotlin-dsl</artifactId>
  <version>0.1.0</version>
  <scope>test</scope>
</dependency>
```

Releases: [random-data-generator-kotlin releases](https://github.com/frikit/random-data-generator-kotlin/releases).

## Guides

- [Kotlin DSL]({{ '/guides/kotlin-dsl/' | relative_url }})
- [Property Testing Integrations]({{ '/guides/property-testing-integrations/' | relative_url }}) (Kotest)
- [Android Unit Tests]({{ '/guides/android-unit-tests/' | relative_url }})

## Examples

[`examples/`](https://github.com/frikit/random-data-generator-kotlin/tree/main/examples) of
random-data-generator-kotlin: Gradle and Maven consumers, a Maven consumer that also uses the Java integrations, and
an Android project whose local unit tests use the DSL.

Showcases: [random-data-generator-kotlin-examples](https://github.com/frikit/random-data-generator-kotlin-examples),
small projects that use the DSL and the Kotest extensions the way a team would: a hotel-booking domain tested with
Kotest property tests, and a Ktor customer service.
