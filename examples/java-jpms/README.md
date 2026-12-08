# Java JPMS consumer

This Gradle composite verifies Java 21 named-module behavior against the locally published
`random-data-generator-core` artifact, whose module is `io.github.frikit.rdg`.

- `open-consumer` proves safe constructor and mutable-field access with a qualified `opens` clause, and that
  on the module path the library reports the version the build resolved, which a recipe records. Its module
  requires only `io.github.frikit.rdg` and still calls a method of a generated `java.sql.Date`.
- `closed-consumer` proves that a missing `opens` clause fails with the exact actionable directive.

Run it through `../../scripts/verify_examples_local.sh`, or after publishing the requested version to Maven
local:

```bash
../../gradlew -PrdgVersion=0.1.0-SNAPSHOT verifyJpms
```

Add `-PrdgRepository=central` to resolve a released version from Maven Central only, without Maven local, as
`../../scripts/verify_examples_central.sh` does after a release.

The named-module consumers of the Jackson and JUnit integrations live in `random-data-generator-java`.
