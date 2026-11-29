---
layout: page
title: Getting Started
permalink: /getting-started/
---

# Getting Started (Java)

## Requirements

- Java 17+ for every module
- Gradle or Maven
- JUnit 6 for the optional `random-data-generator-junit` extension

## Dependency

Module coordinates (Maven Central group `io.github.frikit`):

- `io.github.frikit:random-data-generator-core`
- `io.github.frikit:random-data-generator-bom`, which lists core until every repository of the family has
  released
- `io.github.frikit:random-data-generator-jackson`, `-junit` and `-spring-boot-starter`, from
  [random-data-generator-java](https://github.com/frikit/random-data-generator-java)
- `io.github.frikit:random-data-generator-kotlin-dsl` and `-kotest-extensions`, from
  [random-data-generator-kotlin](https://github.com/frikit/random-data-generator-kotlin)
- `io.github.frikit:random-data-generator-scala_3`, `-scalatest_3` and `-munit_3`, from
  [random-data-generator-scala](https://github.com/frikit/random-data-generator-scala)

The first version will be `1.0.0`. Each repository lists its releases on GitHub:
[core](https://github.com/frikit/random-data-generator-core/releases),
[java](https://github.com/frikit/random-data-generator-java/releases),
[kotlin](https://github.com/frikit/random-data-generator-kotlin/releases) and
[scala](https://github.com/frikit/random-data-generator-scala/releases).

Gradle:

```kotlin
repositories {
    mavenCentral()
}

dependencies {
    implementation(platform("io.github.frikit:random-data-generator-bom:1.0.0"))
    implementation("io.github.frikit:random-data-generator-core")
    // Optional integrations, which version on their own:
    implementation("io.github.frikit:random-data-generator-jackson:1.0.0")
    implementation("io.github.frikit:random-data-generator-spring-boot-starter:1.0.0")
    testImplementation("io.github.frikit:random-data-generator-junit:1.0.0") // JUnit Jupiter seed extension
    testImplementation("io.github.frikit:random-data-generator-kotlin-dsl:1.0.0")
    testImplementation("io.github.frikit:random-data-generator-kotest-extensions:1.0.0")
}
```

Maven:

```xml
<dependencyManagement>
  <dependencies>
    <dependency>
      <groupId>io.github.frikit</groupId>
      <artifactId>random-data-generator-bom</artifactId>
      <version>1.0.0</version>
      <type>pom</type>
      <scope>import</scope>
    </dependency>
  </dependencies>
</dependencyManagement>

<dependencies>
  <dependency>
    <groupId>io.github.frikit</groupId>
    <artifactId>random-data-generator-core</artifactId>
  </dependency>
</dependencies>
```

Import `io.github.frikit:random-data-generator-bom` in Gradle or Maven to omit the version of
`random-data-generator-core`, or give core its `1.0.0` without the BOM. The BOM lists core only until every
repository of the family has released, so give each integration module its own version.

## First usage

```java
import io.github.frikit.rdg.generator.Generators;

int roll = Generators.ofInt(1, 7).generate();
String name = Generators.ofFullName().generate();
String ipv4 = Generators.ofIPv4().generate();
```

## One root config path

`GeneratorConfig` is the main configuration entry point for the library.

```java
import io.github.frikit.rdg.generator.GeneratorConfig;

import java.util.Locale;

GeneratorConfig cfg = GeneratorConfig.builder()
        .locale(Locale.US)   // optional, defaults to Locale.US
        .seed(42L)           // optional, enables deterministic replay
        .build();
```

Use that same config for scalar generators, object generation, fluent fixtures, schemas, and providers.

## Realistic object generation by default

```java
import io.github.frikit.rdg.generator.Generators;

OrderDto order = Generators.ofObject(OrderDto.class, cfg).generate();
```

The object path now uses semantic field-name defaults, object-level config from `GeneratorConfig`, and coherence rules for common business fields.

## Fluent fixture overrides

```java
UserFixture user = Generators.ofObjectFaker(UserFixture.class, cfg)
        .ruleFor("email", () -> "owner@example.test")
        .ruleFor("address.city", () -> "Berlin")
        .generate();
```

Use `ObjectGenerator<T>` first. Move to `ObjectFaker<T>` when you need explicit fixture design.

## Schema and export workflows

```java
Field field = Generators.ofField(cfg);
LinkedHashMap<String, SchemaValueProvider> fields = new LinkedHashMap<>();
fields.put("orderId", field.bind("code.uuid"));
fields.put("email", field.bind("person.email"));
fields.put("amount", field.bind("finance.money"));

Schema orders = Generators.ofSchema(cfg, fields);

String jsonl = orders.toJsonLines(10);
String csv = orders.toCsv(10);
```

## Seeded deterministic generation

```java
import io.github.frikit.rdg.generator.GeneratorConfig;
import io.github.frikit.rdg.generator.user.EmailGenerator;

GeneratorConfig cfg = GeneratorConfig.builder()
        .seed(42L)
        .build();

EmailGenerator a = new EmailGenerator(cfg);
EmailGenerator b = new EmailGenerator(cfg);

// Same seed -> same sequence
String firstA = a.generate();
String firstB = b.generate();
```

Every generator built from one seeded config starts from that seed, so different generators draw
the same random sequence too. `RandomDataGenerator` (below) gives each of its methods its own stream; for
generators you build yourself, see
[composite child streams]({{ '/guides/primitives-and-determinism/' | relative_url }}#composite-child-streams).

The same root config can also drive deterministic object, fixture, template, provider, and schema generation.

## Fixture values in tests

For test fixtures, `RandomDataGenerator` is one seeded object that returns plain values. Each method draws from
its own stream, so its values are unaffected by calls of other methods, and the same seed gives the
same data. `today()` and birthdays follow the configured clock, so fix the clock when dates must be
the same on every day:

```java
import io.github.frikit.rdg.generator.RandomDataGenerator;

RandomDataGenerator fake = RandomDataGenerator.of(GeneratorConfig.builder()
        .seed("checkout-fixtures")
        .locale(Locale.UK)
        .clock(Clock.fixed(Instant.parse("2025-06-30T12:00:00Z"), ZoneOffset.UTC))
        .build());

String forename = fake.firstName();
String surname = fake.lastName();
LocalDate birthDate = fake.birthday(25, 80);
LocalDate joined = fake.dateBetween(birthDate.plusYears(18), fake.today());
String postcode = fake.postalCode();
String title = fake.pick("MR", "MRS", "MS", "DR");
```

Create one session and reuse it; a new session starts every stream again. `RandomDataGenerator.seeded(seed,
locale)` is the short form when dates may follow the system clock, and
`NationalIdSafetyPolicy.REALISTIC_UNCLASSIFIED` on the configuration allows `nationalId()`.
`postalCode()` and `city()` draw separately; `postalLocality()` gives a city with one of its own postal
codes, in a locale with [postal places]({{ '/guides/locale-aware-data/' | relative_url }}#coherent-addresses). For any
other generator, build it from `fake.streamConfig("name")` so it gets a stream of its own.

## See also

- [Jackson Integration]({{ '/guides/jackson-integration/' | relative_url }})
- [Spring Boot Starter]({{ '/guides/spring-boot-starter/' | relative_url }})
- [JUnit Extension]({{ '/guides/junit-extension/' | relative_url }})
- [Property Testing Integrations]({{ '/guides/property-testing-integrations/' | relative_url }})
- [Kotlin DSL]({{ '/guides/kotlin-dsl/' | relative_url }})

## Contributing

To change random-data-generator itself, see
[CONTRIBUTING.md](https://github.com/frikit/random-data-generator-core/blob/main/CONTRIBUTING.md).
