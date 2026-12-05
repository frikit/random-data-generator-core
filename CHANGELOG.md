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

### Fixed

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

[Unreleased]: https://github.com/frikit/random-data-generator-core/commits/main
