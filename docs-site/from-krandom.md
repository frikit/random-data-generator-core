---
layout: page
title: Coming from kRandom
permalink: /from-krandom/
---

# Coming from kRandom 4.1.0

random-data-generator continues kRandom (`io.github.frikit:krandom-*`), which is frozen at kRandom 4.1.0 and stays on
Maven Central and on [GitHub](https://github.com/frikit/krandom). This page is for its users. For k-random
(`io.github.k-random`), another library, see [Migration from k-random]({{ '/guides/k-random-migration/' | relative_url }}).

The code starts from kRandom 4.1.0, under new coordinates, a new package and new names. Each repository's first
release is `0.1.0`. Before `1.0.0`, a minor release may change its API and seeded output, and the changelog lists
each such change; a patch release only fixes bugs. From `1.0.0` the same seed and configuration
give the same values within a major line, but for a fix of output that breaks a documented contract, which the
changelog lists, and the public API stays compatible within it, as kRandom promised.

## Artifacts

| kRandom 4.1.0 | random-data-generator | Repository |
|:---|:---|:---|
| `krandom-core` | `random-data-generator-core` | [random-data-generator-core](https://github.com/frikit/random-data-generator-core) |
| `krandom-bom` | `random-data-generator-bom`, which lists core only until every repository has released | random-data-generator-core |
| `krandom-junit` | `random-data-generator-junit` | [random-data-generator-java](https://github.com/frikit/random-data-generator-java) |
| `krandom-jackson` | `random-data-generator-jackson` | random-data-generator-java |
| `krandom-spring-boot-starter` | `random-data-generator-spring-boot-starter` | random-data-generator-java |
| `krandom-kotlin-dsl` | `random-data-generator-kotlin-dsl` | [random-data-generator-kotlin](https://github.com/frikit/random-data-generator-kotlin) |
| `krandom-kotest-extensions` | `random-data-generator-kotest-extensions` | random-data-generator-kotlin |

The group stays `io.github.frikit`. The Scala modules are new: kRandom had none. Each repository versions on its own;
the [Java]({{ '/java/' | relative_url }}), [Kotlin]({{ '/kotlin/' | relative_url }}) and
[Scala]({{ '/scala/' | relative_url }}) pages name the coordinates.

## Names

- The package `io.github.frikit.krandom` is `io.github.frikit.rdg`, and so are the module names.
- The facade `Krandom` is `RandomDataGenerator`; `KRandomModule` and `KRandomModuleContext` are `ExtensionModule` and
  `ExtensionModuleContext`.
- Every `Krandom…` type of the integrations takes the `Rdg` prefix: `KrandomExtension` and `@KrandomSeed` are
  `RdgExtension` and `@RdgSeed`, `KrandomJacksonModule` is `RdgJacksonModule`, `@KrandomTest` is `@RdgTest`.
- The Kotlin DSL's `krandom<T>()`, `krandomList`, `krandomGenerator` and `krandomConfig` are `rdg<T>()`, `rdgList`,
  `rdgGenerator` and `rdgConfig`; the Kotest extensions' `krandomArb` and the other `krandom…Arb` functions are
  `rdgArb` and `rdg…Arb`.
- Settings: the Spring Boot properties `krandom.*` are `rdg.*`, the JUnit settings `krandom.junit.*` are
  `rdg.junit.*`, and their environment variables `KRANDOM_JUNIT_*` are `RDG_JUNIT_*`.

## Values and recipes

- A seed does not give kRandom 4.1.0's values wherever a stream is derived from a name. Every derived seed now
  passes through a finalizer, so that streams whose names differ only in their last character draw independent
  values. That moves, for the same seed: every value of a textual seed (`seed(String)`, `@RdgSeed("...")`), every
  `RandomDataGenerator` method and `streamConfig` stream, every value a composite generator takes from a child
  generator (names in `FullNameGenerator`, emails, addresses, payment and order records, words and sentences),
  every column of a seeded `Schema` and every member of a generated object. A generator that draws only from its
  own numeric seed, such as `IntGenerator` or `CityGenerator`, keeps kRandom 4.1.0's values.
- Re-pin every test that asserts exact values from one of those: take the new values from a run of the test, as
  core's changelog describes. Tests that assert properties of the values (a range, a format, uniqueness) need no
  change.
- A recipe is `rdg-recipe/v4`. A kRandom recipe (`krandom-recipe`) is rejected with a message that says it replays
  only with the kRandom release that wrote it.

## The full list

Each repository's changelog lists every rename, removal and changed value:

- [core changelog](https://github.com/frikit/random-data-generator-core/blob/main/CHANGELOG.md)
- [java changelog](https://github.com/frikit/random-data-generator-java/blob/main/CHANGELOG.md)
- [kotlin changelog](https://github.com/frikit/random-data-generator-kotlin/blob/main/CHANGELOG.md)
- [kRandom changelog](https://github.com/frikit/krandom/blob/main/CHANGELOG.md), for the history up to kRandom 4.1.0
