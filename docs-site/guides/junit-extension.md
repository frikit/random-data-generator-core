---
layout: page
title: JUnit Extension
permalink: /guides/junit-extension/
---

# JUnit Extension

`random-data-generator-junit` ships a JUnit Jupiter extension that fixes the random-data-generator seed per test and reports it
when a test fails, so a failure caused by random data is always reproducible.

`random-data-generator-junit` comes from [random-data-generator-java](https://github.com/frikit/random-data-generator-java); the [Java page]({{ '/java/' | relative_url }}) names its version, which
the snippets below call `rdgJavaVersion`.

```kotlin
testImplementation("io.github.frikit:random-data-generator-junit:$rdgJavaVersion")
```

`random-data-generator-junit` is built and tested against JUnit 6 (Jupiter 6.1) and exposes `junit-jupiter-api`
as an API dependency; JUnit 5 is not supported. Each release is built and tested against one JUnit version, which
the [versioning policy](https://github.com/frikit/random-data-generator-java/blob/main/VERSIONING.md#platform-requirements)
of random-data-generator-java names; earlier versions of JUnit 6 are untested. A project that stays on JUnit 5, for example
through Spring Boot 3.5 dependency management, can still pass a seeded `GeneratorConfig` from
`random-data-generator-core` to its generators.

## Seed reporting on failure

Register the extension and inject a seeded `RandomDataGenerator` session, the object that returns everyday
fixture values, into any test:

```java
import io.github.frikit.rdg.generator.RandomDataGenerator;
import io.github.frikit.rdg.junit.RdgExtension;

@ExtendWith(RdgExtension.class)
class CheckoutTest {

    private Customer customer;

    @BeforeEach
    void createCustomer(RandomDataGenerator fake) {
        customer = new Customer(fake.fullName(), fake.email());
    }

    @Test
    void refusesAnotherEmail(RandomDataGenerator fake) {
        // The session of createCustomer: this draws the next email, it does not start the stream again.
        assertFalse(checkout.accepts(customer, fake.email()));
    }
}
```

To generate objects, or to use a generator the session does not cover, inject the seeded
`GeneratorConfig` instead:

```java
import io.github.frikit.rdg.generator.GeneratorConfig;
import io.github.frikit.rdg.generator.Generators;
import io.github.frikit.rdg.junit.RdgExtension;

@ExtendWith(RdgExtension.class)
class OrderServiceTest {

    @Test
    void totalsAreNonNegative(GeneratorConfig config) {
        Order order = Generators.ofObject(Order.class, config).generate();
        assertTrue(service.total(order).signum() >= 0);
    }
}
```

Every test runs with a concrete per-test seed. When a test fails, the extension:

- publishes the seed as a JUnit report entry under the `rdg.seed` key, and
- publishes a redacted portable recipe under the `rdg.recipe` key, and
- prints a reproduction hint, the source of the recorded clock instant, and copyable Gradle and
  Maven replay commands to `System.err`:

```text
random-data-generator: test 'totalsAreNonNegative(GeneratorConfig)' failed with seed 8155926046530546882. Annotate it with @RdgSeed(8155926046530546882L) to reproduce this run.
random-data-generator: recipe clock 2026-09-27T08:25:06.360709Z (Europe/London) was read when the failure was reported; the test ran with a live clock, so time-relative data may not replay exactly. Set rdg.junit.snapshot-clock=true for time-sensitive tests.
Replay with Gradle: RDG_JUNIT_RECIPE=base64:... ./gradlew test --tests 'com.example.OrderServiceTest' --rerun
Replay with Maven: mvn test -Dtest='com.example.OrderServiceTest' -Drdg.junit.recipe=base64:...
random-data-generator: the replay commands are written for sh, bash and zsh; in PowerShell or cmd.exe, set the same environment variables and properties in that shell's syntax.
Replay recipe:
format=rdg-recipe
...
```

The seeds are written in ASCII digits whatever the default locale, so the hint is always a Java literal.

### How the failure line names an invocation

The failure line quotes the test's JUnit display name, except for an invocation of a test template:
a `@ParameterizedTest` invocation, a `@RepeatedTest` repetition, or an invocation of another
`@TestTemplate`. JUnit formats the display name of a parameterized invocation from its arguments, by
default as `[2] "alice@example.com"`, so a generated argument would reach the log through that line.
The failure line therefore names each invocation by its template's display name and its invocation
index:

```text
random-data-generator: test 'rejects(String) [2]' failed with pinned seed 8155926046530546882.
```

rather than JUnit's display name:

```text
random-data-generator: test '[2] "alice@example.com"' failed with pinned seed 8155926046530546882.
```

A repetition is named the same way, `'retries(RandomDataGenerator) [2]'` rather than `'repetition 2 of 5'`. Other
tests keep their display name. The report entries and the replay commands contain no display name, and
no generated value depends on it. To print JUnit's display name instead, set
`rdg.junit.redact-invocation-names=false` (`RDG_JUNIT_REDACT_INVOCATION_NAMES=false`); `true` is
the default, and other values are rejected.

### Failures outside a test method

JUnit reports some failures for a class or a `@TestFactory` method instead of a test. The extension reports
the seed of those in the same form, with the report entries and the replay commands, once each:

- A failing `@BeforeAll` or `@AfterAll` method, or a failing constructor under `@TestInstance(PER_CLASS)`,
  reports the [class-scoped seed](#test-method-and-class-scoped-configurations) of its class. Its replay
  commands set only `RDG_JUNIT_CLASS_RECIPE` (Maven: `-Drdg.junit.class-recipe`), so the tests of the replay
  keep the seeds they would have had:

  ```text
  random-data-generator: a @BeforeAll method of 'DiscountTest' failed with class-scoped seed -4291135988941929283. Annotate 'DiscountTest' with @RdgSeed(-4291135988941929283L) to reproduce this run.
  ```

- A failing `@TestFactory` method, and a failing constructor, `@BeforeEach` or `@AfterEach` method that runs
  for it, report the seed of the `@TestFactory` method, as a failing test does.
- A dynamic test that throws reports the seed of its `@TestFactory` method. It is named by that method and its
  position, `[2]`, or `[2.1]` inside a dynamic container, and by its display name with
  `rdg.junit.redact-invocation-names=false`. JUnit shows an extension that a dynamic test threw, and not how it
  ended, so this report says `threw an exception` where the others say `failed`. It is printed also when the
  `InvocationInterceptor` of an extension registered before `RdgExtension` consumes the exception and the
  dynamic test passes:

  ```text
  random-data-generator: dynamic test 'generated(RandomDataGenerator) [2]' threw an exception with seed 8155926046530546882. Annotate its @TestFactory method with @RdgSeed(8155926046530546882L) to reproduce this run.
  ```

Apart from a dynamic test, only a failure is reported. An aborted method, such as one whose assumption failed,
reports nothing, and so does an exception that another `LifecycleMethodExecutionExceptionHandler` consumes or
turns into an abort; an abort that another extension turns into a failure is reported as that failure. The
extension decides this when JUnit closes the class or the `@TestFactory` method, so these reports appear then,
not when the method throws. A class that fails with an exception that none of its methods threw, for example
in another extension's callback after a handler recovered from a `@BeforeAll` method, is reported without a
method, as `'DiscountTest' failed with class-scoped seed ...`. A dynamic test that is aborted reports nothing.

Four failures stay unreported, because JUnit shows them to no extension: a `@MethodSource` factory that
throws or whose stream fails, a `@TestFactory` method whose stream of dynamic tests fails while JUnit reads it,
the factory of a `@ParameterizedClass`, and its `@BeforeParameterizedClassInvocation` and
`@AfterParameterizedClassInvocation` methods. Where such code must replay, pin its class with `@RdgSeed` or set
`rdg.junit.seed`.

## Replay without editing the test source

Copy the printed command when rerunning a CI failure. Both commands carry the complete, redacted
recipe as a shell-safe URL-safe Base64 value and select the failing test's top-level class
(`@Nested` classes run through it):

```bash
# Gradle: environment variables reach the forked test JVM; --rerun runs an up-to-date test task.
RDG_JUNIT_RECIPE=base64:PASTE_THE_REPORTED_VALUE ./gradlew test --tests 'com.example.OrderServiceTest' --rerun

# Maven: Surefire forwards -D user properties to the forked test JVM.
mvn test -Dtest='com.example.OrderServiceTest' -Drdg.junit.recipe=base64:PASTE_THE_REPORTED_VALUE
```

Do not use `./gradlew test -Drdg.junit.recipe=...`: Gradle's `-D` sets a property on the Gradle
JVM, not on the forked test JVM, so the value never reaches the extension. In a multi-project
Gradle build, run the owning project's task (`./gradlew :orders:test --tests ...`) so projects
without a matching test do not fail the filter; in a multi-module Maven build, add
`-pl <module>` or `-Dsurefire.failIfNoSpecifiedTests=false`.

The commands are written for `sh`, `bash` and `zsh`, as the failure output says; in PowerShell or cmd.exe, set
the same environment variables and properties in that shell's syntax. A command replays the failing run where
it is pasted. A recipe beside a seed override is a configuration error, so when the environment of the failing
run had `RDG_JUNIT_SEED`, the commands of a failing test start with `env -u RDG_JUNIT_SEED`, which runs them
without it:

```bash
env -u RDG_JUNIT_SEED RDG_JUNIT_RECIPE=base64:... ./gradlew test --tests 'com.example.OrderServiceTest' --rerun
```

A seed from the `rdg.junit.seed` setting is a configuration parameter, which no command line can remove, so
the failure output then names it as the setting to remove before a replay:

```text
random-data-generator: this run took its seed from rdg.junit.seed, and a replay recipe beside a seed is a configuration error. Remove rdg.junit.seed, which is a JUnit configuration parameter, a system property of the test JVM or an entry of junit-platform.properties, before you run a replay command.
```

A run with both prints both: the setting took precedence, and once it is removed the variable would be the
seed beside the recipe.

A replayed recipe must be `rdg-recipe/v3`. A `krandom-recipe` recipe, which kRandom wrote, is a configuration
error: it replays only with the kRandom release that its `library-version` line names.

For a seed-only replay, use a decimal signed 64-bit value:

```bash
RDG_JUNIT_SEED=8155926046530546882 ./gradlew test --tests 'com.example.OrderServiceTest' --rerun
mvn test -Dtest='com.example.OrderServiceTest' -Drdg.junit.seed=8155926046530546882
```

A recipe or seed override also seeds the class-scoped configurations described
[below](#test-method-and-class-scoped-configurations), which `@BeforeAll` methods and `@MethodSource`
factories use. On its own it therefore gives a factory the test's seed, not the class-scoped seed of
the failing run, and the factory may generate other arguments than it did then. When the failure
output prints a `RDG_JUNIT_CLASS_RECIPE` value, pass it too, as the printed commands do. A recipe
override that reaches a class-scoped configuration without a class recipe for that class prints a
warning once for each class:

```text
random-data-generator: rdg.junit.recipe replays the class-scoped configuration of 'DiscountTest' (@BeforeAll/@AfterAll, PER_CLASS constructor and @MethodSource factory parameters) as well, so @MethodSource arguments and other data created there come from that recipe and may differ from the failing run. To replay them, also set RDG_JUNIT_CLASS_RECIPE (Maven: -Drdg.junit.class-recipe) to the value that the failure output printed.
```

A seed override prints no warning, because a build may keep one set for every run.

### Where settings are read

`rdg.junit.recipe`, `rdg.junit.seed`, `rdg.junit.class-recipe`,
`rdg.junit.snapshot-clock`, and `rdg.junit.redact-invocation-names` are read as JUnit
Platform configuration parameters, so any of these sources works:

- a JVM system property of the **test** JVM (Maven `-D`, Surefire `systemPropertyVariables`, or
  Gradle `tasks.test { systemProperty("rdg.junit.seed", "42") }`),
- a launcher configuration parameter, or
- an entry in `src/test/resources/junit-platform.properties`.

When none of them is set, the matching environment variable is used: `RDG_JUNIT_RECIPE`,
`RDG_JUNIT_SEED`, `RDG_JUNIT_CLASS_RECIPE`, `RDG_JUNIT_SNAPSHOT_CLOCK`, or
`RDG_JUNIT_REDACT_INVOCATION_NAMES`. Configure
only one effective replay value: a recipe and a seed together, from any sources, are a configuration
error; a class recipe combines with either. Replay values override `@RdgSeed`, so a CI runner
can reproduce a failure without changing the test source.

Recipes retain a textual seed internally when one was used, so injected `GeneratorConfig` values
preserve that metadata. Failure output and report entries deliberately omit the original text and
contain only the derived numeric seed. Literal recipe text is also accepted for local tooling when
its line breaks are represented as `\n`.

## Pinning a seed with `@RdgSeed`

`@RdgSeed` pins the seed for a test method or a whole test class. It also registers the
extension by itself, so no separate `@ExtendWith` is needed:

```java
import io.github.frikit.rdg.junit.RdgSeed;

@RdgSeed(8155926046530546882L)
@Test
void totalsAreNonNegative(GeneratorConfig config) {
    // exact replay of the failing run
}
```

Rules:

- A method-level annotation overrides a class-level one; `@Nested` classes inherit the
  enclosing class's seed.
- A `@MethodSource` factory takes the class-scoped configuration described below, so a
  method-level annotation pins the invocations of its `@ParameterizedTest` but not the factory
  that generates their arguments. Pin the class to fix those arguments. When the factory of a
  failing invocation took an unpinned class-scoped configuration, the failure hint therefore names
  both seeds, and following it reproduces the arguments as well as the invocation's own data:

  ```text
  random-data-generator: test 'appliesTheWelcomeDiscount(String) [1]' failed with seed 8155926046530546882. Annotate it with @RdgSeed(8155926046530546882L) and its class with @RdgSeed(-4291135988941929283L) to reproduce this run.
  ```

  While a method-level annotation pins a parameterized test whose factory takes an unpinned
  class-scoped configuration, the extension prints this warning once for that test:

  ```text
  random-data-generator: @RdgSeed on 'appliesTheWelcomeDiscount(String)' pins its invocations, not the arguments of its @MethodSource factory, which takes the unpinned class-scoped configuration of 'DiscountTest'. To reproduce the arguments of a failing run, also annotate 'DiscountTest' with the class-scoped seed that the failure output printed, or replay with the printed commands.
  ```
- String seeds are supported via `@RdgSeed(text = "checkout-flow")` and derive the numeric
  seed with the same `fnv1a64-v1` algorithm as `GeneratorConfig.builder().seed(String)`.
- Setting both `value` and `text` (or neither) is a configuration error and fails the test.

## Injectable parameters

| Parameter type | Resolves to |
|:---|:---|
| `RandomDataGenerator` | The test's one session, built from its `GeneratorConfig` |
| `GeneratorConfig` | A config pre-seeded with the test's seed |
| `GeneratorConfig.Builder` | A builder copied from the test's recipe/config, for adding locale or other options before `build()` |

All injections within one test share the same seed, so two injected configs generate identical
sequences. `@RdgSeed`, replay overrides and recipes therefore reach the session too, and the seed
in a failure report reproduces the session's values.

Every `RandomDataGenerator` parameter of one test is the same instance, so its streams continue from one method
to the next. `RandomDataGenerator.of(config)` builds a new session, whose streams start again: it draws what the
injected session drew, from the first value. Inject the session wherever a test needs it rather than
building it again in a helper.

```java
@Test
void localizedFixture(GeneratorConfig.Builder builder) {
    GeneratorConfig config = builder.locale(Locale.GERMANY).build();
    String city = Generators.ofCity(config).generate();
}
```

The injected session uses the test's configuration as it stands. For a session with other options,
build it once from the injected builder and keep it for the test:

```java
private RandomDataGenerator fake;

@BeforeEach
void createSession(GeneratorConfig.Builder builder) {
    fake = RandomDataGenerator.of(builder.locale(Locale.UK).build());
}
```

### Parameters that Spring or JUnit supply

JUnit fails a parameter that two resolvers support, so the extension leaves a parameter of these three types to
JUnit or to Spring where they supply it:

- **JUnit:** a parameter that takes an argument of a `@ParameterizedTest`, or of the constructor of a
  `@ParameterizedClass`, and one with `@AggregateWith`.
- **Spring:** a parameter that Spring's `SpringExtension`, or a subclass of it, accepts when that extension is
  registered for the call. The extension then asks that registered extension's own `supportsParameter`, so it
  follows Spring's rule in the version on the class path: `@Autowired`, `@Qualifier`, `@Value` or a bean
  override such as `@MockitoBean` on the parameter, and every parameter of a constructor that Spring
  autowires. It sees a registration through `@ExtendWith` on the test class, an enclosing class or the test
  method (also through `@SpringBootTest` or the starter's `@RdgTest`), a static `@RegisterExtension` field, and
  an instance `@RegisterExtension` field where JUnit has registered it. A constructor sees the registrations of
  its own class and of the classes around it, not those of a `@Nested` class inside it.

Everywhere else the extension resolves every parameter of the three types, whatever annotations it carries, and
the parameters beside those that Spring or JUnit take still come from the extension. Some registrations are out
of its sight: a `SpringExtension` registered through the service loader or with `@ExtendWith` on a field or a
parameter. There, and for a `@BeforeParameterizedClassInvocation` or `@AfterParameterizedClassInvocation`
method that takes an argument of its class of one of the three types, a parameter that both support fails with
"Discovered multiple competing ParameterResolvers". Declare Spring's extension in one of the ways above, or
inject Spring's bean into a field (`@Autowired GeneratorConfig applicationConfig;`), which never competes. The
Javadoc of `RdgExtension` gives the rule in full.

## Test-method and class-scoped configurations

Where a parameter is declared decides which configuration it receives:

| Declared on | Receives |
|:---|:---|
| a `@Test`/`@ParameterizedTest` method, `@BeforeEach`/`@AfterEach` | the test method's configuration |
| the test-class constructor (default `PER_METHOD` lifecycle) | the test method's configuration, so fields initialised in the constructor match the test's seed |
| `@BeforeAll`/`@AfterAll` methods, the constructor under `@TestInstance(PER_CLASS)`, `@MethodSource` factory methods, or `@BeforeParameterizedClassInvocation`/`@AfterParameterizedClassInvocation` methods | one class-scoped configuration per test class |

The class-scoped configuration uses the class-level `@RdgSeed` (searching enclosing classes for
`@Nested` tests), a replay override, or a random seed. It is shared by that class's class-level
methods and never leaks into a test method: every test resolves its own seed, so a method-level
`@RdgSeed` always applies to the test. JUnit calls a `@MethodSource` factory for its
parameterized test as a whole, not for one invocation, so the factory takes the class-scoped
configuration, as `@BeforeAll` does, and not the seed of an invocation. When a test fails, the
failure output also lists the seed of every class-scoped configuration of its enclosing classes,
and the replay commands restore them through `RDG_JUNIT_CLASS_RECIPE` (Maven:
`-Drdg.junit.class-recipe`), so data created in `@BeforeAll` or a factory replays together
with the test's own data:

```bash
RDG_JUNIT_CLASS_RECIPE='com.example.OrderServiceTest=base64:...' RDG_JUNIT_RECIPE=base64:... ./gradlew test --tests 'com.example.OrderServiceTest' --rerun
```

The value lists `<test class>=base64:<recipe>` entries separated by commas, one for each enclosing
class with a class-scoped configuration, keyed by canonical class name (`com.example.OuterTest.Inner`
for a `@Nested` class). A listed class's class-scoped configuration uses its entry instead of the
other replay overrides or `@RdgSeed`; test methods and unlisted classes are unaffected. To pin
the data in source instead, annotate each class with its reported class-scoped seed and keep the
test's own `@RdgSeed`.

## Sessions in each scope

A `RandomDataGenerator` parameter receives a session built, when first injected, from the configuration that the
table above gives its declaration, and shared as follows:

| Declared on | Receives |
|:---|:---|
| the constructor (default `PER_METHOD` lifecycle), `@BeforeEach`, the test method and `@AfterEach` of one test | one session, whose streams continue from one method to the next |
| any other test | another session; a test neither continues nor advances the streams of another |
| a `@RepeatedTest` repetition or a `@ParameterizedTest` invocation | a session of its own, as each has its own configuration |
| a `@Nested` test, including the constructors and `@BeforeEach`/`@AfterEach` methods of enclosing classes that run for it | one session, as for any other test |
| `@BeforeAll`/`@AfterAll` methods, the constructor under `@TestInstance(PER_CLASS)`, or the `@MethodSource` factory of a `@ParameterizedClass` | one class-level session per test class, so a `@Nested` class has its own |
| the `@MethodSource` factory of a `@ParameterizedTest` | a session of that parameterized test's own, built from the class-scoped configuration |
| the `@BeforeParameterizedClassInvocation`/`@AfterParameterizedClassInvocation` methods of one `@ParameterizedClass` invocation | a session of that invocation's own, built from the class-scoped configuration |

The class-level session and a test's session are always separate instances. A test does not receive
the class-level session and does not advance it, so its streams continue from `@BeforeAll` to
`@AfterAll` whatever the tests drew in between. A `@ParameterizedTest` factory and the callbacks of a
`@ParameterizedClass` invocation do not advance it either: their sessions start the class-level
streams again, so the first `fake.email()` of a factory is the first `fake.email()` of `@BeforeAll`,
and the factories of one class start from the same values. How the values of the class-level session
and of a test's session relate depends on their seeds:

- Without a pin, the class-level session and each test's session have separate random seeds. A failure
  reports these seeds, and the printed replay commands restore them.
- A class-level `@RdgSeed` applies to both, as does a seed or recipe override, so they have one
  seed and start the same streams. The first `fake.email()` of a test is then the first `fake.email()`
  of `@BeforeAll` again. For the same reason every test under the pin draws the same values, as does
  every repetition and invocation, and a `@Nested` class that inherits the pin repeats the class-level
  values of its enclosing class. A method-level `@RdgSeed` gives one test a seed of its own.

When tests or factories must not repeat the values created in `@BeforeAll`, for example under a
unique constraint, derive a session with streams of its own there, or in the factory:

```java
@BeforeAll
static void createSharedCustomer(RandomDataGenerator fake) {
    RandomDataGenerator shared = RandomDataGenerator.of(fake.streamConfig("shared-fixtures"));
    sharedCustomer = new Customer(shared.fullName(), shared.email());
}
```

### Parallel execution

A session is not thread-safe, and tests running at the same time do not share one: each test context
has its own, including methods under `@Execution(CONCURRENT)` and repeated or parameterized invocations.
The `@BeforeEach`, test and `@AfterEach` methods of one test run one after another, as do a class's
`@BeforeAll` methods, `PER_CLASS` constructor and `@AfterAll` methods, and `@Nested` classes running at
the same time have separate class-level sessions. Factories of parameterized tests, and invocations of
a `@ParameterizedClass`, that run at the same time have separate sessions too.

A session is shared only if your code passes it on, and these uses are not safe:

- a class-level session kept in a field and used by test methods that run concurrently;
- a `@TestFactory` method's session captured by dynamic tests that run concurrently, because the factory
  method and its `@BeforeEach` and `@AfterEach` methods have one session and dynamic tests get no other;
- one session used from several threads that a test starts.

Give each thread a session of its own instead, for example `RandomDataGenerator.of(fake.streamConfig("worker-" + i))`.

## Composing with the Spring Boot starter

JUnit extensions stack, so the extension combines with the starter's `@RdgTest` slice: keep
the auto-configured beans for application wiring and use the injected `GeneratorConfig`
parameter for per-test deterministic fixtures. A parameter that Spring supplies, such as an `@Autowired`
one, is the application's bean, and a plain one beside it is the extension's, as
[above](#parameters-that-spring-or-junit-supply):

```java
@RdgTest
@ExtendWith(RdgExtension.class)
class UserFixtureTest {

    @Autowired
    RdgObjectFakerFactory factory;

    @Test
    void generateUser(@Autowired GeneratorConfig applicationConfig, GeneratorConfig config) {
        // applicationConfig: the starter's bean, from the rdg.* properties
        // config: this test's seed, reported when the test fails
    }
}
```

See also: [Testing Integrations]({{ '/guides/testing-integrations/' | relative_url }}) and
[Migration from Instancio]({{ '/guides/migration-from-instancio/' | relative_url }}).

## Captured test clocks

By default injected configurations keep a **live** clock, and the failure recipe records the clock
instant at which the failure was reported, not the instant at which the test generated its data.
The failure output says so (`was read when the failure was reported`). Time-relative values such as
`future(7)` dates or ages can therefore differ on replay when the test ran for a while or crossed a
day boundary. An injected session's `today()` and `birthday(...)` follow the same clock.

For time-sensitive tests, set `rdg.junit.snapshot-clock=true` to capture one clock per
configuration before parameter injection. The injected configuration and the failure recipe then
use the same instant and zone, and the failure output states `was captured before parameter
injection`. The default `false` retains live clocks; other values are rejected. Set it once in
`src/test/resources/junit-platform.properties`:

```properties
rdg.junit.snapshot-clock=true
```

or per build: Gradle `tasks.test { systemProperty("rdg.junit.snapshot-clock", "true") }`, Maven
Surefire `systemPropertyVariables`, or the `RDG_JUNIT_SNAPSHOT_CLOCK=true` environment variable.

The extension cannot track later edits to an injected builder. If you change its clock, rules,
locale, or other settings, capture/report the resulting configuration yourself. A seed alone does
not reproduce a moving clock. A replay-recipe override already has a fixed clock, which the output
reports as `was fixed by the replay recipe`.
