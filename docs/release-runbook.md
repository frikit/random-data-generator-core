# Release Runbook

End-to-end process for publishing a random-data-generator version to Maven Central via
the Central Portal (<https://central.sonatype.com>).

## One-time setup

### 1. Central Portal namespace

`io.github.frikit` must be claimed in the Central Portal under the
publisher's account. Verify at <https://central.sonatype.com> → "Namespaces".

### 2. GitHub repository secrets

The release workflow (`.github/workflows/release-maven-central.yml`) needs
four repository secrets:

| Secret | Source | Notes |
| --- | --- | --- |
| `CENTRAL_PORTAL_USERNAME` | Central Portal → Account → "Generate User Token" — the **username** field of the resulting token | Short alphanumeric, looks like `VfPXaR` |
| `CENTRAL_PORTAL_PASSWORD` | Same token's **password** field | Long alphanumeric |
| `GPG_SIGNING_KEY` | ASCII-armored GPG private key (`gpg --armor --export-secret-key <key-id>`) | Multi-line; paste verbatim |
| `GPG_SIGNING_PASSWORD` | Passphrase for the GPG key above | |

The GPG public key must be uploaded to a public keyserver (for example
`hkps://keys.openpgp.org`) before Sonatype validation will pass.

### 3. GitHub Pages

The README, its badge and the examples of the other repositories send readers to the documentation
site, `https://frikit.github.io/random-data-generator-core/`. GitHub Pages must be enabled for the
repository with "GitHub Actions" as its source (Settings → "Pages"), so that the `github-pages`
workflow can deploy `docs-site/`. Open the site before the first release.

## Cutting a release

1. **Decide the version,** as [VERSIONING.md](../VERSIONING.md) defines it. The first release is `0.1.0`.
   Before 1.0.0, a minor release, such as `0.2.0`, for new features and for removed or incompatibly changed
   public API or changed seeded output, and a patch release, such as `0.1.1`, for fixes only. From 1.0.0,
   SemVer: a major release for removed or incompatibly changed public API, a minor release for compatible
   additions, and a patch release for fixes only; for example `1.1.0`. Confirm the `[Unreleased]` section in
   `CHANGELOG.md` is final. Every release needs a passing `./gradlew checkApiCompatibility`, which lets a
   major release, or before 1.0.0 a minor one, break only what its accepted-breaks file lists; see
   [Public API compatibility](#public-api-compatibility).
2. **Land any last commits on `main`.** Run `./scripts/pre_commit_check.sh`
   and `./scripts/verify_examples_local.sh` locally; both must pass. The pre-commit report must show
   zero missed instructions, lines, branches, complexity points, methods, and classes under the
   exact 100% JaCoCo gate; a rounded `100.0%` display is not sufficient by itself.
3. **Cut the release commit.** In `CHANGELOG.md`, promote `[Unreleased]` to
   `[<version>] - <YYYY-MM-DD>`, add a fresh empty `[Unreleased]` heading, and
   update the links at the bottom: `[Unreleased]` compares from `v<version>`, and
   `[<version>]` compares from the previous release (for the first release it
   names the tag, `…/releases/tag/v<version>`). Change nothing else.
   `latestGaVersion`, and every sentence and coordinate that says what is
   released, keep naming the previous release, or before the first release none:
   GitHub shows `main` and the site deploys from it at once, and Maven Central
   does not serve `<version>` yet. Run `./scripts/verify_release_facts.sh <version>`
   and `./scripts/verify_documentation_facts.sh`, and commit before triggering
   the workflow. The first fails unless `latestGaVersion` names the release
   below `<version>` in the changelog, or is empty when there is none.
4. **Trigger the workflow.**
   GitHub UI → "Actions" → "release-maven-central" → "Run workflow":
   - `version`: the SemVer version, no `v` prefix.
   - `publishingType`: `USER_MANAGED` for the first release (gives you a
     manual gate in the Central Portal UI). Switch to `AUTOMATIC` once you
     trust the pipeline.
5. **Watch the workflow.**
   - "Build, test, and check" — full clean + tests + exact 100% coverage gate and
     validated per-module CycloneDX 1.6 SBOMs
     (`-x :benchmarks:test -x :benchmarks:check`).
   - "Assemble signed Maven Central bundle" and "Attest release build
     provenance" — create the exact upload ZIP and record signed GitHub/Sigstore
     provenance for it, all module jars, and all SBOM assets before publication. The jars in
     `core/build/libs/`, which the GitHub release attaches, have the file names that Maven Central serves:
     `random-data-generator-core-<version>.jar` and its `-sources` and `-javadoc` jars.
   - "Keep attested release assets" — keeps those attested files, the ones the GitHub release
     attaches, as the Actions artifact `release-assets-<version>` for 90 days, before
     publication, so that a resumed run attaches them instead of rebuilding them.
   - "Publish to Maven Central (Central Portal)" — runs
     `./gradlew publishAggregationToCentralPortal`. The
     `com.gradleup.nmcp.aggregation` plugin uploads the already attested signed
     bundle via the Central Portal API.
   - With `AUTOMATIC`, "Await automatic Central publication" waits, for up to 45 minutes, until Maven
     Central serves every file of the bundle other than checksums, the core and BOM POMs among them: the
     upload task returns while the deployment can still be publishing. Only then does "Create GitHub
     Release" tag `v<version>`, attach per-module jars and JSON/XML SBOMs, and write auto-generated
     release notes in the same run.
   - With `USER_MANAGED`, the first run stops after the signed Central upload and does not create
     a public tag or GitHub release for artifacts that are not available yet. Record the exact
     release commit printed by the workflow.
6. **(USER_MANAGED only) Release in the portal and finish GitHub publication.**
   <https://central.sonatype.com> → "Deployments" → find the upload →
   "Publish". Validation runs first; if it fails, fix and re-upload. Once Maven Central shows the
   version as published, rerun the workflow before `main` moves and within 90 days of the initial
   run, with the same version, `resumeGithubRelease=true`, and
   `releaseCommit=<SHA printed by the initial run>`. The workflow verifies the commit and public
   Central POM, skips the build and the Central upload, checks the release assets that the initial
   run kept as [Release rehearsal and recovery](#release-rehearsal-and-recovery) describes, and
   creates the tag and GitHub release with them.
   Releases are immutable once published.
7. **Announce the release.** Once Maven Central serves the version and the tag exists, land the
   post-release commit that [Post-release](#post-release) describes. Until then the README and the
   site name the previous release, which is still the latest one that anyone can resolve.

## Public API compatibility

[VERSIONING.md](../VERSIONING.md) defines the public API, and a patch release, and from 1.0.0 a minor
release, keeps all of it. `./gradlew checkApiCompatibility --continue` compares every published jar with the release that
`apiBaselineVersion` in `gradle.properties` names. `check`, the pre-commit gate, the CI job
**Public API Compatibility**, the release rehearsal, and the release workflow run it. During a major
line, or a `0.N` line before 1.0.0, each module's reviewed list of the release's intended breaks is
subtracted; see [Accepted breaks](#accepted-breaks).

japicmp compares the `random-data-generator-core` jar with the released jar from Maven Central and fails
on any binary- or source-incompatible change to public or protected API in the packages that the released
module descriptor exports. Packages that it does not export are not checked. Each of these packages must
stay exported, the module keeps its JPMS name, and it keeps each `requires transitive` of the released
descriptor: a module that requires `io.github.frikit.rdg` reads `java.sql` and `org.jspecify` through it,
and would stop compiling without them. The full report is in
`build/reports/api-compatibility/core/`. The integration modules in the `random-data-generator-java`,
`-kotlin` and `-scala` repositories run their own checks.

The check resolves the baseline as the external module `io.github.frikit:random-data-generator-core`. The root
project of this build is therefore named `random-data-generator-core-build` (`settings.gradle.kts`): a root
project with the coordinates of the published jar would be selected in place of the release.

`./scripts/verify_api_compatibility_check.sh` exercises the check without a release. It publishes the build to
a Maven repository in a temporary directory as version `0.0.0-api-check` and runs the check against it:
unchanged, which must pass with no additions, and after adding a public class and a `requires transitive` to
that baseline, which must fail and name both. Against that baseline it then writes
`core/api/accepted-breaks-0.2.txt` or `core/api/accepted-breaks-2.0.txt` for one run each, with
`developmentVersion` set on the command line, and deletes them afterwards: on a `0.2.0-SNAPSHOT` and a
`2.0.0-SNAPSHOT` line the check passes only when the file of the line lists every break, and fails on an
unlisted and on a stale entry; on `0.2.1-SNAPSHOT`, `2.1.0-SNAPSHOT`, `0.0.0-SNAPSHOT` and `0.3.0-SNAPSHOT`
the file `core/api/accepted-breaks-0.2.txt` itself fails it. The full pre-commit gate and the CI job
**Public API Compatibility** run it, so the check is known to work before the first release sets
`apiBaselineVersion`. The script skips itself while an accepted-breaks file has entries, because a build
compared with itself makes none of them.

A failure names each broken declaration on its own line:

```text
random-data-generator-core breaks the 0.1.0 public API (3 incompatible changes):
  java.sql: no longer required transitively by module io.github.frikit.rdg
  io.github.frikit.rdg.generator.color.ColorGenerator#generateColorName(): METHOD_RETURN_TYPE_CHANGED (breaks binary and source)
  io.github.frikit.rdg.generator.color.ColorGenerator#generateSafeColorName(): METHOD_REMOVED (breaks binary and source)
```

During a major line or a `0.N` line, the first line of a failure also names the module's accepted-breaks file, as in
`random-data-generator-core breaks the 0.1.2 public API (1 incompatible change not listed in core/api/accepted-breaks-0.2.txt):`,
and the failure ends with how to list a break that the plan names.

What to do:

- **An addition** passes; list it under Added in the changelog. A method added to an interface or
  abstract class that users implement needs a default implementation, or the check reports it.
- **A deprecation** is how a minor release retires API from 1.0.0 on; before 1.0.0 a `0.N` minor release
  may also remove it outright, as the next item describes. Keep the declaration, mark it `@Deprecated`
  with a `@deprecated` Javadoc tag that names the replacement, add the replacement, and list
  the deprecation under Deprecated in the changelog. The check passes, because deprecating changes no
  signature.
- **A removal or an incompatible change** fails; restore the baseline declaration. Only a major
  release, or before 1.0.0 a `0.N` minor release, removes or changes public API: during such a line, a
  break that the release's plan names is listed as [Accepted breaks](#accepted-breaks) describes, and the
  baseline stays at the last release of the previous line until the release ships.
- japicmp rejects an element added to a Java annotation even when it has a default value; give the new
  setting another form, such as a new annotation.

The check does not cover:

- JSpecify nullness, such as a `@Nullable` added to a return type or a type
  parameter bound widened from `Object` to `@Nullable Object`. japicmp does not see a type-use
  annotation, yet Kotlin and NullAway read them, and [VERSIONING.md](../VERSIONING.md) makes a widened
  class type-parameter bound a change that only a major release, or before 1.0.0 a `0.N` minor release,
  makes. The tests in `core/src/nullnessTest/java` cover some
  of them; review such changes by hand, with a Kotlin compile probe for what Kotlin callers see.
- Behavior: seeded output, the recipe format (`rdg-recipe/v4`), and the `fnv1a64-splitmix64-v1`
  derivation stay with
  the tests, such as `GenerationRecipeTest`.

After each release the baseline moves to it; see [Post-release](#post-release).

### Accepted breaks

A major release is the only one that may break the public API, and only where its plan says so. Before
1.0.0, a `0.N` minor release counts as a major release here: [VERSIONING.md](../VERSIONING.md) lets 0.2.0
break what 0.1.x offered, and the check holds it to the same list.
While `developmentVersion` is a major `N.0.0-SNAPSHOT`, each module may have
`<module>/api/accepted-breaks-N.0.txt`, such as `core/api/accepted-breaks-2.0.txt`, and while it is a
`0.N.0-SNAPSHOT`, `<module>/api/accepted-breaks-0.N.txt`, such as `core/api/accepted-breaks-0.2.txt` (N is 1 or
more in both). The baseline stays at the last release of the previous line, and the check subtracts the breaks
that the file lists:

- Each line names one break exactly as the check prints it, such as
  `io.github.frikit.rdg.generator.schema.Schema#loop(int): METHOD_REMOVED (breaks binary and source)`.
  Leading and trailing spaces are ignored, so the indented lines of a
  failure can be pasted as they are.
- A blank line, or a line whose first character other than a space is `#`, is ignored. A comment
  cannot follow an entry on its line, because Java entries contain `#`. Put the reason above each
  entry: the plan item that names the break, and the replacement users move to.
- The check fails on a break that the file does not list, printing each one in the form to paste;
  on an entry that no break matches any more, printing each one to delete; and on an entry listed
  twice. So the file always lists exactly the breaks that the module makes. The JPMS module-name and package-export lines are breaks
  like the others.
- It fails on any `accepted-breaks-*.txt` while the development line is neither a major `N.0.0-SNAPSHOT`
  nor a `0.N.0-SNAPSHOT`, and on one for another line, so no patch release, and from 1.0.0 on no minor
  release, ships a break. The line is read from `developmentVersion`, not the build version, so the release
  build of `N.0.0` or `0.N.0`, which runs with `-PreleaseVersion=N.0.0` or `0.N.0`, still accepts the listed
  breaks. An empty or absent file accepts nothing, as on any other line.

A pass names the accepted breaks:

```text
random-data-generator-core: compatible with the 0.1.2 public API (0 additions; 1 accepted break in core/api/accepted-breaks-0.2.txt).
```

To add an entry:

1. Make the break in the pull request that implements the plan item, and run
   `./gradlew checkApiCompatibility --continue`.
2. Paste each line that the failure lists for that change into the module's file, under a comment
   that gives the reason, and list the change in the changelog under Removed or Changed.
3. Run the check again: it passes when the file lists exactly the module's breaks. For a Java
   module, `build/reports/api-compatibility/<module>/report.xml` lists every new, modified, and
   removed element; review by hand what the check does not cover, as listed above.

Review of the pull request approves each new entry as one that the release's plan names, and
the owner approves the merge. Reverting a break means deleting its entry too, or the check fails.

When the release ships, its close-out moves the baseline to `N.0.0` or `0.N.0` and deletes every
accepted-breaks file; see [Post-release](#post-release).

## Release rehearsal and recovery

Before dispatching a release, rehearse the exact non-publishing quality and artifact checks from a
clean version decision:

```bash
JAVA_HOME=<JDK 21+> ./scripts/verify_release_rehearsal.sh <version>
```

The rehearsal validates SemVer, requires that `v<version>` does not already exist locally, verifies the
runbook recovery markers, and runs the release-facts, documentation-facts, build, and release-SBOM
checks with `-PreleaseVersion=<version>`. It never reads publication credentials, tags a commit, uploads artifacts,
or contacts Maven Central.

If a release workflow fails, first identify the last completed step and check Central Portal before
retrying:

| Last completed step | Safe recovery |
| --- | --- |
| Before **Publish to Maven Central** | Fix the failure and dispatch the normal workflow again. No immutable artifact has been uploaded. A failed **Validate release tag state** means `git ls-remote` could not reach the repository, so whether the tag exists is unknown; run it again once GitHub answers. |
| **Publish to Maven Central** failed because Central Portal rejected the deployment in validation | Nothing was published. Drop the failed deployment in the portal, fix the cause, and dispatch the normal workflow again. |
| **Publish to Maven Central** completed, but the deployment is pending | Do not re-upload. Complete validation and publish in Central Portal; then rerun before `main` moves, and within 90 days of the initial run, with `resumeGithubRelease=true` and the recorded `releaseCommit`. |
| **Await automatic Central publication** timed out | Check the deployment in Central Portal. It passed validation, since the upload step waits for that, so it is usually still publishing: do not re-upload, and once Maven Central serves the version, rerun before `main` moves, and within 90 days of the initial run, with `resumeGithubRelease=true` and the `releaseCommit` that the failed step printed. If the portal shows the deployment as failed, nothing was published: drop it in the portal, fix the cause, and dispatch the normal workflow again. |
| **Publish to Maven Central** completed, but **Create GitHub Release** failed | Verify the exact version and target commit in Central Portal, then re-dispatch within 90 days of the initial run with the same version, `resumeGithubRelease=true`, and the recorded `releaseCommit`. An existing tag is accepted only when it already points to that commit. |
| `main` moved after a USER_MANAGED upload | Do not tag the newer commit or re-upload immutable coordinates. Repair the GitHub release at the recorded release commit by hand, as [Manual GitHub release repair](#manual-github-release-repair) describes. |
| A resumed run failed in **Find**, **Download**, or **Verify the original release assets** | Do not rebuild or re-sign. Follow [Manual GitHub release repair](#manual-github-release-repair). |
| Maven Central has already published the version | Never rerun the Central upload. Published coordinates are immutable. Repair only the missing GitHub release/announcement and retain the original version. |

`resumeGithubRelease=true` is a recovery control, not a shortcut: it must only be used after
confirming that the Central deployment for that exact version and commit exists. The workflow
requires the recorded commit, verifies the public Maven Central POM, and refuses an existing tag
unless it resolves to that same commit. It does not build, sign, or attest again. It takes the
`release-assets-<version>` artifact that a run of the workflow at the recorded commit kept, and when
several runs kept one, the artifact of the one run that succeeded. It attaches those files only when
each passes `gh attestation verify` as built by the workflow from the recorded commit on `main`, when
they are exactly the files that this run attested, and when every jar, and every file and signature
in the signed bundle other than its checksums, is the file that Maven Central serves. Maven Central
holds no SBOMs; the run's attestation binds them to the bundle. GitHub keeps the artifact for 90
days.

### Manual GitHub release repair

A resumed run that cannot attach the initial run's release assets fails and points here. Never
rebuild them instead: a new build signs and describes other files than the ones Maven Central holds.

- **Several runs kept assets.** The failed step lists them. Delete the `release-assets-<version>`
  artifacts of the runs whose bundle Maven Central does not hold, then resume again.
- **The kept assets fail a check, or `main` moved.** A network failure needs only another resumed
  run. Otherwise download the artifact of the run that uploaded to Maven Central with
  `gh run download <run-id> --repo frikit/random-data-generator-core --name release-assets-<version>`, verify each file
  with
  `gh attestation verify --repo frikit/random-data-generator-core --signer-workflow frikit/random-data-generator-core/.github/workflows/release-maven-central.yml --source-digest <releaseCommit> <file>`,
  and create the tag and GitHub release at the recorded commit with those files.
- **No kept assets remain**, for example because the artifact expired. Create the tag and GitHub
  release at the recorded commit with the module jars that Maven Central serves, after
  `gh attestation verify` passes for each, and say in the release notes that the signed bundle and
  the SBOMs are not attached.

## Post-release

- Verify on Maven Central: `https://repo1.maven.org/maven2/io/github/frikit/random-data-generator-core/<version>/`
  (allow up to ~30 minutes for index propagation).
- Download each `random-data-generator-<module>.cdx.json` release asset and confirm its
  metadata component version matches the release tag.
- Verify a downloaded jar, SBOM, or `aggregation.zip` with
  `gh attestation verify --repo frikit/random-data-generator-core <path>`.
- Run the Central-only consumer gate after the coordinates are visible:
  `RDG_VERSION=<version> ./scripts/verify_examples_central.sh`. It exercises the plain-Java Maven and
  Gradle consumers and the named-module consumers without Maven-local resolution.
- Land the post-release commit on `main`, as [The post-release commit](#the-post-release-commit)
  describes. It is the commit that tells users the version exists, so it comes after the checks
  above. With `USER_MANAGED` it also comes after the resumed run has created the tag and the GitHub
  release, because a resumed run refuses a `main` that has moved.
- After a major release `N.0.0`, or before 1.0.0 a `0.N.0` release, the same commit deletes every
  `<module>/api/accepted-breaks-N.0.txt` or `<module>/api/accepted-breaks-0.N.txt`: against the new
  baseline each entry would be stale, and on the next development line the check rejects the files. When a commit opens such a
  line by setting `developmentVersion` to `N.0.0-SNAPSHOT` or `0.N.0-SNAPSHOT`, it may add an empty
  accepted-breaks file of that line with a header comment to each module.
- Confirm the GitHub Pages deployment includes that follow-up documentation
  commit before announcing the release broadly.

### The post-release commit

`latestGaVersion` in `gradle.properties` names the latest version on Maven Central, and the README,
the version policy and the site say that it is released. So these change together, in one commit,
once Maven Central serves `<version>`. `./scripts/verify_documentation_facts.sh` checks each item
and names the sentence or the file that is still missing.

1. **The facts.** In `gradle.properties` set `latestGaVersion=<version>`, `developmentVersion` to
   the next `*-SNAPSHOT`, and `apiBaselineVersion=<version>`, which moves the public API baseline
   to the release; the check resolves it from Maven Central. The documentation check fails when
   `latestGaVersion` is set while `developmentVersion` still is `<version>-SNAPSHOT`, and when the
   baseline is not the version that `latestGaVersion` names.
2. **The sentences that say what is released.** The check requires the sentence of the last
   column, in these words, and after the first release it rejects the sentence before it. A later
   release changes only the version in each.

   | File | Before the first release | From the first release on |
   | --- | --- | --- |
   | `README.md` | No version is released yet; the first release will be `<version>`. | The latest released version is `<version>`. |
   | `VERSIONING.md` | No version is released yet; the first release will be `<version>`. | The latest release is `<version>`. |
   | `docs-site/getting-started.md` | The first version will be `<version>`. | The current version is `<version>`. |
   | `docs-site/index.md` | No version is released yet; the first will be `<version>` | The latest release is `<version>` |

   In `README.md` the sentence continues with "Until then the API and seeded output may change",
   which goes with it.
3. **After the first release only**, the other sentences that were true before it, which the check
   rejects from then on:
   - `README.md`, "Will be published to Maven Central under `io.github.frikit`": write "Published
     to Maven Central".
   - `README.md`, the paragraph above the installation examples that starts "The coordinates below
     are those of the coming first release": delete it.
   - `docs-site/index.md`, the API reference that is "published on javadoc.io with the first
     release": link to javadoc.io without the condition.
   - `docs-site/java.md`, `kotlin.md` and `scala.md` each say "No version is released yet; the
     first of each module will be" about the modules of their repositories, which release after
     core. The check does not read these sentences: reword `java.md`, which covers core too, in
     this commit, and each page when its own modules are on Maven Central.
4. **The development line.** The check requires "current repository development line:
   `<next>-SNAPSHOT`" in `README.md`, "The repository development line is `<next>-SNAPSHOT`" in
   `VERSIONING.md`, and the new `developmentVersion` in `examples/java-gradle/build.gradle.kts`, the
   two `examples/java-jpms/*/build.gradle.kts` and `examples/java-maven/pom.xml`. The READMEs under
   `examples/` name the same version; the check does not read them.
5. **The coordinates.** Every `random-data-generator-core` and `random-data-generator-bom`
   coordinate and Maven `<version>` in `README.md`, `docs-site/` and `docs/migration/` names
   `<version>`. For the first release they already do, because before it the installation examples
   show the version that the development line will release.
6. **The baseline's checksums.** The new baseline jars need checksums before strict verification
   accepts them: run `./scripts/update_verification_metadata.sh` under JDK 21
   and JDK 25, as [dependency reproducibility](development/dependency-reproducibility.md)
   describes, check that it added only the `random-data-generator-*` `<version>` jars and
   module files, and confirm each jar with
   `gh attestation verify --repo frikit/random-data-generator-core <jar>`.
7. Run `./scripts/verify_documentation_facts.sh` and `./gradlew checkApiCompatibility`.

The language pages may name a version of their own modules that core has not released. The check
accepts on `docs-site/java.md`, `kotlin.md` and `scala.md` the one version that the page declares
for its modules, and fails when a page declares two.

## Troubleshooting

- **"Invalid credentials" on upload** — regenerate the user token in
  Central Portal; it shows only once.
- **"Signature validation failed"** — confirm the GPG public key is on a
  public keyserver and the private key in `GPG_SIGNING_KEY` matches.
- **"namespace not claimed"** — finish namespace verification at
  <https://central.sonatype.com> → "Namespaces" before retrying.
- **POM validation errors** — Central Portal requires `name`,
  `description`, `url`, `licenses`, `developers`, and `scm`; all are wired
  in `buildSrc/src/main/kotlin/rdg-publishing-conventions.gradle.kts`. Each module also has a
  distinct `<description>`.
