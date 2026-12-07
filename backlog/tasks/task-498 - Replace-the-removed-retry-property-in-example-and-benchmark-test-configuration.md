---
id: TASK-498
title: Replace the removed retry property in example and benchmark test configuration
status: To Do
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
- [ ] #1 No configuration file in `examples/` or `benchmark/` sets `prefab.dlt.retries.initial-interval-ms` or another key the rewrite recipes rename
- [ ] #2 A test fails when such a key is reintroduced
- [ ] #3 The showcase test duration before and after is recorded in the implementation notes
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
