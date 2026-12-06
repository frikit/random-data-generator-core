---
layout: page
title: Spring Boot Starter
permalink: /guides/spring-boot-starter/
---

# Spring Boot Starter

Use `random-data-generator-spring-boot-starter` when a Spring Boot 4.x application should get a shared random-data-generator configuration and ready-to-inject generators from application properties.

The starter is built against Spring Boot 4.x and exposes `spring-boot-autoconfigure` transitively, so consumer applications must be on Spring Boot 4.x as well.
Each release is built and tested against one Spring Boot version; the
[versioning policy](https://github.com/frikit/random-data-generator-java/blob/main/VERSIONING.md#platform-requirements)
of random-data-generator-java names it and says what a build on the BOM of an earlier Spring Boot 4 has to do.

## Dependency

`random-data-generator-spring-boot-starter` comes from [random-data-generator-java](https://github.com/frikit/random-data-generator-java); the [Java page]({{ '/java/' | relative_url }}) names its version, which
the snippets below call `rdgJavaVersion`.

```kotlin
repositories {
    mavenCentral()
}

dependencies {
    implementation("io.github.frikit:random-data-generator-spring-boot-starter:$rdgJavaVersion")
}
```

## Application Properties

All properties are optional. If omitted, random-data-generator uses US locale defaults and a non-deterministic random source.

```properties
rdg.seed=42
rdg.locale=en-US
rdg.object-max-depth=3
rdg.object-null-probability=0.1
rdg.min-string-length=2
rdg.max-string-length=24
rdg.min-collection-size=1
rdg.max-collection-size=4
```

`rdg.locale` accepts BCP 47 tags such as `en-US` and underscore tags such as `en_US`.

### Replay, clock, and safety properties

```properties
# replay a recorded recipe (mutually exclusive with rdg.seed / rdg.locale)
rdg.recipe=base64:Zm9ybWF0PXJkZy1yZWNp...

# pin generation time
rdg.clock=2026-01-01T00:00:00Z
rdg.clock-zone=Europe/Berlin

# explicit safety and construction policies (relaxed enum names)
rdg.banking-safety-policy=realistic-unclassified
rdg.national-id-safety-policy=realistic-unclassified
rdg.network-safety-policy=test-safe-reserved
rdg.object-construction-policy=safe-constructors
```

`rdg.recipe` is exclusive: the recipe already records the seed, locale, clock, string
and collection bounds, object settings, and safety and construction policies, so every other
`rdg.*` generation property above is rejected next to it instead of silently overriding part of
the recorded configuration. The error names each conflicting property; blank values count as unset.

`rdg.recipe` must be a `rdg-recipe/v4` recipe. A `krandom-recipe` recipe, which kRandom wrote, fails at
context startup: it replays only with the kRandom release that its `library-version` line names.

Invalid combinations fail at context startup with an actionable message: a recipe combined with any
property it defines, a `rdg.clock-zone` without `rdg.clock`, or malformed recipe/clock
values.

An invalid pair of string or collection bounds fails at startup with a message that names both properties and
both values, and says which value is a default. A bound that is valid alone can conflict with the default of
the other one: with only `rdg.min-string-length=25` set, the message starts
`Invalid rdg.min-string-length=25 and rdg.max-string-length=20 (the default, as the property is not set): `,
followed by the reason. An invalid `rdg.object-max-depth` or `rdg.object-null-probability` names its property in
the same way, as in `Invalid rdg.object-max-depth=0: `.

When the resulting configuration is seed-owned, the starter logs its effective recipe at `INFO` on
startup, including a ready-to-paste `rdg.recipe=base64:...` value. Without `rdg.clock` the
recorded clock instant is the startup time; pin `rdg.clock` when replay must reproduce
time-relative values.

## Injected Beans

The starter registers these beans only when the application has not already provided one:

- `GeneratorConfig`
- `ProviderHub`
- `RdgObjectFakerFactory`

## Usage

```java
import io.github.frikit.rdg.generator.Generator;
import io.github.frikit.rdg.generator.GeneratorConfig;
import io.github.frikit.rdg.generator.provider.ProviderHub;
import io.github.frikit.rdg.spring.RdgObjectFakerFactory;
import org.springframework.stereotype.Service;

@Service
class DemoDataService {
    private final Generator<?> emails;
    private final RdgObjectFakerFactory fakers;

    DemoDataService(ProviderHub providers, RdgObjectFakerFactory fakers) {
        this.emails = providers.get("person.email", Generator.class);
        this.fakers = fakers;
    }

    String email() {
        return emails.generate().toString();
    }

    UserDto user() {
        return fakers.generator(UserDto.class).generate();
    }
}
```

Override any bean when an application needs a custom `GeneratorConfig`, `ProviderHub`, or object faker factory.

The service looks the provider up once and keeps it. Every `ProviderHub.get(...)` call asks the provider's
factory for a provider, and a factory that builds a new one from the configuration on every call, as the one of
the built-in `person.email` does, starts the seeded sequence again. With `rdg.seed` set,
`providers.get("person.email", Generator.class).generate()` in a request handler therefore returns the same
value on every call, while a provider kept in a field gives the sequence of the seed. A factory that a
[customizer](#registering-providers) registers decides this for itself: one that returns the same generator on
every call continues it.

### Seeded factories and named streams

Every `fakers.generator(type)` and `fakers.faker(type)` call starts a new instance on the
configuration's root seed. With `rdg.seed` set, each call therefore restarts the same sequence,
and a request handler that creates a generator per request returns the same object every time.
Reuse one generator for a sequence of distinct objects, or name a child stream:

```java
UserDto user = fakers.generator(UserDto.class, "request-" + requestId).generate();
```

A named stream keeps every other setting and uses the child seed
`GenerationRecipe.deriveChildSeed(seed, streamName)`, so the same name always reproduces the same
sequence while different names are independent. An unseeded configuration ignores the name.

Composite generators give each child generator its own stream, as described in
[composite child streams]({{ '/guides/primitives-and-determinism/' | relative_url }}#composite-child-streams).

### Registering providers

Register custom providers once, when the hub bean is created, with a `RdgProviderCustomizer`
bean. Customizers run in `@Order` order before the hub is injected anywhere:

```java
@Bean
RdgProviderCustomizer orderNumbers() {
    return hub -> hub.register("order.number",
                               config -> Generators.ofProviderTemplate("ORD-#####", config));
}
```

Tests should declare customizers in a `@TestConfiguration` rather than calling `hub.register(...)`
in `@BeforeEach`: the Spring TestContext framework caches the context, so the same hub is shared by
later tests and a second registration fails with `Provider already registered`. If a test must
replace a provider at runtime, register it with `ConflictPolicy.REPLACE`. Customizers apply only to
the auto-configured hub; an application-defined `ProviderHub` bean is used as is.

## The `@RdgTest` Slice

`@RdgTest` is a self-contained test slice: it bootstraps the Spring TestContext framework by
itself (no extra `@ExtendWith` or `@SpringBootTest`), disables full application
auto-configuration, and starts a context containing only the three random-data-generator beans above.

```java
import io.github.frikit.rdg.spring.RdgTest;
import io.github.frikit.rdg.spring.RdgObjectFakerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;

@RdgTest
@TestPropertySource(properties = "rdg.seed=42")
class UserFixtureTest {

    @Autowired
    RdgObjectFakerFactory factory;

    @Test
    void generatesSeededUsers() {
        UserDto user = factory.generator(UserDto.class).generate();
        assertNotNull(user.getFirstName());
    }
}
```

Like Spring Boot's own slices, `@RdgTest` needs a `@SpringBootConfiguration` class — your
application class in a parent package, or a nested `@SpringBootConfiguration` in the test — and
the Spring Boot test libraries on the test classpath (`spring-boot-starter-test` provides them).
`rdg.*` properties bind the same way as in the full application context.

Also like those slices, `@RdgTest` registers a type-exclude filter: the `@Service`,
`@Repository`, `@Component`, and `@Configuration` classes found by your
`@SpringBootApplication`'s component scan are not loaded, because with auto-configuration disabled
they would fail on missing infrastructure such as data sources or task executors. Add the
application beans a test needs explicitly:

```java
@RdgTest
@Import(PricingService.class)
class PricingFixtureTest {

    @Autowired
    PricingService pricing;
}
```

A nested `@TestConfiguration` works as well and is the natural place for `RdgProviderCustomizer`
beans.

## Jackson version

The starter itself does not depend on Jackson. Spring Boot 4 defaults to **Jackson 3**
(`tools.jackson`), and the separate `random-data-generator-jackson` module is a Jackson 3 module too. When Spring
Boot auto-configures Jackson (`spring-boot-jackson`), it builds a `JsonMapper` and registers every
`JacksonModule` bean with it, so a `RdgJacksonModule` bean makes Boot's mapper serialize random-data-generator
schemas as JSON Schema. The module writes that document whole and with Jackson's defaults, so Boot's inclusion
rules, serializers and modules do not apply inside it; see
[the document is written whole]({{ '/guides/jackson-integration/' | relative_url }}#the-document-is-written-whole):

```java
@Configuration(proxyBeanMethods = false)
class RdgJacksonConfiguration {

    @Bean
    RdgJacksonModule rdgJacksonModule() {
        return new RdgJacksonModule();
    }
}
```

Outside Spring, `RdgJackson.newJsonMapper()` builds such a mapper; `random-data-generator-jackson` supports
Jackson 3 only. See
[Jackson Integration]({{ '/guides/jackson-integration/' | relative_url }}).
