---
layout: page
title: Java
permalink: /java/
---

# random-data-generator for Java

Java code uses `random-data-generator-core` directly: its Java API is the library. The
[random-data-generator-java](https://github.com/frikit/random-data-generator-java) repository adds the JUnit, Jackson
and Spring Boot integrations.

The latest release of core is `0.1.0`. The integration modules are not released yet; the first of each will be
`0.1.0`. Every module runs on Java 17 or later.

## Core

```kotlin
dependencies {
    implementation("io.github.frikit:random-data-generator-core:0.1.0")
}
```

The entry points are `Generators` (one generator per kind of value), `RandomDataGenerator` (a session with fluent
methods, seeded or not), `GeneratorConfig` (seed, locale, clock and object settings), `ObjectGenerator` (object graphs) and
`Schema` (records and exports). Start with [Getting Started]({{ '/getting-started/' | relative_url }}), then the
[Generator Catalog]({{ '/generator-catalog/' | relative_url }}) and [Choosing an API]({{ '/guides/choosing-an-api/' | relative_url }}).

## Integrations

| Artifact | What it adds | Needs |
|:---|:---|:---|
| `random-data-generator-junit` | `RdgExtension`: a seed per test, reported when the test fails, and replay with `@RdgSeed` or the printed command | JUnit 6 (Jupiter 6.1) |
| `random-data-generator-jackson` | `RdgJacksonModule`, which writes a `Schema` as JSON Schema | Jackson 3 (`tools.jackson`) |
| `random-data-generator-spring-boot-starter` | Auto-configuration of `GeneratorConfig`, `ProviderHub` and `RdgObjectFakerFactory` from `rdg.*` properties, and the `@RdgTest` slice | Spring Boot 4 |

These modules version on their own; this page names their version, and the guides refer to it as
`rdgJavaVersion`. Each brings `random-data-generator-core`; the 0.1.x line depends on core 0.1.x. The
`random-data-generator-bom` lists core only until every repository of the family has released, so declare each
module's version.

```kotlin
val rdgJavaVersion = "0.1.0"

dependencies {
    testImplementation("io.github.frikit:random-data-generator-junit:$rdgJavaVersion")
    implementation("io.github.frikit:random-data-generator-jackson:$rdgJavaVersion")
    implementation("io.github.frikit:random-data-generator-spring-boot-starter:$rdgJavaVersion")
}
```

```xml
<dependency>
  <groupId>io.github.frikit</groupId>
  <artifactId>random-data-generator-junit</artifactId>
  <version>0.1.0</version>
  <scope>test</scope>
</dependency>
```

Releases: [random-data-generator-java releases](https://github.com/frikit/random-data-generator-java/releases).

## Guides

- [JUnit Extension]({{ '/guides/junit-extension/' | relative_url }})
- [Jackson Integration]({{ '/guides/jackson-integration/' | relative_url }})
- [Spring Boot Starter]({{ '/guides/spring-boot-starter/' | relative_url }})
- [Testing Integrations]({{ '/guides/testing-integrations/' | relative_url }})
- [Bean Validation Support]({{ '/guides/bean-validation/' | relative_url }})

## Examples

- Core: [`examples/`](https://github.com/frikit/random-data-generator-core/tree/main/examples) of the core
  repository, with Gradle, Maven and Java named-module consumers.
- Integrations: [`examples/`](https://github.com/frikit/random-data-generator-java/tree/main/examples) of
  random-data-generator-java: Gradle and Maven consumers of the three modules, and a Java named-module consumer of
the JUnit and Jackson modules.
- Showcases: [random-data-generator-java-examples](https://github.com/frikit/random-data-generator-java-examples),
  small projects that use core and the JUnit extension the way a team would: a billing library whose invoices are
  generated from its Bean Validation constraints (Gradle), and API payloads generated from hand-written JSON Schema
  files and validated against them (Maven).
