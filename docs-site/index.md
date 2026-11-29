---
layout: page
title: Home
permalink: /
---

# random-data-generator Java Documentation

random-data-generator is a Java random-data generation library built for test fixtures, seedable fake data, and
object graph population. No version is released yet; the first will be `1.0.0`, which the installation
examples use.

This site is focused on the Java side only.

## What you can do

- Generate primitive, text, date/time, network, finance, file, commerce, and user/profile data.
- Build seeded deterministic generators for repeatable tests.
- Populate POJOs with `ObjectGenerator`.
- Build record batches with schema-style APIs (`Field` + `Schema`).
- Use `ProviderHub` for generic provider lookup/aliases/runtime extension.

## Quick links

- [Getting Started]({{ '/getting-started/' | relative_url }})
- [Generator Catalog]({{ '/generator-catalog/' | relative_url }})
- [Examples]({{ '/examples/' | relative_url }})
- [Guides]({{ '/guides/' | relative_url }})
- [FAQ]({{ '/faq/' | relative_url }})
- API reference (Javadoc): published on [javadoc.io](https://javadoc.io/doc/io.github.frikit/random-data-generator-core)
  with the first release

## Design direction (current)

- Java is the source-of-truth implementation.
- Consumer integrations build directly on `core`.
- Release integrations include Jackson, Spring Boot, Kotest, and the Kotlin DSL.
- Java remains the primary API, with Kotlin and property-testing modules focused on consumer ergonomics.
