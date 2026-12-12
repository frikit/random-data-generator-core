# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [Unreleased]

## [0.2.0] - 2026-12-12

### Changed

- Nothing a user can notice: the public API, the seeded output and the published jars' code are the same as in
  0.1.0. Only the build checks and the documentation changed.

## [0.1.0] - 2026-12-11

### Added

- `EnumGenerator(Class, GeneratorConfig)` and `Generators.ofEnum(Class)` / `Generators.ofEnum(Class, GeneratorConfig)`:
  an enum generator follows a configuration's random source and child streams as the other base generators do.
  A seeded configuration gives the values of `new EnumGenerator<>(type, seed)`. **Breaking for Java source, before
  1.0.0:** `new EnumGenerator<>(type, null)` no longer compiles, because the `null` matches both two-argument
  constructors; write `(Long) null` or use `new EnumGenerator<>(type)`.
- `GeneratorConfig.toString()` describes a configuration on one line, where it printed only the class name and a
  hash: the kind of random source, the locale, ranges, profile, modules, object settings and safety policies, with
  overrides, exclusions and subtypes as counts. A numeric seed is printed; a seed given as text is shown as
  `seed text`, without the text. It reads nothing from a caller's `Random`, random factory, clock or listener but
  the clock's zone. The format is for logs and may change.
- The `Generators` Javadoc and the generator catalog state which ranges exclude their maximum (the numeric
  `(min, max)` factories, as `java.util.Random` does) and which include it (big numbers, dates, years, ages, string
  lengths, collection sizes and `RandomDataGenerator.intBetween`), and the constructors of `YearGenerator`,
  `YearMonthGenerator`, `UtilDateGenerator`, `SqlTimestampGenerator` and `Generators.ofCalendar(min, max)` now say
  that both bounds are inclusive. No behaviour changes.
- `ObjectConstructionAdapter.requiresValue(Class, String, AnnotatedElement)`: a construction adapter can declare a
  member that its language declares non-null, such as a non-null Kotlin property, as requiring a value, and
  `objectNullProbability` then never leaves that member `null`. Object generation asks every adapter it discovers,
  both for the constructor parameters that an adapter resolves through `ObjectConstructionContext.generate` and for
  the fields and record components that it fills itself, also in a class that no adapter builds; strict
  `ObjectFaker` rules follow such a member as generation fills it. Overrides, constraints and exclusions apply as
  before, and an override that gives `null` still gives it. The default answers `false`. **Changes seeded output,
  before 1.0.0, only for an adapter that overrides it:** the null probability is still drawn for such a member, and
  the adapter is asked only when the draw comes up `null`, so a member that the draw gave a value keeps it. Only a
  member that was left `null`, which the Kotlin and Scala adapters reject for a non-null parameter, now gets a
  value. With a seed every other member keeps its value, since each member draws from a stream of its own; with a
  caller's own `Random` and no seed, the members after it share its stream and take other values. With
  `objectNullProbability` at zero, the default, nothing is drawn or asked, and seeded output is unchanged.

### Changed

- random-data-generator-core starts from the kRandom 4.1.0 core (`io.github.frikit:krandom-core`), whose history
  is in the [kRandom changelog](https://github.com/frikit/krandom/blob/main/CHANGELOG.md). It is published as
  `io.github.frikit:random-data-generator-core` and `io.github.frikit:random-data-generator-bom`, and its Java
  package and JPMS module are `io.github.frikit.rdg` instead of `io.github.frikit.krandom`.
- The first release is 0.1.0, not 1.0.0: [VERSIONING.md](VERSIONING.md) describes what a 0.x release promises. A
  minor release before 1.0.0, such as 0.2.0, may remove or change public API incompatibly and may change seeded
  output, and this changelog lists each such change; a patch release, such as 0.1.1, only fixes bugs. Semantic
  Versioning applies from 1.0.0.
- Renamed types: `Krandom` is `RandomDataGenerator`, and the extension types `KRandomModule` and
  `KRandomModuleContext` are `ExtensionModule` and `ExtensionModuleContext`. `KRandomExtensionRegistry` has no
  public counterpart (see `GeneratorConfig.getExtensionRegistry` under Removed).
- **Breaking, before 1.0.0:** `URLGenerator` is `UrlGenerator`, its option record `URLGenerator.URLOptions` is
  `UrlGenerator.UrlOptions`, and `UUIDGenerator` is `UuidGenerator`, in the camel case of their factories
  `Generators.ofUrl()` and `ofUuid()` and of the other generators, such as `UriGenerator` and `IbanGenerator`.
  The factories, provider keys and seeded values are unchanged, with one exception: a `UrlOptions` that object
  generation fills, as a generated object or a member of one, takes other seeded values, because the streams of
  its components follow its class name. The IP generators keep their names (`IPGenerator`, `ofIP()`).
- Renamed contracts: the built-in data resources are under `rdg/` instead of `krandom/`, a local data pack's
  manifest is `rdg-data-pack.properties`, a recipe's format is `rdg-recipe` (version `v4`, below), a schema export's
  safety extension is `x-rdg-safety`, and the system property that supplies a development build's library version
  is `rdg.version`. kRandom data packs and schema exports use the old names and need the new ones.
- **Breaking, before 1.0.0, changes every seeded value that comes from a derived stream:** every derived seed
  passes once through the SplitMix64 finalizer after its FNV-1a 64 hash, so streams whose names differ only in
  their last character draw independent values. Before, such siblings correlated: the first `nextDouble()` of the
  child streams `x` and `y`, or `item10` and `item11`, of one seed had a correlation of about -0.36 over many seeds,
  and the text seeds `run-<n>-a` and `run-<n>-b` about -0.21; now both are within noise of zero. This applies to
  `GenerationRecipe.deriveChildSeed` and so to `GeneratorConfig.forChildStream`, `GenerationRecipe.childRandom` and
  every composite generator's child generators, to `GeneratorConfig.deriveSeed` and so to `seed(String)`, whose
  derivation is now `fnv1a64-splitmix64-v1` (`GeneratorConfig.STRING_SEED_DERIVATION`, was `fnv1a64-v1`), to every
  `RandomDataGenerator` method and `streamConfig` stream, to every column and nested member of a seeded `Schema`,
  and to every member of a generated object. The seed a configuration reports is unchanged; a child's children
  derive from the child's finalized seed. A generator that draws only from its own numeric seed, such as
  `IntGenerator` or `CityGenerator`, keeps its values, and so the values of kRandom 4.1.0; everything above takes
  other values than kRandom 4.1.0 did. Tests that pin such values need the new ones. For example:
  - `GeneratorConfig.deriveSeed("phase2-seed")`: `5324094342740825832` before, `2983896381251625077` now.
  - `new EmailGenerator(GeneratorConfig.builder().seed(42L).build()).generateCompanyEmail()`:
    `aharris@advancedassociatesco.test` before, `hpeterson@advancedmanagementcorp.test` now.
  - `new ProductInfoGenerator(GeneratorConfig.builder().locale(Locale.US).seed(42L).build()).generate().name()`:
    `Premium Cotton Shoes` before, `Sleek Steel Table` now.
- **Breaking, before 1.0.0, changes every seeded value of `RandomDataGenerator`:** each method draws from a stream
  named `rdg.` and its kind of value, such as `rdg.firstName`, instead of `krandom.firstName`, and
  `RandomDataGenerator.streamConfig` reserves names that start with `rdg.` for the session's own streams. A stream of
  your own named `krandom.<kind>` no longer repeats a method's values. For example,
  `RandomDataGenerator.seeded("pins", Locale.US).postalLocality()` gives Richardson, Texas 75081 with the
  `krandom.` prefix and Virginia Beach, Virginia 23452 now (it gave Pasadena, Texas 77505 before every derived seed
  was finalized).
- **Breaking, before 1.0.0:** a recipe is `rdg-recipe/v4`, because the same `v3` recipe would replay with other
  values. A `v3` recipe is rejected with `Unsupported recipe version: v3. This release replays rdg-recipe/v4 recipes
  only`, before its `seed-text`, whose seed has changed, is checked. Record it again with this release.
- Generated objects can take other values than in kRandom 4.1.0: object generation derives every member's stream
  and every semantic provider's seed by name (see `ObjectFieldStreamPolicy` under Removed), and a member's stream
  follows its owner's class name, which is in `io.github.frikit.rdg` for the library's own records (`AddressInfo`,
  `PersonInfo`, `PostalLocality`, `CountryCodes` and the other `*Info` records).
- A kRandom recipe (format `krandom-recipe`, any version) is rejected with a message that says it replays only
  with the kRandom release its `library-version` line names; it is not converted. An `rdg-recipe` of any version
  but `v4`, `v3` and `v2` included, is rejected as unsupported.
- The Jackson, JUnit and Spring Boot modules move to `random-data-generator-java`, and the Kotlin DSL and Kotest
  modules to `random-data-generator-kotlin`. The guides of the Java modules use that repository's names: `RdgExtension`,
  `@RdgSeed`, `RdgJackson`, `RdgJacksonModule`, `RdgObjectFakerFactory`, `RdgProviderCustomizer`, `@RdgTest`, the
  `rdg.*` Spring Boot properties and the `rdg.junit.*` settings. The Kotlin DSL and Android guides use
  random-data-generator-kotlin's `rdg<T>()`.
- **Breaking, before 1.0.0, changes generated objects:** with a caller-owned `Random`
  (`GeneratorConfig.Builder.random`) or a `randomFactory` and no seed, object generation reseeds a `@Randomizer`
  generator that a seed would reseed (a `Seedable` one, or a built-in such as `UuidGenerator`, `FirstNameGenerator`
  or `EmailGenerator`) for every object, with a seed drawn from the sequence the object's other members draw from,
  just before the generator first gives the member's value. Such a member kept the unseeded source of its own
  constructor and took other values on every launch, while the other members repeated; now
  `random(new Random(42))` repeats them too. That draw shifts the later values of the shared sequence: the members
  generated after it and every later object take other values than before, in such a configuration only. A
  `@Randomizer` that cannot be reseeded, or that is not used, as on an `Optional` member, draws nothing, and seeded,
  unseeded and `secureRandom()` configurations keep their values.
- **Breaking, before 1.0.0, changes generated objects:** a `@Randomizer` on a field that a constructor argument
  fills now gives that argument, where the class is compiled with `-parameters` or a construction adapter names
  the parameter, and the field is the one the parameter initializes (the nearest field with its name and declared
  type, as for Bean Validation). It was
  ignored, and the argument was generated as an unannotated one. Only objects with such a field change: with a seed
  their other members keep their values, and with a caller-owned `Random` the later values of the sequence shift.

- **Changes generated objects, before 1.0.0:** a `LocalDate`, `Year` or `YearMonth` under `@Past`,
  `@PastOrPresent`, `@Future` or `@FutureOrPresent` spreads over the ten years before or after the clock, as an
  `Instant` or a `LocalDateTime` under the same constraint does. It was always the day, year or month next to the
  clock, so every object of a seed had the same date there, and two constrained `LocalDate`s named `createdAt` and
  `updatedAt` were always equal; in `RELAXED` mode they are now out of order in about half of the objects, as
  `Instant`s already were. The offset is the one the other types already draw, in days, years or months, and like
  theirs it does not read `objectDateRange`. With a seed, no other member draws differently; with a caller-owned
  `Random` the later values shift where the date is an element of a `Set` or a map key. A sibling that the coherence
  pass derives from the date follows it: `age` beside `birthDate`, and an unconstrained `updatedAt` or `createdAt`
  beside a constrained one.
- **Changes generated objects, before 1.0.0:** a `BigDecimal` bounded by `@DecimalMin`, `@DecimalMax`, `@Min`,
  `@Max`, `@Positive` or a similar constraint keeps the scale of its bounds, at least two decimal places:
  `@DecimalMin("0.01") @DecimalMax("99999.99")` gives `41893.27` where it gave eighteen places. It keeps a third or
  later place only where two would round onto an exclusive bound. A decimal `String` takes the same value without
  trailing zeros, so a `@Size` on it must fit its bounds written to their scale: `@Size(min = 10)` beside
  `@DecimalMax("99999.99")` now fails, and `@Size(max = 12)`, which failed, works. The value is the one drawn
  before, rounded. With a seed, no other member draws differently; with a caller-owned `Random` the later values
  shift where the decimal is an element of a `Set`, a map key or a patterned `String`. A sibling that the coherence
  pass derives from it follows the new value: `price`, `amount` and `balance` beside one another, by a cent.
- **Changes generated objects, before 1.0.0:** the email the coherence pass derives from a generated object's
  `firstName` and `lastName` (or `fullName`), and the domain it derives from `companyName`, romanize the names as
  `EmailGenerator` does: Jérôme Dufour gives `jerome.dufour@…` and, in a German locale, Jürgen Groß gives
  `juergen.gross@…`. Letters outside ASCII were dropped (`jrme.dufour@…`). Russian, Ukrainian, Bulgarian and Greek
  names, of which every letter was dropped, now derive an email and a company domain at all
  (`lyubomir.vlasov@…`). A name in a script that is not transliterated, such as Japanese, leaves the generated
  email as it is.
- **Breaking for Kotlin source, before 1.0.0:** the package `io.github.frikit.rdg.generator.failure` is
  `@NullMarked`, as every other exported package is. Kotlin and null-checked Java now read the components of
  `GenerationFailureContext` and `GenerationFailureDiagnostic` and the parameter of
  `GenerationFailureListener.onFailure` as non-null, except `ownerType` and `declaredType`, which stay `@Nullable`;
  they were platform types, so Kotlin accepted a `null` path that the constructor rejects.
- **Breaking for Kotlin source, before 1.0.0:** the optional components of three option records are `@Nullable`:
  `gender` and `nationality` of `FullNameGenerator.NameOptions`, `words` of `SentenceGenerator.SentenceOptions` and
  `sentences` of `ParagraphGenerator.ParagraphOptions`. `null` leaves the choice to the generator, as it always did,
  and null-marked code can now pass it; Kotlin reads the four accessors as nullable.
- **Breaking, before 1.0.0:** the random source set last on a `GeneratorConfig.Builder` wins. `seed(long)`,
  `seed(String)`, `random(Random)`, `randomFactory(Supplier)` and `secureRandom()` each replace the source set
  before, on the same builder or in the configuration that `toBuilder()` copied, so `config.toBuilder().seed(7L)`
  and `config.toBuilder().random(source)` work for any configuration. `build()` threw
  `IllegalStateException: Configure only one random source` for two sources and no longer does;
  `secureRandom(false)` turns secure mode off and leaves another source alone.
- **Changes seeded output, before 1.0.0:** `GeneratorProfile.applyTo(config)` keeps the random source of the
  configuration it is given. `STRICT.applyTo` and `FAST.applyTo` replaced a seed with `1` and `0`, and threw for a
  configuration with a caller-owned `Random`, a random factory or `secureRandom()`; they now set their seed only
  where the configuration has no source, so a seeded configuration gives the values of its own seed with the
  profile's ranges. `createConfig()` and `applyToBuilder(builder)` set the profile's seed as before, which now
  replaces a source set earlier on the builder. `GeneratorProfile` constants no longer have class bodies.
- **Breaking, before 1.0.0, changes seeded schemas:** a seeded `Schema` derives every value's stream from the
  seed, the record index and the column, whether or not its configuration has a portable recipe. A configuration
  with an object rule, an exclusion, a subtype mapping, a module or its own `DataRegistryContext` has no recipe,
  and its schemas drew every column from one shared sequence: a setting that has nothing to do with schemas moved
  every value, and a column more moved the others. Such a schema now gives the values its seed gives without
  those settings, from the same data: `seed(42)` with `objectExcludeField("ghost")` gives a `person.first_name`
  column named `name` the value `Grace` where it gave `Victor`. Schemas of a configuration with a recipe keep
  their values, apart from nested objects (next entry).
- **Breaking, before 1.0.0, changes seeded schemas:** each member of a nested object in a seeded schema draws from
  a stream of its own, derived from one draw of its object's stream and the member's name. That covers the members
  of `Field.nested(...)`, the keys of a map in a `Field.template(...)` payload, and the properties of an object
  that `SchemaParser` reads. The members shared their object's stream and drew in the order of their map, so
  `Field.nested(Map.of(...))` gave other values on each JVM run, and another order or a member more moved the
  others. Seeded values inside such objects change: `seed(42)` gives the nested `address.city` column `Birmingham`
  where it gave `Sunnyvale`. Columns that are no object keep their values, and so do schemas without a seed or
  with a caller-owned `Random`, whose members still draw in the order of their map. An object keeps its members in
  that order, so pass a `LinkedHashMap` where the order of the keys matters.
- **Breaking, before 1.0.0:** `Schema` rejects a field name that holds a line break (`\n` or `\r`) with
  `IllegalArgumentException` when it is built, with or without a seed, and `SchemaParser` rejects such a root
  property. The name worked in an unseeded schema and failed in a seeded one on its first record, with a
  `SchemaGenerationException` about a stream identity. `SchemaProjection` columns, which name no stream, are
  unchanged.
- **Breaking, before 1.0.0:** `GenerationRecipe.parse` rejects a `locale` that is no well-formed BCP 47 language
  tag, such as `en_US` for `en-US`, with an `IllegalArgumentException` that names the key. It read such a tag as
  far as it could, which for `en_US` is the root locale, so the recipe replayed in another locale than it named. A
  `clock-instant`, a `clock-zone`, or an `object.date-min` or `object.date-max` setting that cannot be read fails
  the same way, from `parse` or from `toGeneratorConfig`; each failed with a `DateTimeException`, which neither
  method documents. A recipe whose lines end with a carriage return and a line feed, as an editor or a checkout on
  Windows leaves them, is now read; it was rejected with `Unsupported format: rdg-recipe`.
- **Breaking, before 1.0.0:** `getGenerationRecipe()` returns no recipe for a seeded configuration whose locale its
  language tag, which a recipe records, does not read back as an equal `Locale`: `new Locale("no", "NO", "NY")`,
  whose tag is `nn-NO`, or a locale whose language or region is no well-formed subtag, such as
  `new Locale("en_US")` or `new Locale("en", "USA")`. Its recipe replayed in another locale. The configuration
  generates the values it did, and a failure report of it prints no recipe.
- **Breaking, before 1.0.0:** `SchemaParser` rejects, with the schema path, a supported keyword whose value has
  the wrong type, where it ignored the keyword and generated unconstrained values: a `minimum` or `maximum` that
  is no number (`"minimum": "1000"`), an `exclusiveMinimum` or `exclusiveMaximum` that is neither a number nor a
  boolean, a `pattern` that is no string, a `nullable` that is no boolean, and a JSON `null` for the `type`
  (`"type": null` generated a string). A bound that is `NaN` or infinite fails with the same message and path; it
  failed with a `NumberFormatException` that named neither.
- **Breaking, before 1.0.0:** `SchemaParser` rejects a document that nests more than 100 schemas one inside
  another, the root among them, and a `const` or `enum` value nested more than 100 maps, lists, sets, arrays or
  Optionals deep, or that holds itself, with an `IllegalArgumentException` that gives the path. A document nested
  without end, as one from outside can be, ended in a `StackOverflowError`, at a depth that follows the thread's
  stack size (about 3,000 schemas on a default main thread, about 300 with a 256 KB stack).
- A schema that `SchemaParser` reads gives every record its own copy of a `const` or `enum` value that is a map,
  a list, a set or an array, copied at every depth, and keeps a copy of its own from the time it is parsed. It
  gave every record the value of the schema document itself, so clearing a generated list emptied the `const` of
  the document and of every later record, past the `minItems` it was checked against, and a change to the
  document after parsing changed the records. The copies are a `LinkedHashMap`, an `ArrayList`, a `LinkedHashSet`
  or an array of the same type, so a record no longer holds the `TreeMap` or the unmodifiable `List.of` that the
  document held. Other values are given as they are, and an `enum` draws the members it drew.
- **Breaking, before 1.0.0:** `Field` and `FieldLookup` build the provider behind a built-in reference, or behind
  a module's, when that reference is first bound or resolved, where the constructor built every one of them. A
  configuration with an isolated `DataRegistryContext`, or one that holds only some vocabularies, could build no
  `Field` and so parse no schema, not even one of constants: `new Field(config)` and `SchemaParser.fromJsonSchema`
  failed with `Locale en_US is not supported`. Now `bind(...)` or `resolve(...)` of a reference whose provider
  cannot be built fails, with the provider's exception, and the other references work. A module's provider
  factory is called when its reference is first bound, not for every `Field`. Seeded and unseeded values are
  unchanged. With a `randomFactory`, the factory is called only for the providers a schema binds, in the order
  they are first bound, where every `Field` called it for all of them in catalog order; a factory whose sources
  depend on the order of its calls gives a schema other values.
- `Schema.toJsonSchema()` writes the `policy` of a reference's `x-rdg-safety` metadata with `setting` before
  `selected` on every run. The two keys came out in an order that changed from one JVM run to the next, so an
  exported schema document did not compare equal to a stored one.
- The JSON Schema of a record member whose type has a lower-bounded wildcard, such as `List<? super Integer>`,
  exports items of any type (`{}`), where it exported `{"type": "integer"}`: a `List<Object>` of strings is a
  value of that type, and the exported schema rejected it. An upper bound, as in `List<? extends Number>`, still
  gives the items' type. This is the schema of a module's `ProviderSchemaProjection.Builder.record(...)`.
- The YAML writer writes a number with an exponent with a fraction and a signed exponent: `1.0E+7` for the
  `double` it wrote as `1.0E7`, and `1.0E+3` for the `BigDecimal` it wrote as `1E+3`. A YAML 1.1 parser, such as
  Ruby's, read the old forms as strings; both YAML versions read the new ones as numbers. Numbers without an
  exponent, strings, and the other formats are written as before.
- **Breaking, before 1.0.0:** the TOML writer of `Schema` and of `SchemaProjection` leaves out a field, and a
  member of a nested object, whose value is `null` (or an empty `Optional`), which is how TOML writes an absent
  value. It rejected every `null` with `IllegalArgumentException`, so `toToml` failed for a record of
  `finance.payment_info` with about four seeds in ten. A `null` inside an array is still rejected, now with
  `TOML does not support null values in arrays; a null field or member is left out`.
- `SchemaValueProvider.withSample(provider, sample)` and `Field.constant(value)` declare their value
  `@Nullable`. Both always took `null`, whose schema is `{"type": "null"}`, but the null-marked package declared
  them non-null, so a Kotlin caller, or a Java caller checked by NullAway, could not pass it.
- **Changes returned values, before 1.0.0:** `FibonacciGenerator.generateSequence(from, tillNumber)` returns every
  Fibonacci number between its two inclusive bounds: `generateSequence(5, 100)` gives `[5, 8, 13, 21, 34, 55, 89]`
  and `generateSequence(4, 14)` gives `[5, 8, 13]`. For a `from` above one it returned `from` alone, a Fibonacci
  number or not (`[5]`, `[4]`), and for a negative `from` it began with that negative number. A range that starts at
  zero or one, and `generateSequence()`, give what they gave. The method draws nothing, so no seeded value changes.
- **Changes seeded values, before 1.0.0:** `ColorGenerator.generateGrayscale(ColorFormat.HSL)` and
  `generateGrayscale(ColorFormat.HSLA)` return a gray: for seed 42, `hsl(0,0%,73%)` and `hsla(0,0%,73%,0.055)`, the
  gray that `RGB` and `RGBA` write as `rgb(186,186,186)` and `rgba(186,186,186,0.055)`. The lightness is the gray
  level as a share of 255 in whole percent. They returned a random colour, `hsl(3,4%,89%)` and
  `hsla(3,4%,89%,0.309)` for that seed, from three more draws that the gray did not use. Every seeded value of
  these two calls changes, and so does each later value of the same generator, which now follows one draw (`HSL`)
  or two (`HSLA`) where it followed four or five; with a caller-owned `Random`, every later value of the shared
  sequence shifts by those draws. The other formats, `generateGrayscale()` and `generate(ColorFormat)` keep their
  values.
- **Changes seeded values, before 1.0.0:** `DateGenerator.generateTimestamp()` and `generateUnixTime()`, and the
  `datetime.timestamp` provider that calls them, give midnight UTC of the generated date. They converted the date
  in the zone of the configured clock, which by default is the JVM's default time zone, so one seed gave another
  timestamp on each machine: seed 42 gave `798249600` in UTC, `798274800` in `America/Los_Angeles` and
  `798228900` in `Asia/Kathmandu`, and now gives `798249600` in all of them. The values are those a UTC clock
  gave before, from `0` to `4133894400` in steps of one day; under a clock in another zone each value moves by
  that zone's offset. The dates themselves are unchanged.
- **Changes seeded values, before 1.0.0:** `DateGenerator.past(n)` and `future(n)` count both ends of their range
  from the configured clock's day: `past(n)` is in [today - n, yesterday] and `future(n)` in [tomorrow, today + n],
  so `past(1)` is always yesterday, `future(1)` always tomorrow, and `future(7)` one of the next seven days. They
  counted the far end from yesterday and from tomorrow, and so reached one day further than the limit: `past(1)`
  gave the day before yesterday in half of its draws, and `future(7)` one of eight days. `past()` and `future()`
  follow, as `past(3650)` and `future(3650)`. Every seeded value of the four methods changes, as the range they
  draw from is one day shorter: with seed 42 on 2026-06-04 the first `future(7)` is `2026-06-09` where it was
  `2026-06-12`, and the first `past(7)` is `2026-06-01` where it was `2026-06-03`. A limit of one draws nothing, so
  the values after a `past(1)` or `future(1)` of the same generator, or of the caller-owned `Random` it draws from,
  move up by one draw. `n` below one is rejected as before.
- **Breaking, before 1.0.0:** `new DateGenerator(min, max)` rejects a missing bound with a `NullPointerException`
  and a `min` after `max` with an `IllegalArgumentException` that names both dates. A reversed range failed only
  at the first `generate()`, with `bound must be positive`, a `null` `max` failed there with no message, and a
  `null` `min` silently gave a generator without a range. `DateGenerator.generateWithDay(day)` rejects a day outside 1
  to 31 with an `IllegalArgumentException`; a day above 31 was accepted and gave the month's last day, and a day
  below 1 failed with a `DateTimeException`. Its documentation now says what it always did for 29, 30 and 31 in a
  shorter month, which is to give the month's last day, and the class documentation lists the methods the range of
  `new DateGenerator(min, max)` applies to (`generate()` and the methods that give its date in another form) and
  those that do not read it (`generateWithYear`, `generateWithMonth`, `generateWithDay`, `generateYear`,
  `generateMonth`, `generateMonthName`, `past`, `future`, `between`). No seeded value changes.
- **Changes seeded values, before 1.0.0:** a generated `ProductInfo` is of one product. `CommerceGenerator.generateProductInfo()`
  draws one adjective, one material and one product, writes the name and the description from them and gives that
  material as `material`: for seed 42 in `en_US`, a `ProductInfoGenerator` gives `Sleek Steel Table`,
  `Sleek Table in black.` and `Steel`.
  The name, the description and the material were three separate draws, so the record named one product,
  described another and listed a material that was not the one in the name: `Premium Cotton Shoes` beside
  `A Sleek Shoes in silver.`. The description, the category and, where it differed, the material of every seeded
  `ProductInfo` change, with the `product` of each `OrderInfo`. With a seed, the name, the UPC and the ISBN keep
  their values, and so do the other members of an `OrderInfo`. With a caller-owned `Random`, which the parts of a
  record share, a `ProductInfo` takes three draws fewer, so the values drawn after it shift: its UPC and ISBN, the
  rest of an `OrderInfo`, and every later record.
- **Changes seeded values, before 1.0.0:** the English product description has no article:
  `CommerceGenerator.generateProductDescription()` gives `Rustic Keyboard in red.` where it gave
  `A Rustic Keyboard in red.`, which read `A Ergonomic Keyboard` and `A Sleek Shoes` for other draws. The format
  of `rdg/commerce/formats/default.txt` is `{adjective} {product} in {color}.`; it serves `en_US` and every locale
  without a commerce format of its own, and `CommerceDataProvider.getProductDescriptionFormat()` returns it. The
  words drawn are the same, and the formats of the other locales are unchanged.
- **Changes seeded values, before 1.0.0:** `OrderInfoGenerator` places an order in the two years before the
  configured clock's day: `OrderInfo.orderedOn` is from the same day two years earlier to yesterday, in the clock's
  zone. It was any day from 1970 to 2100, whatever the clock, so more than half of the orders, and of the shipments,
  invoices and payments built on them, were in the future, including ones whose status said they had happened. With
  seed 42 and a clock on 2026-06-15 the first two orders are dated `2024-09-18` and `2024-10-06`. The dates that
  `ShipmentInfoGenerator`, `InvoiceInfoGenerator` and `PaymentInfoGenerator` derive from it keep their rules
  (shipped up to two days after the order, issued up to four days after it, and so on), so they follow it, and a
  few of them, such as a delivery date, can fall after the clock's day. Every seeded `orderedOn` changes, with the
  derived dates of those records. With a seed, their other members keep their values; with a caller-owned
  `Random` the order date takes one draw where it took three, so the values drawn after it shift. The order date
  now follows the clock, so fix it with `GeneratorConfig.Builder.clock` when a seed must give the same dates on
  another day.
- **Changes returned values, before 1.0.0:** `TimezoneGenerator.localeZones()` iterates in a fixed order, the order `generate()` picks from:
  `America/New_York`, `America/Chicago`, `America/Denver` and `America/Los_Angeles` for the United States. Its
  order changed from one run of the JVM to the next, so the first zone of the set, or the set printed, differed
  between runs. It still returns an unmodifiable `Set` of the same zones, and no generated value changes.
- **Changes seeded values, before 1.0.0:** `CommerceGenerator.generatePrice(min, max)` and
  `DurationGenerator.between(min, max)` stay within their bounds. `generatePrice` rounds a bound with more than two
  decimal places inward, the lower one up and the upper one down to a whole cent, before it draws, and rejects a
  range that then holds no cent: `generatePrice(1.005, 1.014)` always gives `1.01`, and `[1.234, 1.236]` fails with
  an `IllegalArgumentException`. It rounded only the drawn price, which could leave the range: `[1.005, 1.006]` gave
  `1.01`, above the maximum, and `[0.001, 0.002]` gave `0.00`. `between` rounds a bound with a fraction of a second
  inward to whole seconds, and rejects a range that then holds no whole second: `between(1.5 s, 3.9 s)` gives 2 or
  3 seconds, and `[1.5 s, 1.9 s]` fails. It truncated both bounds, so `between(1.5 s, 1.9 s)` gave one second,
  below the minimum. Bounds of whole cents, and of whole seconds, keep their seeded values, as do
  `generatePrice()`, `generate()` and `betweenSeconds`; seeded values change only for a price bound with more than
  two decimal places and a duration `min` with a fraction of a second. A duration range that now holds a single
  second, such as `[5.9 s, 6.1 s]`, gives it without drawing, so the values after it from the same generator, or
  from the caller-owned `Random` it draws from, move up by one draw.
- `new UtilDateGenerator(min, max)` and `new SqlTimestampGenerator(min, max)` reject a range that holds a day
  outside the epoch milliseconds a `long` can hold (from `-292275055-05-17` to `+292278994-08-16`) with an
  `IllegalArgumentException` that names the range. `(LocalDate.MIN, LocalDate.MAX)` was accepted and failed at
  the first `generate()` with `ArithmeticException: long overflow`. `new YearGenerator(minYear, maxYear)` rejects a
  year outside `Year.MIN_VALUE` to `Year.MAX_VALUE` in the same way; `(Integer.MIN_VALUE, Integer.MAX_VALUE)` failed
  at the first `generate()` with `bound must be greater than origin`. Ranges that worked keep their seeded values.
- **Changes seeded values, before 1.0.0:** an `HttpFixture` whose response HTTP sends without content has an empty
  `responseBody`: the response to a `HEAD` request, and a 1xx, `204 No Content` or `304 Not Modified` response.
  `HttpFixtureGenerator` gave every fixture a body for its content type, such as `id,status\n6153,ok\n` with
  `HEAD HTTP/1.0 204 No Content` for the fourth fixture of seed 42, and the `HttpFixture` record rejected an empty
  body, so no fixture of these cases could be written by hand either. The record now accepts an empty body and
  still rejects a blank one. Only the bodies of such fixtures change: their other values, and every value of the
  other fixtures, are the ones the seed gave. `HttpFixtureGenerator.isBodyCompatible` is unchanged, and so is false
  for an empty body.
- **Changes generated objects, before 1.0.0:** a class built through its constructor keeps the argument that the
  constructor stored in a mutable field, and the field is not generated a second time. It was generated again
  whenever it held its type's default, so a generated `false`, `0` or `null` got a second draw: a `boolean`
  filled through the constructor was `true` for three seeds in four, and `objectNullProbability(p)` left such a
  field `null` with probability `p²`. A field that a parameter initialized (the nearest field with the
  parameter's name and declared type, as for Bean Validation; the class is compiled with `-parameters`) now
  keeps a generated default too, so the `boolean` is `true` for half of the seeds and the probability is `p`.
  It is still generated after construction with `objectOverrideDefaultInitialization(true)`, by an override that
  targets the field and did not give the argument, such as a field predicate override, and where the constructor
  left it at its default although the argument was not. Only such fields change, and only for the seeds whose
  argument is the default: with a seed the other members keep their values, and with a caller-owned `Random` the
  later values of the sequence shift. Records, final fields and classes that a construction adapter builds were
  never generated twice. `ObjectFaker.followConstructorArguments()` follows the same rule: a `null` argument stays
  in its field, where a nested rule then builds the parent. An argument that a cycle leaves `null` or empty, as
  for a type already being generated, stays so too.
- **Changes generated objects, before 1.0.0:** with `objectIgnoreErrors(true)`, a type override that fails for
  the root object (it throws, or returns `null` or a value of another type) fails generation with the contextual
  `ObjectGenerationException`, after the failure listener has been told. `generate()` returned `null` there,
  against its non-null contract, and `generateList` put the `null` in its list. The setting still passes over a
  member: one whose own class is generated with a failing type override stays `null`, as before. The generation
  report has no entry for the failed root, as without the setting.
- **Changes generated objects, before 1.0.0:** a class that extends a JDK class, such as an exception, a `Thread`
  or an `EventObject`, is generated and populated. Its own fields and those of its other superclasses are filled,
  and the fields that the JDK class declares are left as the constructor set them; an `ObjectFaker` leaves them out
  of its paths, includes and strict check too, where `include` failed to open them, and a by-name override that
  names one, such as `objectOverride(Changed.class, "source", ...)` for an `EventObject`, matches no member and
  is rejected as a misspelled name is. Generation failed with a
  `REFLECTION` error that asked for `opens java.lang to io.github.frikit.rdg;`, a clause that no module
  descriptor can add; a class that a construction adapter builds was already generated so. A root that is itself
  a JDK class, such as `String`, `LocalDate` or `Thread`, now fails with `UNSUPPORTED_TYPE` context and a message
  that points to `Generators` and to a type override (`objectOverride`), where it named that clause. A JDK class
  here is one that the bootstrap class loader defines, as the classes of `java.base` are: a class of another JDK
  module, such as `java.sql.Timestamp`, still gets the `opens` message. Classes that were generated before keep
  their seeded values.
- **Changes generated objects, before 1.0.0:** a unique value (`objectUniqueField`, or a default name such as
  `id`) that was taken for an object that could not be built is given back. When a constructor threw, or a later
  member failed, the values that the object and its members had taken stayed taken although no object held them,
  so a small domain ran out early: in the next `generate()` of the same generator, or the next nested object after
  one that `objectIgnoreErrors(true)` left `null`, a requested name failed with no unique value left, a default
  name ran out and repeated sooner, or another value was taken. Such a value is now free again. A failed `generate()` gives back everything it took; `populate` of an existing
  instance, which holds what it was given, gives back only the values of the nested objects that failed. Objects
  that are generated without a failure keep their seeded values.
- **Changes generated objects, before 1.0.0:** numbers at the edge of their Bean Validation bounds.
  - A `float` or `Float` under `@DecimalMin` or `@DecimalMax` is compared with the bound as the `double` it is,
    as Hibernate Validator compares it, where the bound was compared with the float's shortest decimal form. Under
    `@DecimalMax("0.1")` a generated `0.1f`, which is `0.10000000149011612`, broke the constraint; the range now
    ends at the float below. Bounds that hold no `float`, such as `@DecimalMin("0.1") @DecimalMax("0.1")`, fail as
    a constraint conflict. Seeded values change for a `float` whose decimal bound is not exactly a `float`: the
    end of its range moves by one float, and the values drawn across the range with it. A bound that is a float,
    such as `0.5` or a whole number, and every `double`, give the values they gave.
  - A member declared as `Number` whose bounds hold no whole number, such as `@DecimalMin("0.1")
    @DecimalMax("0.2")`, or none in the `long` range, is a `BigDecimal` within them; generation failed with a
    constraint conflict. Where the bounds hold a `long` it is still that `Long`, with the value it had.
  - A `long`, `Long` or `Number` with a lower bound and no upper one, as under `@Positive`, `@PositiveOrZero` or
    `@Min`, can be `Long.MAX_VALUE`, which was never drawn, so `@Min(Long.MAX_VALUE - 1)` has its two values.
    Seeded values stay as they were for a minimum from `Long.MIN_VALUE` up to `-2` and from `0` up, except the
    draws at the very top of the range, about `min + 1` in 2^63 for a positive minimum; they change for a minimum
    of exactly `-1` and for the few values of a minimum near `Long.MAX_VALUE`.
- **Changes generated objects, before 1.0.0:** Bean Validation constraints that one member declares in more than
  one place, or in a place that was not read, all apply, as a validator checks them.
  - A field and its getter that both declare a constraint of the same type are both met: `@Size(min = 2)` on the
    field and `@Size(max = 3)` on the getter give two or three characters, where only the field's was read. The
    same holds for `@Min`, `@Max`, `@DecimalMin`, `@DecimalMax`, `@Email` and `@Pattern`, for the getters of a
    class and of the interfaces it implements, and for a constraint repeated on one declaration, such as two
    `@Size`, of which none was read.
  - A getter that a subclass declares for a field it inherits constrains that field in objects of the subclass,
    and the argument of the subclass's constructor that fills it.
  - A constraint on a type argument of a getter's return type, as in `List<@Email String> getContacts()`,
    constrains the elements of the field, where the field's own type declares none.
  - The constraints on the parameters of a record's explicit canonical constructor are met, and those on their
    type arguments.

  Only members with such declarations change, and their seeded values with them. A constructor parameter of a
  class still keeps its own constraint of a type in place of the field's.
- An `ObjectFaker` path that passes through a generic member follows the type that the member's type argument
  names, as generation does. With `record Box<T>(T payload)` and `record Envelope(Box<Address> box)`,
  `ruleFor("box.payload.city", ...)`, the same path as a `PropertyPath`, and `ignore`, `include` and the context
  and dependent rules on it reach `Address.city`; registering the path failed with `Unknown field 'city' on
  java.lang.Object`. A parent that such a rule builds where generation left it `null` is generated with its
  type arguments, so a `Box<Address>` gets an `Address` payload. Seeded output is unchanged.
- **Breaking, before 1.0.0:** `GenerationFailureCategory` has two new reasons, `CONSTRAINT_CONFLICT` and
  `UNIQUENESS_EXHAUSTED`, and three failures of object generation that reported `UNSUPPORTED_TYPE` report them
  instead. `CONSTRAINT_CONFLICT` is for constraints that leave no value to generate (`Unsatisfiable constraints
  at …`) and for a required member that `objectMaxDepth` would leave `null`. `UNIQUENESS_EXHAUSTED` is for a
  unique field whose values ran out, whether generation, the coherence pass or an `ObjectFaker` rule gave the
  value. `UNSUPPORTED_TYPE` is left for a declared type that nothing generates. A `generationFailureListener` can
  now tell the three apart without reading the message; an exhaustive `switch` over the enum needs the two new
  cases.
- **Changes generated objects, before 1.0.0:** a cycle in a generated object graph is cut one way. A member whose
  type is already being generated on its path is left `null`, whatever its constraints, and a collection, array,
  map or optional of such a type is left empty, whatever `@Size` or `@NotEmpty` it declares. The root counts as
  being generated, so a member of the root's own type is `null` where the first one used to be generated, and for
  `Order { List<Line> lines }` and `Line { Order order }` every line is generated with a `null` order, where the
  first line used to hold a second, empty order and the later lines shared it. No generated object is used twice:
  a member no longer takes an object that an earlier member or element of the same type finished, so the members
  of a list no longer point at each other. The cut comes before `objectMaxDepth` is asked, so a required member
  of a type that is being generated no longer fails at the limit, and a `Queue`, `Deque` or sorted set of such a
  type is empty where it failed with `COLLECTION_INSERTION`. A class mapped with `objectSubtype` counts as being
  generated as its own type, as a sealed type's choice does. A collection or map class that holds elements of
  its own type, such as `class Tree extends ArrayList<Tree>`, is generated empty where it overflowed the stack,
  in `ObjectFaker.assertConfigurationIsValid()` too. Objects without a cycle keep their values. An `ObjectFaker`
  root rule no longer reaches a nested object of the root's own type, since generation builds none; it still
  reaches one that a nested rule builds.
- **Changes generated objects, before 1.0.0:** a field name that is unique only by default (`id`, `email`,
  `emailAddress`, `username`, `userHandle`, `uuid`, `guid` and their semantic aliases) no longer fails generation
  when its values run out. It stays unique while `objectUniquenessMaxAttempts` draws still find a new value; then
  it takes the last value drawn, and that generator stops checking the field, so it repeats from then on. An
  email that the coherence pass derives takes numbers while they last and then the derived email without one. A
  long run, such as some hundred thousand generated users, or the fourth object of a class with an enum `id` of
  three constants, now finishes with repeated values where it threw `Could not generate a unique value`. A name
  requested with `objectUniqueField` or `objectUniqueFields` still fails when its values run out, but a semantic
  alias of a requested name, such as `enabled` for `objectUniqueField("active")`, now repeats as a default name
  does: only the requested name itself fails. Values generated before a field runs out are unchanged.
- **Changes generated objects, before 1.0.0:** `objectNullProbability` now applies to a member with a semantic
  name. A `String email`, `firstName`, `city`, `Long id` or any other member that a semantic field name
  generates is left `null` with the configured probability, as a member without such a name is, and the
  coherence pass leaves a member that the probability left `null` as it is, instead of deriving a value for it.
  With `objectNullProbability(1.0)` every nullable member is `null`; before, every member with a semantic name
  kept a value. The members that were never `null` this way still are not: a primitive,
  a required member, one with an override, a `@Randomizer` or a constraint that gives its value, an `Optional`
  and the elements of a collection. A seeded configuration with a null probability above zero takes other
  values, because each semantic member now draws the decision; one with the default of zero is unchanged.
- An override that throws while it generates a member now fails with an `ObjectGenerationException` that names
  the member, as a `@Randomizer` that throws already did: `Could not generate the override at 'Order.status'`,
  with the override's exception as its cause and a `GenerationFailureContext` of category `CUSTOM_GENERATOR`.
  Before, the override's own exception reached the caller of a root object's member without a path,
  `objectIgnoreErrors(true)` did not pass over it and the `generationFailureListener` was not told, while the
  same override inside a nested object failed the whole nested object as `REFLECTION` at the member that holds
  it. Now `objectIgnoreErrors(true)` leaves that one member at its default and generates the rest. This holds
  for a type, field, predicate and contextual override, an override of an element type, of the class chosen for
  a sealed member, and an `ObjectFaker` rule. A `@FakeRange` that holds no value of its member's type, such as
  `@FakeRange(min = 5, max = 5) int` or `@FakeRange(min = 0, max = 0) double`, fails the same way with
  `Could not apply @FakeRange at` the member's path, where it threw a bare `IllegalArgumentException`, for a
  `double` or `float` one that said only `bound must be greater than origin`. **Changes the exception a caller
  catches:** code that caught the override's own exception type now finds it as the cause.
- **Changes generated objects, before 1.0.0:** a by-name override, `objectOverride(ownerType, name, generator)`
  or its contextual form, now reaches a field that a superclass of `ownerType` declares, on objects of `ownerType`
  and its subclasses only. `objectOverride(Admin.class, "id", ...)` sets the `id` that `User` declares on every
  `Admin`, where it was ignored. Configurations that worked keep their values: an override registered for the
  declaring class still comes first, then a predicate override that matches the field; the override of the class
  nearest the generated one comes next, and a type override after it. A name that is also a parameter of the
  subclass's own constructor stays that parameter's override.
- **Breaking, before 1.0.0:** a by-name override whose name matches no member of its owner type, such as
  `objectOverride(User.class, "nmae", ...)`, now fails with an `IllegalArgumentException` that names the type and
  the name, when generation first builds an object of that type or of a subclass and before any of its members is
  generated. It was accepted and never used. A member is a field the type declares or inherits, a record
  component or a constructor parameter, by name or as `constructorArg<index>`, and `name[]`, `name.key` and
  `name.value` name its elements. The failure is a configuration error, which `objectIgnoreErrors(true)` does not
  pass over, also for a nested type. An override for a type that generation never builds is not checked, nor is
  one for a type that a construction adapter builds, such as a Kotlin class.
- **Breaking, before 1.0.0:** a `@Fake` or `@FakeRange` that cannot give its member a value now fails with
  `Could not apply @Fake at` or `Could not apply @FakeRange at` the member's path, category `CUSTOM_GENERATOR`,
  instead of being ignored: `@Fake("nonsense")`, `@Fake("email") int`, `@Fake("email")` on an `Optional`, a `List`
  or an array, and `@FakeRange` on a `String` or a `BigDecimal`. `objectIgnoreErrors(true)` leaves the member at its
  default. An override of the member still comes first, and in `STRICT` mode a semantic field name still wins, so
  the annotation is then not asked.
- **Changes generated objects, before 1.0.0:** `ObjectGenerationSemanticMode.STRUCTURAL_ONLY` now honours `@Fake`,
  which is an explicit annotation rather than a field-name semantic: `@Fake("email") String contact` is an email
  address there too, where it was structural text. Its generators are built only for a type with a `@Fake`, from a
  seed derived by name, so the values of a type without one are unchanged.
- A `Collection<T>` or `Iterable<T>` member is now generated as a mutable `ArrayList`, and a `java.util.Locale` and
  a `java.util.Currency` member have built-in generators: a locale is one of the supported locales
  (`SupportedLocale`), a currency one of the configured locale. Each of these failed as an unsupported type
  before. The `strict()` diagnostics of `ObjectFaker` follow the elements of a `Collection` or `Iterable` member as
  they do a list's. Their values come from a source derived by name, so the other members of a seeded object keep theirs.
  The cause of an unsupported-type failure now names the override that would give the member a value, such as
  `objectOverride(Order.class, "attachment", generator)` or `objectOverride(File.class, generator)`.
- **Changes generated objects, before 1.0.0:** a member declared as `List<T>` is now a mutable `ArrayList` and one
  declared as `Map<K, V>` a mutable `LinkedHashMap`, as a `Set<T>` member already was a `LinkedHashSet`. They were
  unmodifiable views, so a test that added to them threw `UnsupportedOperationException`. The elements and their
  order are unchanged.
- **Changes generated objects, before 1.0.0:** a sealed member with type arguments, such as `Answer<Integer>`, no
  longer takes a permitted class whose own arguments for the sealed type differ, such as
  `Words implements Answer<String>`, whose value made reading the member throw `ClassCastException`. A class
  that passes on its own type variable or implements the raw type still counts, and a bounded wildcard takes a
  class within its bound. Such a member that left a class out draws from fewer classes, so its value for a seed changes; a
  member where every class matches is unchanged. A member that no permitted class matches fails as an
  unsupported type at its path.
- **Breaking, before 1.0.0:** a sorted set, a sorted map or a `PriorityQueue` of elements that are not
  `Comparable` is ordered by the elements' `toString()` only where that text is the same in every run: a JDK type,
  or a record that keeps the `toString()` Java generates, whose components are primitives, enums, JDK types or such
  records. A record that holds an array, whose text holds the array's identity hash code, and a class or record
  that writes its own `toString()` now fail as an unsupported type at the member's path, where the same seed could
  give a different order before. Orders that were already the same in every run are unchanged.
- **Changes generated objects, before 1.0.0:** generation no longer breaks three declared constraints. An
  `Optional<@NotNull T>` member, or one with any other constraint that requires its content, is never drawn
  empty, as Bean Validation reads empty content as `null`; with a positive `objectOptionalEmptyProbability` such a
  member draws one number fewer, so the members after it may change. A constraint on the optional itself, such as
  `@NotNull Optional<String>`, keeps the empty draw. A required enum with no constants fails as a
  `CONSTRAINT_CONFLICT` instead of being left `null`. A concrete sorted set, such as a `ConcurrentSkipListSet`,
  whose order treats two generated elements as equal is topped up in that order, so it holds its size and its
  `@Size(min)`, or fails as a `CONSTRAINT_CONFLICT`; it held fewer elements before. Other sets draw as before.
- A generic member whose type argument uses a type variable of its owner inside a parameterized type, such as
  `Grow<List<T>> inner` in a `record Grow<T>`, now takes the owner's binding there too, so inside a `Grow<String>`
  it is a `Grow<List<String>>`. It failed below the first level before, with `Could not generate nested value` for
  the variable.

### Removed

- **Breaking, before 1.0.0:** `objectPoolSize`, which sized the reuse of finished objects that is gone:
  `GeneratorConfig.Builder.objectPoolSize`, `GeneratorConfig.getObjectPoolSize`,
  `GeneratorConfig.DEFAULT_OBJECT_POOL_SIZE` and the recipe line `setting.object.pool-size`. A recipe that an
  earlier build wrote carries the line, and is rejected at replay with `Unsupported recipe setting`.

- **Breaking, before 1.0.0:** the four seeding settings that only replayed kRandom 3.x output. Their `true`
  default is now the only behaviour: convenience methods advance their child stream, Gaussian draws use
  `StrictMath`, object generation reseeds the built-in `@Randomizer` generators that a seed can reset, and the
  German locales write the street before the house number. Removed: `GeneratorConfig.Builder`
  `advancingConvenienceStreams`, `strictMathGaussian`, `objectReseedBuiltInRandomizers` and
  `germanStreetLayout`, and the getters `GeneratorConfig.isAdvancingConvenienceStreams`, `isStrictMathGaussian`,
  `isObjectReseedBuiltInRandomizers` and `isGermanStreetLayout`.
- **Breaking, before 1.0.0:** `ChildStreamPolicy`, `GeneratorConfig.Builder.childStreamPolicy` and
  `GeneratorConfig.getChildStreamPolicy`. `forChildStream` always derives a named child stream from a seeded
  configuration, as the `INDEPENDENT` default did.
- **Breaking, before 1.0.0:** the safety-policy label, which nothing read: `GeneratorConfig.Builder.safetyPolicy`,
  `GeneratorConfig.getSafetyPolicy`, `GenerationRecipe.Builder.safetyPolicy`, `GenerationRecipe.getSafetyPolicy`
  and `GenerationRecipe.LEGACY_UNCLASSIFIED_SAFETY_POLICY`. The typed safety policies stay.
- **Breaking, before 1.0.0:** the recipe lines `safety-policy`, `setting.child-stream-policy`,
  `setting.advancing-convenience-streams`, `setting.gaussian.strict-math`,
  `setting.object.reseed-built-in-randomizers` and `setting.address.german-street-layout`. A recipe that carries
  a `safety-policy` line is rejected when parsed, and one that carries any of the settings is rejected at replay
  with `Unsupported recipe setting`. Removing these settings, `ChildStreamPolicy` and the label leaves the default
  seeded output as it was.
- **Breaking, before 1.0.0, changes seeded objects:** `ObjectFieldStreamPolicy`,
  `GeneratorConfig.Builder.objectFieldStreamPolicy`, `GeneratorConfig.getObjectFieldStreamPolicy` and the recipe
  line `setting.object.field-stream-policy`. Every seeded object generation now does what `INDEPENDENT` did: each
  member draws from its own stream, derived by name from the seed, even when the configuration has custom rules,
  exclusions or modules, and the seed of each provider-backed semantic generator, such as the one for `email`, is
  derived from its key instead of drawn in registry order. So a module that registers a semantic provider no longer
  shifts the other members, and an `ObjectFaker` root `ruleFor` no longer changes the other seeded members. Seeded
  generated objects take other values: in the default `RELAXED` and in `STRICT` semantic mode for every seeded
  configuration, and in `STRUCTURAL_ONLY` mode for one without a portable recipe. Generators, `RandomDataGenerator`
  methods and schemas keep their values. An unseeded configuration, or one with a caller-owned `Random`, still
  draws its members from one shared sequence. Since the derivation changes, a recipe is now `rdg-recipe/v3`; a `v2`
  recipe is rejected as unsupported, and one that carries `setting.object.field-stream-policy` is rejected at
  replay with `Unsupported recipe setting`. A seeded configuration with custom rules, exclusions or modules now
  derives a stream for each member, which is slower than one shared sequence; the last measurement, made on
  kRandom 2.3.0 and not on this library, is the
  [kRandom 2.3.0 benchmark record](docs/benchmarks/2.3.0/README.md). The generation report names such a member's seed
  source `DERIVED_STREAM` where it said `EXPLICIT_SEED`.
- **Breaking, before 1.0.0:** public types and members that only the library itself used. The built-in national
  ID providers are package-private, except `UsNationalIdProvider`, `EsNationalIdProvider` and
  `BrNationalIdProvider`, which keep their public format options; for any other locale,
  `DataRegistryContext.globalDefault().provider(Vocabulary.NATIONAL_ID, locale)` returns the built-in provider.
  `finance.CurrencyDetails`, which no generator returned, is removed, and `user.LocaleTextResourceLoader` moves to
  the unexported `io.github.frikit.rdg.internal` package. Package-private: `GeneratorConfig.isRestoredFromRecipe`
  (a generation report's `SeedSource.RECIPE` says the same), `FixtureRuleKind.isRegisteredOnObjectFaker`, and the
  constructors,
  the `random` field and the `validate` method of `AbstractBoundedGenerator`, which only the numeric generators in
  `io.github.frikit.rdg.generator.base` extend. `DataRegistryContext.Builder`, `CharGenerator.Builder` and
  `StringGenerator.Builder` have private constructors (their `builder()` methods create them), and the nested
  `Builder` of the package-private `ObjectGeneratorConfig` is no longer declared public. Seeded output is unchanged.
- **Breaking, before 1.0.0:** the static `isRegistered(Locale)` of the 41 built-in registries (the 40
  `*DataRegistry` classes and `NationalIdRegistry`). The registries keep `forLocale` and `registeredKeys`, and
  `DataRegistryContext.globalDefault().isRegistered(Vocabulary.X, locale)` gives the same answer.
- **Breaking, before 1.0.0:** `GenerationRecipe.builder()` and the whole `GenerationRecipe.Builder` are
  package-private. A recipe comes from `GeneratorConfig.getGenerationRecipe()` or from its text with
  `GenerationRecipe.parse`, and `toGeneratorConfig()` replays either. Seeded output is unchanged.
- **Breaking, before 1.0.0:** the object engine's lookups on `GeneratorConfig`, which take a type, a field or a
  name and apply the engine's rules: `getObjectTypeOverride`, `getObjectFieldOverride`,
  `getObjectContextualTypeOverride`, `getObjectContextualFieldOverride`, `getObjectFieldPredicateOverride`,
  `getObjectContextualFieldPredicateOverride`, `shouldObjectExclude` and `isObjectFieldNameExcluded` are
  package-private. The `GeneratorConfig.Builder` methods that set the overrides and exclusions stay, and object
  generation applies them as before. Seeded output is unchanged.
- **Breaking, before 1.0.0:** `GeneratorConfig.getExtensionRegistry()` is package-private, and the type it
  returned, `extension.ExtensionRegistry` (kRandom's `KRandomExtensionRegistry`), moves to the unexported
  `io.github.frikit.rdg.internal` package. Modules are still installed with `GeneratorConfig.Builder.install` and
  resolved, with the same collision checks, when the configuration is built. Seeded output is unchanged.
- **Breaking, before 1.0.0:** the `get…()` methods that drew a new random value on every call, as if they were
  properties. Removed, use the `generate…()` method that gave the same value: `DomainGenerator.getTLD`
  (`generateTld`), `CreditCardGenerator.getCvv` (`generateCvv`) and `getExpirationDate` (`generateExpiration`),
  `CurrencyGenerator.getName`, `getSymbol` and `getNumericCode`, with or without a `Locale`
  (`generateCurrencyName`, `generateCurrencySymbol` and `generateCurrencyNumericCode`, with the same parameters),
  `EmailGenerator.getFreeEmailProvider` (`generateFreeEmailDomain`), and `UrlGenerator.getProtocol`
  (`generateProtocol`) and `getQueryString` (`generateQuery`). Renamed, as they had no such twin:
  `DomainGenerator.getPopularTLD` is `generatePopularTld`, `CardExpirationGenerator.getMonth` and `getYear`, with
  all their overloads, are `generateMonth` and `generateYear` with the same parameters, and `UrlGenerator.getPath` is
  `generatePath`, and `MbtiGenerator.withNickname`, which drew a value but read like a configuring method, is
  `generateWithNickname`. `DomainGenerator.getLocaleTLD`, which returns the locale's TLD without drawing, is
  `getLocaleTld`. Every remaining method draws as before, so seeded output is unchanged.

### Fixed

- `RegexGenerator` kept the parse of every pattern it had ever seen for the life of the JVM, so a process that
  builds patterns from data (`TextFormatProvider.regexify`, a JSON Schema `pattern`, `@Pattern`) grew without
  limit. It now keeps the 1,024 patterns used most recently and parses an older one again when it comes back.
  Generated values are unchanged.
- **Changes seeded output, before 1.0.0:** `BigDecimalGenerator` and `Generators.ofBigDecimal(min, max)` returned
  values outside a bound that has more decimal places than the scale: [0.005, 0.015] at scale 2 gave `0.00`,
  [-0.015, -0.005] gave `0.00` and [1.999, 2.001] gave `1.99`. Such a bound is now rounded into the range, `min` up
  and `max` down, so those ranges give `0.01`, `-0.01` and `2.00`. A range that holds no value of the scale, such
  as [1.001, 1.009] at scale 2, which gave `1.00`, is rejected with an `IllegalArgumentException`. Seeded values
  change only for a range with a positive `min` or a negative `max` that is finer than the scale.
- An `ExtensionModule`'s `configure()` ran again for every configuration derived from the one that installed it:
  each `toBuilder().build()`, `snapshotClock()`, child stream and `RandomDataGenerator` method, and each value of a
  seeded schema. It now runs when the configuration that installs the module is built, and again only when
  another module is installed on a copy; a copy with the same modules keeps what they contributed. Generated
  values are unchanged. The `GeneratorConfig` class Javadoc said that no callback runs while a configuration is
  built or copied, and now names this one.
- **Changes seeded output, before 1.0.0:** `NaturalNumberGenerator.excluding(...)` returned a generator with a
  fresh unseeded `Random`, so `Generators.ofNaturalNumber(0, 1000, seeded).excluding(5)` gave other values on
  every run and ignored a caller-owned `Random`. The generator it returns now keeps the seed of the
  configuration or of the last `reseed(long)` and starts at that seed, and keeps the random source of an unseeded
  configuration, as `DoubleGenerator.withPrecision` does. A seeded generator with exclusions gives the seed's
  values, drawing again where one is excluded.
- `PrimeGenerator.generate(min, max)` ignored its arguments and drew from the range given to the constructor, so
  `generate(17, 18)` could return 2 and `generate(20, 10)` did not throw. It now returns a prime of
  `[min, max)`, throws `IllegalArgumentException` for `min >= max` and `IllegalStateException` for a range without
  a prime, as the constructor does. `generate()` gives the same seeded values as before. The sieve now crosses out
  only the range itself, so `new PrimeGenerator(2_000_000_000, 2_000_001_000)` no longer allocates an array of two
  billion entries, and a range ending near `Integer.MAX_VALUE` no longer fails.
- **Changes seeded output, before 1.0.0:** the financial terms of `fi_FI`, `hr_HR`, `ko_KR`, `ru_RU` and `sv_SE`
  listed one term twice (`Velka`, `Kapital`, `부채`, `Капитал` and `Skuld`), so `FinancialTermGenerator` drew it twice
  as often as any other. The second copy is removed and no term is added, so these five locales have 11 terms where
  the others have 12, and a seed picks other terms there. The Vietnamese surname `Tặng` is now stored in Unicode
  normalization form C, as every other entry is; it was a decomposed spelling of the same name. A test checks every
  bundled data file for a repeated entry and for a line outside form C.
- **Changes seeded output, before 1.0.0:** `UsernameGenerator` dropped the combining marks of a name, which in
  Devanagari and Thai are its vowel signs and tone marks, so a username spelt another word than the name it came
  from: seed 42 in `hi_IN` gave `भबनरज553` from the surname `बनर्जी`. It now keeps them and gives `भबनर्जी553`. Of the
  built-in locales `hi_IN` and `th_TH` change, and with them what is built on a username there: `SocialHandleGenerator`,
  `SocialProfileGenerator`, `AvatarUrlGenerator`, `SimpleProfileGenerator` and `ProfileGenerator`. No random draw is
  added or removed.
- `SlugGenerator.slugify(String)` treated every letter outside `a` to `z` as a separator, so `Héllo Wörld Ünï` gave
  `h-llo-w-rld-n`. A Latin letter is now written in ASCII, which gives `hello-world-uni`: it loses its diacritics, and
  `ß`, `æ`, `œ`, `ø`, `ł`, `đ`, `ð`, `þ` and `ı` become `ss`, `ae`, `oe`, `o`, `l`, `d`, `d`, `th` and `i`. Letters of
  other scripts still separate words, and a text without a Latin letter or a digit still gives `n-a`. The slugs of
  `generate()` are ASCII words and do not change.
- `EmailGenerator`, `CompanyEmailGenerator` and `ContactInfoGenerator` joined a first and a last name into a local
  part of any length, so names registered through a `DataRegistryContext` could give an address whose local part
  passed the 64 characters of RFC 5321, which Hibernate Validator's `@Email` rejects. The local part is now cut to
  64 characters, and a `.` or `_` that the cut leaves at its end is dropped. The built-in names are shorter than
  that, so no seeded value of a built-in locale changes.
- **Changes seeded output, before 1.0.0:** five identifiers drew parts of their value from ranges their formats do
  not use. Each now draws from the public list its format names, and a seed gives other values:
  - `AbaRoutingGenerator` began a routing number with any two digits. It now begins with a prefix the Federal Reserve
    uses: 00 to 12, 21 to 32, 61 to 72, or 80. The prefix is one draw where it was two, so every later digit moves:
    seed 42 gave `038405583` and gives `623840553`. `BankInfoGenerator` carries the same number.
  - `EinGenerator` drew a prefix from 01 to 99, of which 16 are not assigned. It now draws one of the 83 prefixes the
    IRS lists; the seven digits after it stay: seed 42 gave `63-7392763` and gives `46-7392763`.
  - `VinGenerator` drew the model year, position 10, from the whole VIN alphabet. It now draws one of the 30 year
    codes, which leave out `U`, `Z` and `0`; the check digit follows: seed 42 gave `6S7FDW0C6UM61ACMS` and gives
    `6S7FDW0C83M61ACMS`.
  - `IsbnGenerator` gave ISBN-13 values that begin `9790`, the prefix of music numbers (ISMN). After `979` it now
    draws 1 to 9, so those of its values that begin `979` change, and with them `CommerceGenerator.generateIsbn13()`
    and the product payloads; values that begin `978` do not: seed 42 gave `9790860039135` and gives `9796860039137`.
  - `AwsGenerator.s3Bucket()` could end a bucket name in a hyphen or put two hyphens together, which Amazon S3
    refuses or reserves. A name now matches `[a-z0-9]+(-[a-z0-9]+)*`: seed 42 gave `slj4o2bz-` and gives `alj4o2bz5`.
- **Changes seeded output, before 1.0.0:** three formats of `PhoneNumberGenerator` and `PostalCodeGenerator` gave
  values their country's rules do not allow. The draws are the same in number, so only the values named change:
  - An Italian landline with a three-digit area code was formatted with an eleventh digit that its unformatted form
    does not have: under seed 42, `070 0294 8884` becomes `070 294 8884`, the digits of `0702948884`. Two-digit area
    codes (`02`, `06`) and mobile numbers do not change.
  - A Japanese landline with a three-digit area code had eleven digits, one more than a fixed-line number has. Its
    exchange code now has three digits, and four after a two-digit area code, so every landline has ten: under seed
    42, `075-3970-7525` becomes `075-370-7525`. Landlines of `03`, `04` and `06`, and mobile numbers, do not change.
  - A UK postcode whose outward code ends in a letter drew that letter from the letters of the inward code. It now
    draws one the position allows: `ABCDEFGHJKPSTUW` in third place (`A9A`) and `ABEHMNPRVWXY` in fourth (`AA9A`).
    Under seed 42, `WC0E 6SE` becomes `WC0R 6SE`; the other four layouts do not change.
- **Changes seeded output, before 1.0.0:** for a locale without a country and without postal places, such as `it`,
  `AddressInfoGenerator` drew the country's name and its code separately, so an address could name Uganda with the
  code `GL`. It now draws one ISO 3166-1 country for each address: `AddressInfo.countryAbbr()` is its code and
  `AddressInfo.country()` its name in the locale's language, as the JDK gives it, which seed 42 in `it` gives as
  `Isole Åland` and `AX`. `StreetAddressGenerator.generateFullAddress()` names the country the same way. The name
  no longer comes from the locale's country list (`Vocabulary.COUNTRY`), so a registered list does not name it, and
  an address draws one number for its country where `AddressInfoGenerator` drew two. Locales with a country, and
  those that resolve postal places, such as `en` and `de`, do not change.
- **Changes seeded output, before 1.0.0:** three network values described a client or an address that does not exist:
  - `UserAgentGenerator.generate()` drew the system, the engine and the browser apart, so it could give Safari for
    iPhone on Windows. It now draws one of 11 complete user agents in which they go together: Chrome and Edge on
    Windows, macOS and Linux, Firefox on Windows and Linux, Chrome on Android, and Safari on macOS and iOS. One draw
    replaces three: under seed 42 a user agent of Mobile Safari on Windows becomes
    `Mozilla/5.0 (X11; Linux x86_64; rv:123.0) Gecko/20100101 Firefox/123.0`. The browser-specific methods do not
    change.
  - Under `NetworkSafetyPolicy.REALISTIC_UNCLASSIFIED`, `IPv4Generator.generate()` drew the first octet from 0 to 223,
    which takes in `0.0.0.0/8` ("this network") and the loopback block `127.0.0.0/8`. It now leaves both out, so
    every realistic first octet moves while the other octets stay: under seed 42, `218.13.174.12` becomes
    `15.13.174.12`, and `IPGenerator` follows. `generatePublic()` no longer gives the shared address space
    `100.64.0.0/10` of carrier-grade NAT (RFC 6598); only its addresses that begin `100.` change. The default policy
    does not change.
  - `ProfileGenerator` took a profile's website from `UrlGenerator.generate()`, whose schemes include `ftp`, `ws` and
    `wss`. A website is now an `http` or `https` URL, with its scheme from a stream of its own and its domain as before:
    under seed 42 in the realistic policy, `wss://easylabs.com` becomes `http://easylabs.com`.
- Arguments that gave a malformed value or failed deep inside a generator are now rejected with an
  `IllegalArgumentException` that names the argument. No seeded value of a valid argument changes:
  - `DomainGenerator.generate(String tld)` rejects a blank TLD and one that begins with a dot, which gave `digital.`
    and `digital..com`.
  - `UrlGenerator.generate(String protocol)` rejects a blank scheme under every network safety policy; under
    `REALISTIC_UNCLASSIFIED` it gave `://wave.us`.
  - `MoneyGenerator.generate(double)`, `generate(Locale, double)`, `generatePrice(double)`,
    `generatePrice(Locale, double)`, `generateDollar(double)` and `generateEuro(double)` reject a maximum that is NaN
    or infinite, which gave `NaN` or `$∞`.
  - `WordGenerator.generate(int)`, `generateByLength(int)`, `generateWords(int)`, `generateWords(int, int)` and
    `WordGenerator.WordOptions` accept at most 1,000,000 syllables, characters or words, and `DiceGenerator.roll(int)`
    and `rollSum(int)` at most 1,000,000 rolls. Larger requests ended in a `NegativeArraySizeException` or an
    `OutOfMemoryError`.
- `CreditCardGenerator.isValidLuhn(String)` returned `true` for any digit string whose Luhn sum is a multiple of
  10, such as `"0"` or `"18"`. It now also requires the 12 to 19 digits a card number has, spaces aside, so shorter
  and longer strings are `false`. Every number the generator gives has 13 to 16 digits and still passes.
- A recipe written by a named-module consumer names the release that wrote it. On the module path
  `GenerationRecipe.currentLibraryVersion()`, and so the `library-version` line of every recipe, was `development`,
  because a class of a named module has no manifest version. The module descriptor of the jar now carries the
  version (`io.github.frikit.rdg@<version>`), and the library reads it there first. On the class path the version
  comes from the manifest, as before.
- A named module that requires only `io.github.frikit.rdg` can use the values of `SqlDateGenerator`,
  `SqlTimeGenerator` and `SqlTimestampGenerator`: the module now declares `requires transitive java.sql`. Calling
  a method of the returned `java.sql.Date`, `Time` or `Timestamp` did not compile, with "package java.sql is
  declared in module java.sql, but module … does not read it", unless the consumer required `java.sql` itself.

[Unreleased]: https://github.com/frikit/random-data-generator-core/compare/v0.2.0...HEAD
[0.2.0]: https://github.com/frikit/random-data-generator-core/compare/v0.1.0...v0.2.0
[0.1.0]: https://github.com/frikit/random-data-generator-core/releases/tag/v0.1.0
