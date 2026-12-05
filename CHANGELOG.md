# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [Unreleased]

### Changed

- random-data-generator-core starts from the kRandom 4.1.0 core (`io.github.frikit:krandom-core`), whose history
  is in the [kRandom changelog](https://github.com/frikit/krandom/blob/main/CHANGELOG.md). It is published as
  `io.github.frikit:random-data-generator-core` and `io.github.frikit:random-data-generator-bom`, and its Java
  package and JPMS module are `io.github.frikit.rdg` instead of `io.github.frikit.krandom`.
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
  manifest is `rdg-data-pack.properties`, a recipe's format is `rdg-recipe` (version `v3`, below), a schema export's
  safety extension is `x-rdg-safety`, and the system property that supplies a development build's library version
  is `rdg.version`. kRandom data packs and schema exports use the old names and need the new ones.
- A seed gives generators and `RandomDataGenerator` methods the same values as in kRandom 4.1.0: the seed
  derivation and stream keys are unchanged. Generated objects can take other values than in kRandom 4.1.0: object
  generation derives every member's stream and every semantic provider's seed by name (see `ObjectFieldStreamPolicy`
  under Removed), and a member's stream follows its owner's class name, which is in `io.github.frikit.rdg` for the
  library's own records (`AddressInfo`, `PersonInfo`, `PostalLocality`, `CountryCodes` and the other `*Info`
  records).
- A kRandom recipe (format `krandom-recipe`, any version) is rejected with a message that says it replays only
  with the kRandom release its `library-version` line names; it is not converted. An `rdg-recipe` of any version
  but `v3`, `v2` included, is rejected as unsupported.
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
  in its field, where a nested rule then builds the parent.
- **Changes generated objects, before 1.0.0:** with `objectIgnoreErrors(true)`, a type override that fails for
  the root object (it throws, or returns `null` or a value of another type) fails generation with the contextual
  `ObjectGenerationException`, after the failure listener has been told. `generate()` returned `null` there,
  against its non-null contract, and `generateList` put the `null` in its list. The setting still passes over a
  member: one whose own class is generated with a failing type override stays `null`, as before. The generation
  report has no entry for the failed root, as without the setting.
- **Changes generated objects, before 1.0.0:** a class that extends a JDK class, such as an exception, a `Thread`
  or an `EventObject`, is generated and populated. Its own fields and those of its other superclasses are filled,
  and the fields that the JDK class declares are left as the constructor set them; an `ObjectFaker` leaves them out
  of its paths, includes and strict check too, where `include` failed to open them. Generation failed with a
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
  so a small domain ran out early: the next `generate()` of the same generator, or the next nested object after
  one that `objectIgnoreErrors(true)` left `null`, failed with no unique value left or took another value. Such
  a value is now free again. A failed `generate()` gives back everything it took; `populate` of an existing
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

### Removed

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
  derives a stream for each member, which is slower than one shared sequence; the last measurement is the
  [2.3.0 benchmark record](docs/benchmarks/2.3.0/README.md). The generation report names such a member's seed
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

[Unreleased]: https://github.com/frikit/random-data-generator-core/commits/main
