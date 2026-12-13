---
id: TASK-498
title: Replace the removed retry property in example and benchmark test configuration
status: Done
assignee: []
created_date: '2026-12-07 12:00'
labels:
  - bug
  - configuration
  - testing
milestone: m-14
dependencies: []
priority: high
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
TASK-459 renamed `prefab.dlt.retries.initial-interval-ms` to `prefab.dlt.retries.minimum-backoff-ms` (the
`MigrateDeadLetterProperties` recipe migrates it, and `ConfigurationReferenceTest` checks the reference no longer
mentions it). Eight test configurations still set the old name, which no code reads any more:

- `examples/showcase/src/test/resources/application-test.yml` and the `showcase-inmemory`, `showcase-mongodb`,
  `showcase-pubsub` and `showcase-sns-sqs` variants;
- `benchmark/template/src/test/resources/application-test.yml`;
- `benchmark/tasks/avro-avsc-contract/starter/...` and `benchmark/tasks/avro-publish-and-handle/starter/...`.

Their tests therefore retry failed event handlers with the default minimum backoff of 1 s instead of the intended
10 ms, which slows down every failure and dead-letter test, and every application created from the benchmark template
copies a setting that does nothing. Nothing warned, because Spring ignores unknown properties (TASK-499).

Rename the key in all eight files, and add a check (for example to `ConfigurationReferenceTest`) that no YAML or
properties file in `examples/` or `benchmark/` uses an old key of a `ChangePropertyKey` step in
`rewrite/src/main/resources/META-INF/rewrite/prefab.yml`. Compare the showcase test time before and after.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 No configuration file in `examples/` or `benchmark/` sets `prefab.dlt.retries.initial-interval-ms` or another key the rewrite recipes rename
- [x] #2 A test fails when such a key is reintroduced
- [x] #3 The showcase test duration before and after is recorded in the implementation notes
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [x] #1 All acceptance criteria are tested
- [x] #2 The build is green
- [x] #3 Code is clean (refactored)
<!-- DOD:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
- Renamed `initial-interval-ms` to `minimum-backoff-ms` in the eight test configurations. The comments in
  `showcase-pubsub` and `showcase-sns-sqs` still described "the Kafka property" as `initial-interval-ms`; every
  platform now shares the same properties (TASK-459), so they now say so.
- `ConfigurationReferenceTest.sampleConfigurationDoesNotSetRenamedProperties` reads every `oldPropertyKey` from
  `rewrite/.../prefab.yml` and fails when a YAML or properties file under `examples/` or `benchmark/` sets that key or
  a key below it. YAML is flattened by a small indentation-based reader (nested and dotted segments, covered by
  `yamlKeysAreFlattenedAcrossNestingAndDottedSegments`), so the `api-boundary` pom gains no dependency. Verified by
  restoring the old key in `benchmark/template`: the test fails and names the file and key.
- Showcase test time (`mvn -o test -pl examples/showcase`, 198 tests, warm containers, same machine):
  old key (1 s default backoff) 40.7 s, new key (10 ms) 39.5 s. `showcase-inmemory` (183 tests): 29.0 s with the new
  key, 28.9 s with the old. No measurable gain: the suite rarely retries a failing handler, so the difference
  is within noise. The change fixes configuration that did nothing, not a measurable speed-up. (A first run after a
  cold Docker start took 1 m 42 s; that was container start-up, not the property.)
- Internal test configuration and a contributor-side check; no public behaviour change, so no cheat sheet, recipe,
  benchmark or changelog entry.
<!-- SECTION:NOTES:END -->
