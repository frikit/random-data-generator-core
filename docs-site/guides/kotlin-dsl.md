---
layout: page
title: Kotlin DSL
permalink: /guides/kotlin-dsl/
---

# Kotlin DSL

Use `random-data-generator-kotlin-dsl` when Kotlin tests need compact object-generation rules without dropping into Java builders.

## Dependency

`random-data-generator-kotlin-dsl` comes from [random-data-generator-kotlin](https://github.com/frikit/random-data-generator-kotlin); the [Kotlin page]({{ '/kotlin/' | relative_url }}) names its version, which
the snippets below call `rdgKotlinVersion`.

```kotlin
repositories {
    mavenCentral()
}

dependencies {
    testImplementation("io.github.frikit:random-data-generator-kotlin-dsl:$rdgKotlinVersion")
}
```

The module is compiled for JVM target 17 and for Kotlin 2.2, so a Kotlin 2.1 or later compiler can read it,
and Kotlin code compiled for JVM target 17, such as the unit tests of an Android module, can call `rdg<T>()`
and its other inline functions. It runs on Java 17 or later, as `random-data-generator-core` does:
see [Android Unit Tests]({{ '/guides/android-unit-tests/' | relative_url }}).

## Generate One Object

```kotlin
import io.github.frikit.rdg.dsl.rdg

val user = rdg<UserDto> {
    config { seed(42L) }
    rule(UserDto::firstName) { "Ada" }
    rule(UserDto::email) { "ada@example.test" }
}
```

## Typed Rules and Validation

Prefer property references over string names: they survive renames, and a rule for a property
reference is typed by the property, so the compiler checks its value: `rule(Account::balance) { "text" }`
does not compile, nor does `rule(Account::owner) { null }` for a property that is not nullable, nor a list of
another element type. Use the string form only for fields that cannot be referenced as Kotlin properties.
The compiler cannot check a rule by name, so its value is checked when an object is generated: a value of
another type fails with the field's name, as in "The rule for 'owner' of … gave a java.lang.Integer, but the
property holds a java.lang.String", and so does `null` for a Kotlin property that is not nullable, including
a property of a type parameter with a bound that is not nullable, such as `T : Any`, or one declared `T & Any`.
A nullable property, a Java field, and a property whose type comes from Java or is a type parameter without
such a bound take `null`.

Rules are validated before generation:

- registering two rules for the same field or the same type fails immediately;
- a rule or exclusion naming a field that does not exist on the target class fails when the
  generator is built, listing the known field names;
- a rule or exclusion on a computed (`val x get() = ...`) or delegated (`by lazy`) property fails
  when the generator is built: such properties have no backing field and are not primary-constructor
  parameters, so nothing could apply to them;
- a rule for a `val` that a Kotlin class initializes in its body, such as `val total = qty * price`, fails
  when the generator is built too: the class sets it, and it is not a primary-constructor parameter.

```kotlin
val account = rdg<Account> {
    rule(Account::owner) { "grace" }   // type-safe; survives refactoring
    exclude(Account::internalNotes)    // type-safe exclusion
}
```

Field rules and exclusions are scoped to the generated (root) type: `exclude(Customer::name)`
leaves `Customer.name` at its initial value while a nested `Company.name` is still generated. A field
inherited from a superclass is matched through that superclass field, so it also applies to other
subclasses of it in the same object graph. Use `ruleForType` for type-wide rules, which reach nested
objects too; for one field of a nested object, see [beyond the DSL](#beyond-the-dsl). An exclusion also applies to a primary-constructor parameter of
an immutable class: an optional parameter keeps its default, a nullable one is `null`, and a required
non-null one fails generation, with "Excluded Kotlin constructor parameter '…' of … is required and not
nullable". That is decided when the constructor is called, not when the generator is built, so an exclusion
that never reaches the constructor does not fail: an `object` of a sealed class, a type that a rule gives,
and a `@JvmRecord` class, whose excluded component is left to object generation.

`ruleForType` matches a type by its class, without its type arguments, so `ruleForType<List<String>>` gives
the value of every `List` of the object, whatever its elements; give such a property a `rule` of its own
instead. `ruleForType<Int>` covers both `int` and `Integer`, so a second rule for the other form is a
duplicate.

### The rule's random source

A rule's lambda runs with a `RuleScope` as its receiver. Its `random` is the rule's own `java.util.Random`,
which follows the configuration's seed: the same seed gives a rule the same sequence of values, and a rule's
draws leave every other value as it is.

```kotlin
val people = rdgList<Person>(3) {
    config { seed(42L) }
    rule(Person::age) { random.nextInt(18, 65) }
}
```

Each rule draws from a child stream of the configuration of its own, `kotlin-dsl.rule.field.<field name>` or
`kotlin-dsl.rule.type.<class name>`, so two rules do not share one. Without a seed the source is unseeded, and
with a caller-owned `Random` in the configuration that `Random` is the source. Because the lambda's receiver
belongs to the DSL, it cannot call a function of the enclosing builder, such as `exclude`, without naming the
builder.

## Generate Lists

```kotlin
import io.github.frikit.rdg.dsl.rdgList

val users = rdgList<UserDto>(10) {
    rule("country") { "United States" }
}
```

## Reusable Generators

```kotlin
import io.github.frikit.rdg.dsl.rdgGenerator

val users = rdgGenerator<UserDto> {
    ruleForType<String> { "fixed" }
}

val one = users.generate()
val many = users.generateList(5)
```

Rules are backed by `GeneratorConfig` object overrides, so the DSL shares the same defaults, seeding, locale, and object-generation behavior as the Java API.

That includes [unique fields]({{ '/guides/object-generation/' | relative_url }}#unique-fields). A rule or `ruleForType` may repeat a constant on every object, as above. To request a field whose values must not repeat, use `config { objectUniqueFields(...) }`, which replaces the names that are unique by default. A constant on a requested field fails on a second object from the same generator.

`T` is a class with properties to fill. The type arguments of a generic `T` do not reach object generation:
`rdg<Box<String>>()` reads the class `Box`, so a member whose type is a type parameter fails with a message
that says so, unless it has a rule (`rule(Box<String>::value) { "x" }`), or `Box<String>` is generated as the
property of another class. A `T` that is not such a class, such as a `String`, a number, a collection, an
array or an enum, fails with the reason too, and is generated only from a `ruleForType` for it, as in
`rdg<String> { ruleForType<String> { "x" } }`.

## Java fixture API and Kotlin DSL scope

The Kotlin DSL is the concise, typed front end for ordinary root-property fixtures. It deliberately
does not claim every Java `ObjectFaker` feature. Choose the Java fixture API when a test needs the
broader rule-composition surface.

| Capability | Java `ObjectFaker` | Kotlin DSL |
|:---|:---|:---|
| Root property rules | String, accessor, and `PropertyPath` rules | Property-reference and string rules |
| Nested-path rules | Supported on mutable classes | See [beyond the DSL](#beyond-the-dsl) |
| Contextual and dependent rules | Supported on mutable classes | See [beyond the DSL](#beyond-the-dsl) |
| Include, profiles, post-processing, and `populate` | Supported on mutable classes | Use Java `ObjectFaker` on mutable classes |
| Immutable reusable models | `ObjectModel<T>` | Use Java `ObjectModel` on mutable classes |
| Kotlin primary constructors | Via the Kotlin DSL module | Via the Kotlin DSL module |
| Initialized properties | A field rule replaces them; other values keep them unless `objectOverrideDefaultInitialization(true)` | Rules, `ruleForType` values, and generated values all replace them |

In both APIs, an explicit field rule takes precedence over a type rule and generated defaults.
The DSL validates duplicate field/type rules immediately (a Java `ObjectFaker` rule instead replaces
an earlier rule for the same path) and unknown root field names when building.
It generates [sealed types and value classes](#sealed-types-and-value-classes), while an abstract
class or interface that is not sealed needs a `ruleForType`.
These boundaries are intentional: they keep the Kotlin adapter small while the Java API remains the
single place for complex fixture composition.

## Beyond the DSL

`ObjectFaker` writes its rules into the fields of a generated object, so it takes them only on mutable
classes: Kotlin `var` properties and Java beans. It rebuilds a Java record through its constructor, but not a
Kotlin class, and on a `val` every kind of `ObjectFaker` rule fails when it is registered, whether it is a root
rule, a nested path, a contextual or a dependent one ("Field path '…' on … is final and cannot be used
with ObjectFaker ruleFor"). For Kotlin data classes:

- **A nested type:** `ruleForType<Price> { Price(500, "EUR") }` replaces every `Price` in the object graph.
- **One field of a nested class, or a field that depends on where it is:** a field override on a core
  configuration, which object generation applies wherever the owner class appears. `ObjectGenerator` builds
  Kotlin classes through their primary constructor when `random-data-generator-kotlin-dsl` is on the classpath:

  ```kotlin
  val config = GeneratorConfig.builder()
      .seed(42L)
      .objectOverride(Price::class.java, "cents", Generator { 12_500L })
      .objectOverride(Price::class.java, "currency", ContextualGenerator { context ->
          if (context.path.startsWith("Order.shipping")) "GBP" else "EUR"
      })
      .build()
  val order = ObjectGenerator(Order::class.java, config).generate()
  ```

  A contextual override sees where the field is: its `path` is `Order.price.currency` in one place and
  `Order.shipping.currency` in another. Name the functional interface (`Generator { … }`,
  `ContextualGenerator { … }`): a bare lambda matches more than one overload.
- **A field that follows its siblings:** generate the object, then `copy` it:
  `rdg<Order> { }.let { it.copy(total = it.price.cents * it.quantity) }`.

## Immutable Kotlin classes

`random-data-generator-kotlin-dsl` includes Kotlin reflection and constructs immutable Kotlin values through their
primary constructor. No extra `kotlin-reflect` declaration is needed.

```kotlin
data class UserFixture(
    val name: String,
    val email: String,
    val roles: List<Role>,
    val source: String = "test"
)

data class Role(val code: String)

val user = rdg<UserFixture> {
    rule("name") { "Ada Lovelace" }
    rule("email") { "ada@example.test" }
}

check(user.source == "test") // optional parameters retain their Kotlin default
```

The primary-constructor adapter uses the normal random-data-generator resolver for each parameter, so field/type
rules, nested generic containers, semantic values, deterministic seeds, and Jakarta Validation
annotations all apply. The `@param:`, `@field:` and `@get:` constraint targets are recognized
together, whether or not the class was compiled with `-java-parameters`: an argument meets the
constraints of its parameter and of its property's field and getter, and where more than one declares
a constraint of a type, the parameter's applies, then the field's, as for a Java constructor. An
explicit field or type rule wins over an optional parameter default, and so does a `GeneratorConfig`
field predicate override, `objectOverride(Predicate<Field>, ...)`, that matches the property's field
of the parameter's type, which also fills a required parameter.

A constructor parameter declared `MutableList`, `MutableSet` or `MutableMap`, also inside another
collection or an array, behind a type alias, or as the property of a value class, receives a collection that
can change: an `ArrayList`, a `LinkedHashSet` or a `LinkedHashMap` with the elements that the seed gave, in
their order, and a sorted map keeps its comparator. A collection that a rule gives, for the parameter or as an
element, is passed as the rule gave it, and so is what the generator of a `@Randomizer` gives. A parameter
declared as a collection class that such a copy is not, such as `LinkedList<MutableList<String>>`, keeps what
object generation gave.

A `null` that object generation gives inside a collection, an array or a map whose Kotlin element type is not
nullable does not reach the constructor: generation fails with the member path, as in "Kotlin non-null element
'ElementHolder.items[0]' of … resolved to null", as it does for a non-null parameter ("Kotlin non-null
constructor parameter '…' of … resolved to null"). An element whose type is nullable, is a type parameter or
is projected `in` is not checked, nor is what a rule or a `@Randomizer` gives.

The constructor fills its own parameters. A mutable property that it does not take, declared in the
class body or inherited, is then filled through its field, as a Java class's fields are after its
constructor runs: a rule replaces its initializer, and in the DSL so does a generated value. With
`data class User(val id: Long) { var name = "old" }`, `rule(User::name) { "new" }` gives `"new"`. A
field in a package that is not open to random-data-generator, such as one that an exception class inherits from
`Throwable`, keeps what the constructor set.

Kotlin `object` singletons return their one instance, and sealed types and value classes are generated
as [below](#sealed-types-and-value-classes). An abstract class or interface that is not sealed is
rejected before returning a value; use a concrete type or a `ruleForType`. A core-only application
also rejects immutable Kotlin types with a message naming `random-data-generator-kotlin-dsl`, rather than allocating
an invalid instance.

The adapter always invokes the primary constructor, whatever its visibility, as the object engine
invokes a Java constructor; secondary constructors are never selected. A factory function that
validates outside the constructor's `init` block is therefore not called, so register a rule for such
a type. Delegated properties initialize normally as part of that construction. A class with a `val` and only
secondary constructors fails with "has a val and no primary constructor to build it through; register a type
rule for it". A class with only `var` properties and a default on some constructor parameters is built
through its primary constructor too, under every construction policy, so the parameters with a default keep
it unless a rule names them. An `object` or a companion object of a private class gives its instance. A required recursive
immutable graph fails contextually rather than returning a value with a runtime null.

## Sealed types and value classes

A sealed class or interface, as the generated type or as a property, is generated as one of the classes
of its hierarchy. The adapter reads them from the Kotlin metadata, whatever JVM target compiled them:

```kotlin
sealed interface Payment
data class Card(val number: String) : Payment
data class Transfer(val iban: String) : Payment
data object Cash : Payment

data class Order(val payment: Payment)

val order = rdg<Order> { config { seed(42L) } }
// order.payment is a Card, a Transfer, or Cash, and the same one for the same seed
```

Each class is equally likely, and the choice is drawn from the seeded stream in binary-name order. An
`object` gives its one instance, an enum one of its constants, and a sealed subclass its own classes,
at any depth. A class already being generated on the property's path is left out while another
remains, so a recursive hierarchy, such as an expression tree with
`data class Add(val left: Expr, val right: Expr) : Expr`, ends in a leaf rather than failing on a
non-null property. A `ruleForType` for the sealed type wins over the choice, and one for a subclass
generates that subclass when it is chosen. An abstract subclass that is not sealed fails generation,
naming it, whatever the seed, until it has a `ruleForType`, and so does a sealed type with no subclass.
A generic sealed property passes its type arguments on: a `Result<String>` generated as
`data class Ok<T>(val value: T) : Result<T>` holds a `String`. The
[object generation guide]({{ '/guides/object-generation/' | relative_url }}#sealed-types) has the
whole contract, which Java sealed types share.

A `@JvmInline value class` is generated as the value it wraps, and boxed through its primary
constructor, so its `init` block runs. For a constructor parameter, the wrapped value is generated
under the parameter's name, and with the parameter's constraints, or else those declared inside the
value class, outermost first. A parameter of a nullable value class is itself `null` where its null
policy, such as `@Null` or `objectNullProbability`, says so, whatever the value class wraps, while a
value class that is not nullable over a nullable value holds that `null` instead. The DSL tells object
generation which members Kotlin declares non-null, so a member that is not nullable, a constructor parameter or a
`var` that object generation fills, also one a superclass declares, gets a value where `objectNullProbability`
above zero draws `null`. A constructor parameter whose type is a type parameter without a non-null bound, such as
`T` rather than `T : Any`, is the exception: it still fails with "Kotlin non-null constructor parameter '…' of …
resolved to null" when the probability draws `null`; give it a rule, or bound the type parameter. Every member of
`Member` below gets a value whatever the probability, except `referrer`, which the probability may leave `null`:

```kotlin
@JvmInline value class EmailAddress(val value: String)
@JvmInline value class Pin(@param:Size(min = 4, max = 4) val digits: String)
@JvmInline value class Initials(val letters: String)
@JvmInline value class Cents(val amount: Long)

data class Member(
    val email: EmailAddress,                              // an email address, from the name
    val pin: Pin,                                         // four characters, from Pin's constraint
    @field:Size(min = 2, max = 2) val initials: Initials, // two characters, from this constraint
    val balance: Cents,
    val referrer: EmailAddress?,
)

val member = rdg<Member> { config { seed(42L) } }
```

Value classes that wrap strings, numbers, nullable values, other value classes, or their type parameter,
alone or inside a type such as `List<T>`, all work, and so do Kotlin's unsigned types such as `UInt`. A
class whose primary constructor takes a value class is built through that constructor, unless it has a
no-argument constructor, from a secondary constructor or from defaults for every parameter: then it is
built through that one and filled field by field, as below. A `rule` or `ruleForType` for the value class gives the value class,
and a rule may give the value it wraps instead, which is boxed, as Java code must:
`rule("pin") { "1234" }` gives `Pin("1234")`. A `ruleForType<String>` reaches the `String` inside a
value class too. A value that the `init` block rejects fails generation, naming the value class and the
parameter: constrain the wrapped value with Bean Validation, as `Pin` does, or register a rule.

A value class as the generated type or as a collection element is generated with the name and the
constraints declared inside it, and a default of its parameter is kept there, with its `init` block run, also
for a private value class. The constraints declared inside a value class are those of the property it wraps,
on its constructor parameter, its field and its getter together. As the generated type, a generic value class has no type argument, so
one that wraps its type parameter needs a rule. A class whose properties are set after construction,
such as one with a no-argument constructor and `var` properties, is filled through its fields. Kotlin
stores a property of a value class type there as the value it wraps, which then gets a value under the
property's name and constraints, including a constraint on its getter, but not the value class's own
constraints or `init` block. Where the wrapped value cannot hold the property's `null`, as for a nullable
property of a value class over a primitive, Kotlin stores the value class, which is generated as above.
A generic value class is stored as an `Object` there, which fails as an unsupported type.

## Immutable Data Classes, Generics, Defaults, and Constraints

```kotlin
// Immutable data classes construct through the primary constructor
data class Account(val owner: String, val balance: Long)
val account = rdg<Account> { rule(Account::owner) { "grace" } }

// Nested generics keep their declared element types
data class Ledger(val entries: List<Map<String, Long>>)
val ledger = rdg<Ledger>()

// Kotlin default parameter values are honored unless a rule overrides them
data class Invoice(val currency: String = "EUR", val amount: Long)
val invoice = rdg<Invoice>()          // currency == "EUR"

// Jakarta Validation constraints on constructor parameters are satisfied
data class Customer(@field:jakarta.validation.constraints.Email val contact: String)
val customer = rdg<Customer>()
```

## Standalone Configuration and Replay Recipes

```kotlin
val config = rdgConfig {
    seed("checkout-fixtures")   // textual seeds use the shared derivation contract
    constructionPolicy(ObjectConstructionPolicy.SAFE_CONSTRUCTORS)
}
val recipe = config.generationRecipe.orElseThrow().serialize()  // portable replay recipe
```

The DSL matches the Java builder defaults with one intentional, documented difference:
`objectOverrideDefaultInitialization` is enabled, so `ruleForType` values and generated values also
replace property initializers. A `rule(...)` replaces its property's initializer, as field rules do in
the Java API.

To start from a configuration built elsewhere, by `rdgConfig`, by the Spring Boot starter or by `rdgArb` for a
sample, pass it to `config`. Every setting of it is kept, also one that the DSL has no function for, such as a
null probability, subtype mappings or safety policies, and the block can change them; the DSL still turns
`objectOverrideDefaultInitialization` on. Call it first: it replaces what `config { }` and `maxDepth` set
before it, and keeps rules and exclusions. `rdgConfig(base) { … }` builds a configuration that starts from
`base` and leaves `base` as it was:

```kotlin
val shared = rdgConfig { seed(42L) }
val person = rdg<Person> { config(shared) { locale(Locale.GERMANY) } }
```

## Clock-relative values

A value that is relative to the present, such as a property named `birthDate`, `createdAt` or `updatedAt`, or
one under `@Past` or `@Future`, follows the configuration's clock as well as its seed. The default clock is the
system clock in the default time zone, so a seed alone gives other values on another day or in another zone.
Fix the clock to get the same values on any day and in any zone:

```kotlin
val user = rdg<User> {
    config {
        seed(42L)
        clock(Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC))
    }
}
```

## Member streams

```kotlin
val users = rdgList<User>(5) {
    config {
        seed(42L)
    }
    rule(User::name) { "Ada" }
}
```

As in Java, each member of a seeded object draws from its own stream, derived by name from the seed, so the
rule on `name` leaves the other members' values alone. For direct configuration consumers,
`rdgConfig { seed(42L) }.snapshotClock()` captures an explicit replay clock.
