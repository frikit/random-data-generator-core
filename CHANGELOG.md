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
  material as `material`: for seed 42 in `en_US`, `Premium Cotton Shoes`, `Premium Shoes in blue.` and `Cotton`.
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
