# Benchmarks

This module contains performance workloads for random-data-generator:

- Proper JMH microbenchmarks (`@Benchmark`-based)
- A macro profile runner for large generation loops

The comparison with other libraries lives in [random-data-generator-benchmarks](https://github.com/frikit/random-data-generator-benchmarks).

## Reports

Accepted benchmark reports are stored in [`docs/benchmarks/`](../docs/benchmarks/) with raw output
retained for each comparable full run. Generate a new report when preparing a release or
investigating a performance change; do not imply an automated cadence that the repository does not
enforce.

## Internal Benchmarks

JMH benchmark classes for random-data-generator internals:

- `FirstNameGeneratorBenchmark` — locale-parameterized first name throughput
- `RegexGeneratorBenchmark` — regex-based generation overhead
- `ObjectGeneratorBenchmark` — object graph depth scaling (depth 2/5/10)
- `ObjectFactoryBenchmark` — ObjectFaker fixture authoring
- `ExpandedGenerationBenchmark` — structural vs relaxed vs strict semantic modes
- `SchemaOutputBenchmark` — schema batch and streaming output (JSONL, CSV)

## Run JMH (Full Suite)

```bash
./gradlew :benchmarks:jmh
```

Run a subset with custom JMH args:

```bash
./gradlew :benchmarks:jmh --args="RegexGeneratorBenchmark -wi 3 -i 5 -f 1"
```

## Run Macro Profile

```bash
./gradlew :benchmarks:profileGeneration
```

## Latest Internal Results

The current internal workload scores and allocation profiles are published in
[the benchmark dashboard](../docs/benchmarks/DASHBOARD.md#internal-benchmarks). Use the full-run
protocol when establishing or comparing a release baseline; `profileGeneration` and quick runs
are local diagnostics only.
