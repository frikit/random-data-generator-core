---
layout: page
title: Home
permalink: /
---

# random-data-generator

random-data-generator makes seeded, locale-aware random data for tests on the JVM: single values, populated objects
and whole records. The same seed and configuration give the same values, so a failing test replays.
No version is released yet; the first will be `1.0.0`, which the installation examples use.

## The family

| Repository | What it holds | Language page |
|:---|:---|:---|
| [random-data-generator-core](https://github.com/frikit/random-data-generator-core) | The engine and its Java API, the locale data, the BOM and this site | [Java]({{ '/java/' | relative_url }}) |
| [random-data-generator-java](https://github.com/frikit/random-data-generator-java) | JUnit, Jackson 3 and Spring Boot integrations | [Java]({{ '/java/' | relative_url }}) |
| [random-data-generator-kotlin](https://github.com/frikit/random-data-generator-kotlin) | Kotlin DSL and Kotest extensions | [Kotlin]({{ '/kotlin/' | relative_url }}) |
| [random-data-generator-scala](https://github.com/frikit/random-data-generator-scala) | Scala 3 API with ScalaTest and MUnit integrations | [Scala]({{ '/scala/' | relative_url }}) |

Every module runs on Java 17 or later. Each repository versions on its own; the language pages name the coordinates.

## What you can do

- Generate primitive, text, date/time, network, finance, file, commerce, and user/profile data.
- Build seeded deterministic generators for repeatable tests.
- Populate objects with `ObjectGenerator`, Kotlin classes with `rdg<T>()` and Scala case classes with `rdg[A]`.
- Build record batches with schema-style APIs (`Field` + `Schema`).
- Use `ProviderHub` for generic provider lookup/aliases/runtime extension.

## Quick links

- [Getting Started]({{ '/getting-started/' | relative_url }})
- [Generator Catalog]({{ '/generator-catalog/' | relative_url }})
- [Examples]({{ '/examples/' | relative_url }})
- [Guides]({{ '/guides/' | relative_url }})
- [FAQ]({{ '/faq/' | relative_url }})
- [Coming from kRandom]({{ '/from-krandom/' | relative_url }})
- API reference (Javadoc): published on [javadoc.io](https://javadoc.io/doc/io.github.frikit/random-data-generator-core)
  with the first release
