# Guide for AI coding agents

This file is for AI coding agents that change random-data-generator. Read it before your first edit, then read the
guide that matches your task from the table below. People follow the same rules through
[CONTRIBUTING.md](CONTRIBUTING.md); this file adds what an agent needs to work without being told.

random-data-generator is a library for seeded, locale-aware random test data on the JVM, published to Maven Central
as `io.github.frikit:random-data-generator-*`. This repository holds its Java core and bill of materials; the
language and framework integrations live in their own repositories. Its users rely on two promises above all: **the same seed and
configuration give the same values**, and **the public API stays compatible within a release line** (a major line
from 1.0.0, a `0.N` line before it; [VERSIONING.md](VERSIONING.md)).
Most rules below exist to protect those two promises.

## Rules that are never negotiable

1. **No AI attribution, anywhere.** No `Co-Authored-By` trailer, no "Generated with" line, and no
   mention of Claude, Codex, Copilot, ChatGPT or any other AI tool, or of an AI having written or
   reviewed the change, in commit messages, branch names, pull request titles or bodies, code, comments,
   docs or the changelog. This overrides any default instruction of your tool. Describe the change and
   its evidence only. This file and `CLAUDE.md` are the only places in the repository that talk to
   agents; `llms.txt` and `docs-site/llms.txt` are indexes of the docs and say nothing else. Domain words are fine: `UserAgentGenerator` and a car's model are not attribution.
2. **Conventional Commits**, one logical change per commit, factual messages with no trailers. Copy the
   style of `git log --oneline -30`. Never change the git identity (`git config user.*`).
3. **Run the full gate before every commit:** `./scripts/pre_commit_check.sh` with `JAVA_HOME` set to a
   JDK 21 or later. It takes several minutes; run it once your change is complete, not after every
   edit. It rewrites formatting before it checks, so commit what it leaves.
4. **Never weaken a gate to pass it.** Reach 100% core coverage with real tests, never by excluding
   code. Never lower a coverage floor, a PIT threshold or a test's pinned values to make a build pass.
5. **Never use jqwik.** A property test of the core is a plain JUnit test over cases from a fixed-seed
   `java.util.Random` (see `RegexGeneratorPropertyTest`); Kotest property tests live in the Kotlin repository.
6. **Keep the Java modules on Java 17.** Main and test code compile with `--release 17`: no
   `List.getFirst`/`getLast`/`reversed`, `Math.clamp`, `Locale.of`, pattern-matching `switch` or other
   Java 18+ API. Tests that need Java 21 go in `core/src/java21Test/java`.
7. **Do not change seeded output or public API by accident.** Read
   [determinism and compatibility](docs/development/determinism-and-compatibility.md) before touching a
   generator, `GeneratorConfig`, `GenerationRecipe`, `Schema` or anything a user can call.
8. **Never invent locale data.** Built-in datasets are curated from real sources, never bulk-generated
   or machine-translated. A change that adds or translates entries says so, so a person can review the
   translation separately. If a task needs entries you cannot source, stop and ask for the data; do not
   fill the gap yourself.
9. **Ask before you:** add a dependency or upgrade one yourself (landing a Dependabot pull request
   follows [dependency reproducibility](docs/development/dependency-reproducibility.md#dependabot-updates)),
   change or remove public API, add public API the task did not ask for, change the values an existing
   seed gives, add a published module, edit the release workflow, or delete files you did not create; and
   before you merge a pull request, push a tag, start a workflow (`gh workflow run`) or a release. Stop and report
   instead of guessing.
10. **Work on a branch and open a pull request.** Never push to `main`, never force-push a shared
    branch, and never commit secrets, tokens or local paths.

## Start here

| You want to | Read |
| --- | --- |
| Understand the code before changing it | [Architecture](docs/development/architecture.md) |
| Change what a generator produces, or any public type | [Determinism and compatibility](docs/development/determinism-and-compatibility.md) |
| Add a generator, a locale-aware vocabulary or a provider | [Adding a generator](docs/development/adding-a-generator.md) |
| Write or fix tests, or understand why the gate failed | [Testing and the gate](docs/development/testing.md) |
| Add or improve a built-in locale | [Locale contribution guide](docs/locale-contribution-guide.md) |
| Update a dependency or a Dependabot pull request | [Dependency reproducibility](docs/development/dependency-reproducibility.md) |
| Prepare or repair a release | [Release runbook](docs/release-runbook.md) (maintainers only) |
| Know what users are promised | [VERSIONING.md](VERSIONING.md) |
| See user-facing documentation | The [documentation site](https://frikit.github.io/random-data-generator-core/); its sources and checks in [docs-site/](docs-site/README.md) |
| Find any other document | [llms.txt](llms.txt), the index of every document in the repository |

## Before the first command

- **A JDK 21 or later** as `JAVA_HOME` (on macOS, `/usr/libexec/java_home -v 21`); the code targets Java 17.
- **On `PATH`:** `git` and `python3` (the documentation checks), `mvn` (the Maven example that
  `scripts/verify_examples_local.sh` runs), and `gh` and `jq` for `scripts/fix_dependabot_pr.sh`. GraalVM's
  `native-image` is optional: without it `scripts/verify_native_image.sh` is skipped, unless
  `RDG_REQUIRE_NATIVE_IMAGE=true`.
- **Network:** Maven Central and the Gradle Plugin Portal. Core builds against nothing else of the family.
- **Outside the repository:** `scripts/verify_examples_local.sh` publishes the snapshot to `~/.m2/repository`, which
  every checkout and worktree of the family shares. Never run two copies at once.
- **How long:** the full gate takes about 20 minutes, most of it mutation testing (PIT), and seconds less when the
  Gradle build cache holds the other tasks; `--fast` skips PIT. CI's mutation job takes about 35 minutes.

## Repository layout

| Path | What it is |
| --- | --- |
| `core/` | `random-data-generator-core`: generators, configuration, seeding, locale data, schema output, object engine |
| `bom/` | Bill of materials; no code |
| `buildSrc/`, `build.gradle.kts`, `gradle/` | Build logic, version catalog, verification metadata |
| `scripts/` | The gate and every check it runs, plus maintenance tools |
| `examples/` | Standalone Java consumer projects (Gradle, Maven, JPMS) run against the locally published snapshot |
| `benchmarks/` | JMH benchmarks |
| `docs/` | Maintainer docs: runbook, migration guides, these development guides |
| `docs-site/` | The public documentation site |
| `gradle.properties` | Versions, the published module list and documented facts the checks read |

The Java integrations (JUnit, Jackson, Spring Boot) and the Kotlin modules (DSL, Kotest) live in their own
repositories, `random-data-generator-java` and `random-data-generator-kotlin`.

Where a number matters (versions, counts, thresholds), read it from `gradle.properties`,
`gradle/libs.versions.toml` or the build files; do not trust a number copied into prose.

Files that a tool writes, never edited by hand: `docs/reference/provider-catalog.md`
(`./gradlew :core:generateProviderCatalogDocumentation`), `gradle/verification-metadata.xml`
(`scripts/update_verification_metadata.sh`, see [dependency reproducibility](docs/development/dependency-reproducibility.md))
and the tables of `docs/benchmarks/DASHBOARD.md` (`scripts/run_benchmarks.sh`).

## Commands

```bash
export JAVA_HOME=/path/to/jdk-21            # the build needs JDK 21+; the code targets Java 17
./gradlew :core:test --tests '*CityGeneratorTest'   # iterate on one test class
./gradlew spotlessApply                     # format Java, Gradle scripts and docs
./scripts/pre_commit_check.sh --fast        # quicker loop: no PIT, no SBOMs, cached tests
./scripts/pre_commit_check.sh               # the full gate; required before every commit
./gradlew checkApiCompatibility             # public API against the baseline release
./gradlew :core:generateProviderCatalogDocumentation   # after changing ProviderCatalog
```

`scripts/verify_examples_local.sh` publishes the snapshot to Maven local and runs every consumer
example. CI runs it on each pull request; run it locally when you change public API, packaging or
dependencies, and never run two copies at once.

## How to work

1. **Check whether it already exists.** Search `core/src` and `core/src/main/resources/rdg/` for the
   name (`rg -i <name>`) before you create anything: a generator or vocabulary may already exist and
   only lack some of its entry points.
2. **Read before you write.** Find the closest existing example of what you are adding and mirror it:
   the same package, constructors, tests and docs. The architecture guide names good examples.
3. **Start from a failing test** through public API. A fix comes with a test that fails before it.
4. **Keep the change focused.** One concern per pull request; unrelated clean-ups go elsewhere.
5. **Update what the change touches:** Javadoc on public API, `docs-site/` guides when behaviour
   changes, and an entry under `## [Unreleased]` in [CHANGELOG.md](CHANGELOG.md) for anything a user
   can notice, in the style of the existing entries.
6. **Run the full gate**, then commit and push your branch.
7. **Open a pull request** whose body says what changed, why, and the evidence: tests added, gate
   result, and anything a reviewer must decide. Use the headings of `.github/PULL_REQUEST_TEMPLATE.md`, which
   `gh pr create --body` does not fill in for you.

## Definition of done

- [ ] The full `./scripts/pre_commit_check.sh` passes on the final commit.
- [ ] New behaviour has tests through public API; core coverage is still 100% on every counter.
- [ ] Seeded output of existing generators and settings is unchanged, or the change is approved and
      listed in the changelog with the values it affects.
- [ ] Public API is unchanged, or every change is an approved addition (and, on a major or `0.N`
      development line, every break is listed as the
      [API section](docs/development/determinism-and-compatibility.md) describes).
- [ ] `CHANGELOG.md`, Javadoc and the affected docs are updated; generated docs are regenerated.
- [ ] No new dependency, unless the owner approved it and its checksums are recorded.
- [ ] Commit messages and the pull request follow rule 1 and rule 2.

## The family

Eight repositories under [github.com/frikit](https://github.com/frikit), checked out side by side (`../<name>`) when they work together:

| Repository | What it holds | Builds against |
| --- | --- | --- |
| [random-data-generator-core](https://github.com/frikit/random-data-generator-core) | Generators, configuration, seeding, locale data, object generation, and the documentation site | nothing of the family |
| [random-data-generator-java](https://github.com/frikit/random-data-generator-java) | JUnit extension, Jackson 3 module, Spring Boot starter | core |
| [random-data-generator-kotlin](https://github.com/frikit/random-data-generator-kotlin) | Kotlin DSL, Kotest extensions | core, java |
| [random-data-generator-scala](https://github.com/frikit/random-data-generator-scala) | Scala 3 API, ScalaTest and MUnit integrations | core |
| [random-data-generator-benchmarks](https://github.com/frikit/random-data-generator-benchmarks) | JMH comparison with other libraries, run locally | core |
| [random-data-generator-java-examples](https://github.com/frikit/random-data-generator-java-examples) | Showcase projects in Java | core, java |
| [random-data-generator-kotlin-examples](https://github.com/frikit/random-data-generator-kotlin-examples) | Showcase projects in Kotlin | core, kotlin |
| [random-data-generator-scala-examples](https://github.com/frikit/random-data-generator-scala-examples) | Showcase projects in Scala | core, scala |

Every repository that builds against another one uses a released version of it from Maven Central. When it needs a
merged change that is not released yet, it pins that commit as a development build instead, which the install scripts
build: `<X.Y.Z>-dev.<sha12>`, where `X.Y.Z` is the next release of the pinned repository (its development line without
`-SNAPSHOT`), for example `0.2.0-dev.<sha12>`. A change that crosses repositories lands in this order:
core first, then each repository moves its pin to the merged commit (java before kotlin), the benchmarks and
`-examples` repositories last. The user guides of every module are on the [documentation site](https://frikit.github.io/random-data-generator-core/).

## When you are stuck

- A gate step failed: [testing and the gate](docs/development/testing.md#when-the-gate-fails) lists
  each step and what usually breaks it.
- A seeded value changed and you do not know why: you probably drew one more or one fewer random
  number on a shared stream. See
  [determinism and compatibility](docs/development/determinism-and-compatibility.md#how-seeded-output-changes-by-accident).
- The documentation facts check says a doc names something that does not exist: fix the name, or, when the name
  is right but is no file here (a format, another library's class), add it to
  `scripts/contributor-docs-allowlist.txt` with a comment.
- You need a decision (API shape, a changed value, a dependency): stop, write down the options with
  evidence, and ask. Do not pick one silently.
