# Versioning policy

random-data-generator-core publishes `io.github.frikit:random-data-generator-core` and
`io.github.frikit:random-data-generator-bom` with `MAJOR.MINOR.PATCH` version numbers and follows
[Semantic Versioning](https://semver.org/spec/v2.0.0.html) from its first release, 1.0.0:

- A **major** release, such as 2.0.0, is the only kind that removes public API, changes it incompatibly, or
  raises the minimum Java version.
- A **minor** release, such as 1.1.0, adds features and keeps existing public API and behavior compatible.
- A **patch** release, such as 1.0.1, only fixes bugs.

Until 1.0.0 nothing is promised: the API and seeded output may change in any commit. The language and framework
repositories (`random-data-generator-java`, `-kotlin` and `-scala`) version their own modules and state which core
versions they support.

The public API is:

- the public types and members in the packages that `random-data-generator-core` exports from its
  `module-info.java`;
- the recipe format, `rdg-recipe/v3`, so a release replays a recipe that an earlier release of its major line
  wrote;
- the `fnv1a64-v1` string-seed derivation.

Packages that `random-data-generator-core` does not export are internal and can change in any release.

An incompatible change includes one that keeps every JVM signature but stops Kotlin source from compiling.
Widening the bound of a class's type parameter, such as from `Object` to `@Nullable Object`, is one: Kotlin reads a
star projection of the class, such as `ContextualGenerator<*>`, through that bound, so a value read from it becomes
`Any?`, and code that reads it as `Any` no longer compiles. Compiled code is unaffected, as it calls the same
methods and gets the same values, but only a major release makes such a change.

Public API is deprecated in a minor release before a major release removes it: the deprecation names its
replacement, and the [changelog](CHANGELOG.md) lists it. Only the latest release is maintained, and fixes are not
backported to earlier ones.

No stable release exists yet; the first will be `1.0.0`.
The repository development line is `1.0.0-SNAPSHOT`.

## Determinism

Within a release, the same seed and configuration always produce the same output (see the `fnv1a64-v1` string-seed
derivation contract). A configuration with a caller-owned `Random` (`GeneratorConfig.Builder.random`), or with a
`randomFactory` whose sources repeat, is covered too: the same caller sequence and configuration give the same
values, including the `@Randomizer` members of generated objects whose generator a seed reseeds (see the
`Randomizer` Javadoc). A randomizer that controls its own randomness, such as a custom one that is not `Seedable`,
repeats with neither a seed nor a caller's sequence. An unseeded or `secureRandom()` configuration has no sequence
to repeat. Within a major release line, minor and patch releases keep that output the same, with one exception:
a release may change output that breaks a documented contract, such as a value that fails its own Bean Validation
constraints or a string that does not match the format its schema names. With a caller-owned `Random` every value
is drawn from the one sequence, so such a fix also changes the values drawn after the ones it fixes. The changelog
lists every such change under Fixed, with the values it affects. A new generator, option, or setting leaves existing output
unchanged unless you opt in. Tests that assert exact generated values should still pin both the library version and
the seed.

Your classes are part of the configuration of a generated object: each member draws from a stream named by the
binary name of the class that declares it, package included, and by the member's name. Renaming a class or a
member, or moving a class to another package, therefore changes the seeded values of its members, in the same
release and with the same seed.

The core starts from kRandom 4.1.0. A seed gives generators and `RandomDataGenerator` methods the same values as
there, but not generated objects: object generation derives every member's stream and every semantic provider's
seed by name, so seeded objects can take other values than in kRandom 4.1.0. The [changelog](CHANGELOG.md) lists the
change.

A seed fixes random-data-generator's own draws, not the Java runtime under them:

- Values that read the runtime's time-zone or locale data follow its TZDB and CLDR versions, such as the zone IDs
  that `ZoneIdGenerator` draws from, the offsets of zoned values, and the amounts that `MoneyGenerator` formats. A
  `GenerationRecipe` records neither version, so another JDK can change these values for the same recipe.
- `NormalDistributionGenerator` draws with `StrictMath`, which gives the same bits everywhere.
- A generator whose random source is a `SecureRandom`, from `GeneratorConfig.Builder.secureRandom()` or one that you
  supply, has no sequence to replay: `Seedable.reseed(long)` adds the seed to the `SecureRandom`'s state, as
  `SecureRandom.setSeed` does, rather than restarting it.

## Platform requirements

| Module | Requirement |
|:---|:---|
| All modules | Java 17 or later |

Every module runs on Java 17, and every release of a major line keeps it there: the build compiles `core` with
`--release 17` against the Java 17 API, its Gradle module metadata declares Java 17 (`org.gradle.jvm.version`), and
CI runs its tests on Java 17. Building random-data-generator-core itself needs JDK 21 or later.

## Where to look

- [CHANGELOG.md](CHANGELOG.md) — per-release notes (Keep a Changelog format).
- [GitHub Releases](https://github.com/frikit/random-data-generator-core/releases) and
  [Maven Central](https://central.sonatype.com/artifact/io.github.frikit/random-data-generator-core) — published
  versions.
