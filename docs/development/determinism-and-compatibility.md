# Determinism and compatibility

random-data-generator makes two promises that most changes can break without a single test failing in the place
you edited: **seeded output stays the same**, and **public API stays compatible**. This guide says
what each promise covers, how changes break it by accident, and what to do when a change is meant to
alter it. The user-facing policy is [VERSIONING.md](../../VERSIONING.md); this guide is how to keep it.

## What is promised

- **Seeded output.** Within a release, the same seed and configuration always give the same values.
  Within a release line (a major line from 1.0.0, a `0.N` line before it), later releases keep those values,
  except to fix output that breaks a
  documented contract (a value that fails its own Bean Validation constraint, a string that does not
  match its declared format). Such a fix is listed under `Fixed` in the changelog with the values it
  affects. A new generator, option or setting leaves existing output unchanged unless the user opts in.
- **Caller-sequence output.** The same promise covers a configuration with a caller-owned `Random`
  (`GeneratorConfig.Builder.random`) or a `randomFactory` whose sources repeat: the same caller sequence
  and configuration give the same values, `@Randomizer` members of generated objects included, in every
  release of a release line. There is no seed to derive streams from. With a caller-owned `Random`, every
  member, and every generator built from the configuration, draws in turn from that one sequence: one more
  or one fewer draw, or a draw moved, changes every value drawn after it, later members and later objects
  included. A `randomFactory` gives each call of `createRandom()`, such as each generated object's members
  and each generator built from the configuration, a source of its own, so such a change moves the values
  drawn after it from the same source. Either is a change of output, under the same rules as a seeded one,
  and a contract fix lists those later values too.
- **Recipes.** A release replays a `rdg-recipe/v4` recipe that an earlier release of its release line
  wrote. `GenerationRecipe` is the format; `GeneratorConfig.getGenerationRecipe()` writes it.
- **String seeds and child streams.** `fnv1a64-splitmix64-v1`, the derivation of a seed from text, and the
  derivation of a child stream's seed from its parent's seed and name, which recipe version `v4` fixes, never
  change. Both are FNV-1a 64 followed by the SplitMix64 finalizer.
- **Public API.** The public types and members of the packages `random-data-generator-core` exports. The
  integration modules of the `-java`, `-kotlin` and `-scala` repositories define their own. A patch release,
  and from 1.0.0 a minor release, only adds. Removals and incompatible changes wait, before 1.0.0, for a `0.N`
  minor release, and from 1.0.0 for a major release, after a deprecation in a minor release that names the
  replacement.

Anything in `io.github.frikit.rdg.internal`, or otherwise not exported, can change freely.

## How seeded output changes by accident

A seeded generator is a sequence of draws from a `java.util.Random`, and so is everything a caller-owned
`Random` feeds. Anything that changes the number, order or meaning of those draws changes every value after
it. With a caller-owned `Random` that is every later value of the configuration, since nothing has a stream
of its own. The usual causes:

- **One more or one fewer draw.** A new branch that draws, a validation retry, a `filter` that now
  rejects a value, an early return that skips a draw.
- **Draws in a different order,** such as generating a field before another one it used to follow.
- **Changed data.** Adding, removing or reordering entries in an existing resource file under
  `core/src/main/resources/rdg/` changes which entry an index picks, for that locale and every
  locale that falls back to it.
- **Changed stream names.** A child stream's seed comes from its name
  (`GeneratorConfig.forChildStream`), so renaming a stream, or moving a draw from the parent stream to
  a child stream, changes values.
- **Unordered iteration.** Iterating a `HashMap` or `HashSet` while drawing makes the order depend on
  hashing. Use a `LinkedHashMap`, a sorted collection or a list.
- **Changed defaults.** A new default for any `GeneratorConfig.Builder` setting changes output for
  everyone who did not set it.
- **The derivation.** `internal/StreamSeeds.java` holds the hash and its finalizer, which
  `GeneratorConfig.deriveSeed`, `GenerationRecipe.deriveChildSeed` and `Schema` call. A change there changes
  seeds everywhere. A new place that derives a seed calls it too, and finalizes exactly once: a hash state
  handed out as a seed without `finish`, or finalized twice, gives other values than the recipe describes.

Some values depend on the Java runtime rather than on random-data-generator: time-zone and locale data (TZDB, CLDR).
`VERSIONING.md` documents these; do not try to pin them in tests. The catalog baseline below leaves them out.

## How to check that you changed nothing

1. **Before you edit,** find the tests that pin exact values for the code you are touching. Search
   for the generator's name together with a fixed seed (`seed(`, `seeded(`) or a caller-owned source
   (`random(new Random(`, `randomFactory(`) in `core/src/test/`. Typical pin tests are
   `StreetAddressPinsTest`, `GenerationRecipeGoldenStreamTest`, `SeededDefaultsPinsTest`,
   `ChildStreamsTest` and, for objects from a caller-owned `Random` or factory, `CallerOwnedRandomPinsTest`.
2. **If nothing pins it,** add a pin test first, on the unchanged code: generate a handful of values
   for two or three seeds (and two locales for locale data) and assert them exactly. See it pass on the
   unchanged code before you make the change; it then shows that the values held. For values that also
   depend on the Java runtime (formatted money, zoned times), build the expected string with the same
   runtime API instead of hard-coding it, as `MoneyGeneratorTest` does with its `shown(...)` helper.
3. **Run the oracles.** `ReseedAsBuiltTest` checks that a reseeded generator gives what a freshly
   built one gives; `SchemaFreshBuildOracleTest` checks the same for `Schema` columns. Both pick up new
   generators that register a reseed hook.
4. **The catalog baseline** catches what no pin test covers. `GeneratorCatalogSeededBaselineTest`
   sweeps the factories of `GeneratorCatalogEnvironmentTest` (every `Generators` factory that takes one
   `GeneratorConfig`, in six locales, seed 42 and a fixed clock) and draws the first three values of each
   `generate*()` method from a fresh generator. It compares one digest per factory, method and locale
   with `core/src/test/resources/rdg-baseline/catalog-fingerprints.txt` and fails with a count of
   the `changed:`, `missing:` and `new:` lines and the first 50 of them, each naming the `factory.method locale`. It leaves out the values that follow the runtime's TZDB or CLDR
   data, each listed in the test with its reason, and compares floating-point values by their bits.
   Regenerate the file only as [regenerating the catalog baseline](#regenerating-the-catalog-baseline)
   describes.
5. A pinned value that changes is a finding, not a test to update. Never edit an expected value to
   make a test pass unless the change is approved, as below.

## How to make an intended change

- **A contract fix** (the output was invalid): fix it, update the pins with the new values, and list
  it under `### Fixed` in the changelog with the generator, the affected values and an example.
- **An option of one generator** that the caller turns on explicitly, and that leaves the draws of
  everyone else alone: add a method that returns a new, configured generator, as
  `DoubleGenerator.withPrecision(int)` and `CnpjGenerator.withAlphanumericFormat()` do. Existing callers
  never call it, so their output cannot change, and no configuration or recipe change is needed. Pin
  that the default output is unchanged and test the new one.
- **A new behaviour across generators** that would change existing output: add it behind a new
  `GeneratorConfig.Builder` setting whose default keeps today's output. Then:
  - Record the setting in the recipe so replay keeps it, as an **optional** key whose absence means
    the old behaviour, the way `GenerationRecipe` reads `object.ignore-errors` with `applyBoolean`.
    `GenerationRecipe.toGeneratorConfig()` rejects a recipe that misses a required setting, so a new
    required key would stop every older recipe of the release line from replaying.
  - Pin both the off and the on values.
  - Tell the integration repositories (`-java`, `-kotlin`, `-scala`) about it, so each can expose it where its
    users configure the library, if the other settings of its kind are there.
  - Turning it on by default is a change of output, so only a major release does it, or before 1.0.0 a
    `0.N` minor release. Making it a
    required recipe key is a change of the recipe format, which only a new recipe version may do.
- **Data changes** to an existing dataset change output for that locale, so by the policy above they
  are a change of output. Ask before making one, unless it only fixes invalid entries.

### Regenerating the catalog baseline

`./gradlew :core:test --tests '*GeneratorCatalogSeededBaselineTest' -Prdg.baseline.write=true` rewrites
`core/src/test/resources/rdg-baseline/catalog-fingerprints.txt` from the current code instead of
comparing with it; the test then reports itself as skipped. Without the property the test only compares,
so the gate never rewrites the file. Regenerate only in one of three cases:

- **(a) Only `new:` lines.** A new factory, or a new `generate*()` method on an existing generator,
  adds lines and changes none, because every method draws from its own fresh generator. Regenerate in
  the pull request that adds it, and check that the diff of the file only adds lines.
- **(b) A reviewed seeded-output change.** A `changed:` or `missing:` line is a change of seeded output
  (a removed factory or method is one too), unless (c) applies: regenerate only once the change is
  approved and listed in the changelog with the values it affects, as above. Otherwise find the cause.
- **(c) A change of the test itself.** A new `RUNTIME_VALUES` exclusion gives `missing:` lines, a new
  `NAMES_THE_LOCALE_COUNTRY` mask gives `changed:` lines, and a change of the sweep can change any line:
  moving or renaming `GeneratorCatalogSweep.FixtureShape` changes the `object.generate` lines, because
  the object engine derives each member's stream from the owner class name. No seeded output changed, so
  there is no changelog entry; the pull request says why no seeded output changed.

Run it on the build's default JDK 21 toolchain, then review the diff of the file.

## Public API

`./gradlew checkApiCompatibility` (part of `check` and of the gate) compares the current build with the
release named by `apiBaselineVersion` in `gradle.properties`:

- the core jar, with japicmp, against the baseline jar from Maven Central;
- the module descriptor against the baseline's: the module name, every exported package and every
  `requires transitive` stay.

Additions pass; a removed or incompatibly changed declaration fails, one line per declaration. The
report is under `build/reports/api-compatibility/<module>/`. Before the first release there is no baseline
and the check compares nothing; `scripts/verify_api_compatibility_check.sh`, which the full gate runs, then
shows that it works, against a baseline it publishes to a temporary repository. The check does not see
everything:

- **Nullness and type arguments** are invisible to it. Removing `@Nullable` from a parameter, or
  narrowing a generic bound, can break callers without failing the check. Read the report's list of
  new and modified members and judge them yourself.
- **Kotlin source compatibility.** A change that keeps every JVM signature can still stop Kotlin
  source from compiling, for example widening a type parameter's bound to a nullable type, which
  changes what a star projection reads as. `VERSIONING.md` treats that as a breaking change.
- **Behaviour.** A method that keeps its signature but changes what it returns or throws is a change
  for users even though the check passes.

### Removing or changing API

1. From 1.0.0, deprecate it first in a minor release with `@Deprecated` and Javadoc that names the
   replacement, and list the deprecation in the changelog. Before 1.0.0 a `0.N` minor release may remove it
   without a deprecation first.
2. Remove it only in a major release, or before 1.0.0 in a `0.N` minor release. While `developmentVersion`
   is a major `N.0.0-SNAPSHOT`, every break that the release plan names goes into
   `<module>/api/accepted-breaks-N.0.txt`, and while it is a `0.N.0-SNAPSHOT`, into
   `<module>/api/accepted-breaks-0.N.txt`, exactly as the check prints it, in the same pull request. An
   unlisted break fails, and so does a listed break that no longer occurs. The
   [release runbook](../release-runbook.md#accepted-breaks) describes the files and how they are deleted
   after the release.
3. List the removal under `### Removed` in the changelog, and update the migration guide for that
   release under `docs/migration/`.

## Changelog

Every change a user can notice gets an entry under `## [Unreleased]` in `CHANGELOG.md`, in the section
that fits (`Added`, `Changed`, `Deprecated`, `Removed`, `Fixed`, `Security`). Write it for a user, not
for a reviewer: what they can now do or what changed for them, with the API names and, for output
changes, the values. Read a few existing entries first and match their style. Changes with no effect
on users (tests, build internals) need no entry, except dependency updates that reach users through the
published POMs.
