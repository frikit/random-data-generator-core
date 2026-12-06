# Architecture

A map of the code for contributors who are about to change it. It names the types that matter and
where they live, so you can find the closest existing example before you write anything. Short paths
such as `generator/RandomDataGenerator.java` are relative to `core/src/main/java/io/github/frikit/rdg/`; paths
that start with a module name are relative to the repository root.

## Modules

| Module | Artifact | Role |
| --- | --- | --- |
| `core` | `random-data-generator-core` | Everything that generates data. The integration repositories only adapt it. |
| `bom` | `random-data-generator-bom` | Version alignment only; no jar. |

The published modules are listed in `publishedModules` in `gradle.properties`. That list drives
publishing, SBOMs, the API check, coverage floors and the module-boundary check, so adding a module
means adding it there and to every list the build asserts against (see [testing](testing.md)).

Only `core` has a `module-info.java`. It exports every `io.github.frikit.rdg.generator.*` package
and does **not** export `io.github.frikit.rdg.internal`. The other jars carry an
`Automatic-Module-Name` set in `buildSrc/src/main/kotlin/rdg-publishing-conventions.gradle.kts`, and
`scripts/verify_module_boundaries.sh` rejects packages split across jars.

## Entry points

A user meets random-data-generator through one of these. All of them end in the same generators.

| Entry point | File | What it is |
| --- | --- | --- |
| `RandomDataGenerator` | `generator/RandomDataGenerator.java` | A session that returns plain values (`city()`, `intBetween(...)`). Created with `RandomDataGenerator.seeded("text")` or `RandomDataGenerator.of(config)`. Not thread-safe. |
| `Generators` | `generator/Generators.java` | The static factory catalog: `ofX()`, `ofX(Locale)`, `ofX(GeneratorConfig)` for every generator, plus `ofObject`, `ofSchema`, `ofProviderHub`, `forType` and `threadLocal`. |
| Fluent namespaces | `generator/namespace/*Generators.java` | `Generators.person()`, `.location()`, `.finance()` and others: the same factories grouped by domain, each holding a `GeneratorConfig`. |
| `Generator<T>` | `generator/Generator.java` | The functional interface every generator implements: `generate()` plus `generateList`, `stream`, `map` and `filter`. |

`FacadeNamespaceParityTest` checks that every namespace method has a matching `Generators` factory
(`x()` needs `ofX`, unless `FACADE_ALIASES` names another). It does not check the other way, so a new
factory needs its namespace method added by hand.

## Configuration

`GeneratorConfig` (`generator/GeneratorConfig.java`) is the immutable configuration every generator
takes in its constructor. Build it with `GeneratorConfig.builder()` or `toBuilder()`. It holds:

- the random source: a numeric or string seed, a caller's `Random` or factory, or `secureRandom()` (one
  only: the one set last on the builder replaces the others);
- locale, clock, charset, string and collection bounds;
- the `DataRegistryContext` that resolves locale data;
- safety policies, one per sensitive domain (network, payment cards, banking, national IDs and
  others). Most default to a test-safe or disabled value, so a generator for real-looking identifiers
  can throw until a policy enables it;
- object-engine settings and installed `ExtensionModule`s.

A generator calls `config.createRandom()` for its random source (a fresh `Random(seed)` when seeded),
reads locale data through `config.getRegistryContext()`, and gives each part of a composite value its
own stream with `config.forChildStream("name")`. `config.getGenerationRecipe()` serializes a seeded
configuration as a replayable recipe, or returns empty when the configuration cannot be replayed (for
example with a custom registry or modules).

`GeneratorProfile` offers ready-made builder templates; note that some of them set a fixed seed.
`applyTo(config)` keeps the random source of the configuration it is given and sets that seed only where
the configuration has none.

## Seeding

Determinism is the library's main promise; [determinism and compatibility](determinism-and-compatibility.md)
says what is guaranteed. The machinery:

| Piece | File | Role |
| --- | --- | --- |
| String seeds | `GeneratorConfig` (`STRING_SEED_DERIVATION`, `deriveSeed`) | `fnv1a64-splitmix64-v1`: FNV-1a 64 over the UTF-8 bytes, then the SplitMix64 finalizer. A numeric seed wins over a string seed. |
| Child streams | `GenerationRecipe.deriveChildSeed` | Derives a child seed from the parent seed's bytes and a stream name: FNV-1a 64, then the SplitMix64 finalizer. `forChildStream` uses it for every seeded child, and a child's children derive from its finalized seed. |
| Recipes | `generator/GenerationRecipe.java` | The line-oriented `rdg-recipe/v4` format: every setting needed to replay a run. |
| `internal.StreamSeeds` | `internal/StreamSeeds.java` | The one implementation of both derivations: the hash in steps, so `Schema` derives per-cell seeds without building strings, and `finish`, the finalizer that turns a hash into a seed. |
| `internal.Reseeding` | `internal/Reseeding.java` | A registry of package-private `reseedTo(long)` hooks, so `Schema` reuses one generator per column instead of building one per value. |
| `internal.ConfigAccess` | `internal/ConfigAccess.java` | A cheap seed-replacing copy of a configuration, whether it replays a recipe, the object engine's override and exclusion lookups, and the resolved modules, for other packages. |
| `Seedable` | `generator/Seedable.java` | The public reseed contract. |

`internal/StreamSeeds.java` is the only place that hashes or finalizes: `GeneratorConfig.deriveSeed`,
`GenerationRecipe.deriveChildSeed`, `Schema` and its nested members call it. A hash state from `start`, `fold` or
`foldDecimal` is never a seed; only `finish` makes one, exactly once. Changing any of it changes seeds and breaks
replay.

## Locale data

Locale-specific values (names, cities, streets, professions, vocabularies) come from text files, not
from code.

- **Files** live under `core/src/main/resources/rdg/`, one entry per line, UTF-8, `#` comments.
  `core/src/main/resources/rdg/README.md` states the naming rules and per-folder minimums.
- **`SupportedLocale`** (`generator/locale/SupportedLocale.java`) lists every built-in locale, native
  or curated fallback, and gives each its resource prefix (`resourcePrefix()`, such as `de_DE`). The
  order matters: a language-only lookup resolves to the first matching constant.
- **`Vocabulary`** (`generator/Vocabulary.java`) has one constant per dataset. It binds the provider
  interface, the global registry and a validator.
- **Providers and registries:** for each dataset there is an `XDataProvider` interface, a
  `BuiltInXDataProvider` that loads the files with `internal.LocaleTextResourceLoader`, and an
  `XDataRegistry` that registers a provider for each `SupportedLocale` in a static initializer.
- **`DataRegistryContext`** (`generator/DataRegistryContext.java`) resolves a provider for a locale:
  scoped exact locale, then global exact, then scoped language, then global language. Users add their
  own data per configuration with `LocaleDataBundle` or a verified `LocalDataPack`; there is no global
  registration.

A worked example to copy: `generator/location/CityGenerator.java` with `BuiltInCityDataProvider`,
`CityDataRegistry` and `Vocabulary.CITY`. For a small vocabulary, copy the address types in
`generator/location/AddressType*.java`. [Adding a generator](adding-a-generator.md) walks through
both.

## Generators

`generator/` is split by domain: `user`, `location`, `finance`, `network`, `datetime`, `text`,
`commerce`, `identifier` and more; `generator/base` holds primitive, numeric and regex generators.
A typical generator:

- is a `public final class` implementing `Generator<T>`;
- has constructors `()`, `(Locale)` and `(GeneratorConfig)`, the first two delegating to the third;
- keeps `config`, a `Random` from `config.createRandom()` and the data it needs;
- may register a `reseedTo` hook with `Reseeding` in a static initializer (`CityGenerator` does).

## Extension points and larger features

| Feature | Where | Notes |
| --- | --- | --- |
| Modules | `generator/extension/ExtensionModule.java` | Installed per configuration with `GeneratorConfig.Builder.install`; never discovered from the classpath. `internal.ExtensionRegistry` resolves them when the configuration is built and rejects name collisions. `configure` can run again when a configuration is copied, so keep it free of side effects. |
| Provider hub | `generator/provider/` | `ProviderHub` maps names to generators. `ProviderCatalog` is the source of truth for built-ins and generates `docs/reference/provider-catalog.md`. |
| Data packs | `generator/datapack/LocalDataPack.java` | Offline, checksum-verified local datasets; no network access. |
| Schema | `generator/schema/` | `Schema` generates records with a child stream per record and column, and writes JSONL, JSON, CSV, XML, SQL, YAML and TOML; `SchemaParser` reads JSON Schema and OpenAPI. |
| Object engine | `generator/object/` | `ObjectGenerator` fills records, classes and sealed types; `FieldGeneratorResolver` decides each field (overrides, `@Randomizer`, Bean Validation, semantic names), and with a seed gives each member and each semantic provider a stream derived by name; `SemanticFieldRegistry` maps field names such as `email` to generators. Kotlin constructors are handled by an adapter found through `ServiceLoader`. |
| Safety policies | `generator/network`, `generator/finance`, `generator/user`, `generator/location` | Each generator enforces its own policy, for example reserved IP ranges and `.test` domains by default. `ProviderSafetyMetadata` and `ProviderValidity` record the claims. |

## Integration repositories

The Jackson, JUnit and Spring Boot integrations live in `random-data-generator-java`, the Kotlin DSL and Kotest
in `random-data-generator-kotlin`, and the Scala API in `random-data-generator-scala`. They call only the
core's public API; the object engine finds the Kotlin constructor adapter through `ServiceLoader`
(`ObjectConstructionAdapter`).

## Things that surprise newcomers

- `RandomDataGenerator.intBetween` includes its upper bound; `Generators.ofInt(min, max)` excludes it.
- `RandomDataGenerator.seeded("42")` is a string seed, not the numeric seed `42`.
- The default charset is US-ASCII, and the default locale is `Locale.US`.
- Locale fallback differs by generator: some throw `UnsupportedOperationException` for a locale
  without data, others fall back to a bundled `default.txt`.
- Classes in `internal` are `public` so other packages can call them; JPMS hides them, the classpath
  does not. They are still not public API.
- Resource file names are not uniform across folders (`cities/de_DE_cities.txt` but
  `names/first_male/de_DE.txt`); follow the folder you are adding to.
