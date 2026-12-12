---
id: TASK-505
title: Generate observations when Micrometer is on the compile classpath
status: Done
assignee: []
created_date: '2026-12-07 12:00'
labels:
  - observability
  - configuration
  - annotation-processor
milestone: m-14
dependencies: []
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Generated services and event consumers get Micrometer observations only with the compiler option
`-Aprefab.observations.enabled=true` (default `false`). Most Spring Boot applications have
`micrometer-observation` through Actuator, and an observation with no registry configured costs next to nothing, so the
opt-in mostly means applications miss operation metrics and traces they would have wanted.

Evaluate defaulting the option to "on when `io.micrometer.observation.ObservationRegistry` is on the compile
classpath", still overridable with `=false`. Weigh the compatibility impact (new metrics and spans appear after an
upgrade; check tag cardinality) against the benefit, and decide whether this is a 1.x default or waits for 2.0.
<!-- SECTION:DESCRIPTION:END -->

## Analysis

Decision recorded in decision-032: observations are on by default in 1.1 (not 2.0), and `prefab-core` carries
`micrometer-observation` as the only battery. The owner asked for Micrometer to be included and enabled by default
without bundling a registry, because an observation without a handler or meter registry costs next to nothing.

- The processor decides from `Elements.getTypeElement("io.micrometer.observation.ObservationRegistry")`, so the
  default follows the application's compile classpath; `=true` and `=false` still win.
- Spring Boot only registers an `ObservationRegistry` with its observation auto-configuration (Actuator). An application
  without it would fail to start with the generated services, so `prefab-core` registers an empty registry as a
  fallback.
- Compatibility: generated services gain a constructor argument and Kafka consumer methods gain a topic header
  parameter (breaking for hand-built generated types, listed in the changelog with `Not automated`); new meters and
  spans appear for applications with a registry; tags are bounded by the model.

## Implementation Notes

- `PrefabConfiguration(options, observationApiAvailable)`: absent option falls back to the classpath, `true`/`false`
  override. `PrefabContext` passes whether `ObservationRegistry` resolves. Covered by `PrefabConfigurationTest` and
  `RestWriterTest` (default output equals `=true` output; `=false` leaves no Observation references).
- `core/pom.xml` adds `micrometer-observation`; `ObservationConfiguration` (auto-configuration, `internal` package)
  adds the fallback registry, covered by `ObservationConfigurationTest`.
- Found by running the showcase with the new default: the in-memory Kafka bus of `prefab-test` never supplied
  `kafka_receivedTopic`, which observed consumers read as the delivered topic, so every consumer failed in
  `showcase-inmemory`. `KafkaListenerSubscriber` now supplies it for `@Header` and in the `@Headers` map
  (`InMemoryMessagingAutoConfigurationTest`).
- Existing golden-output tests of the Kafka, Pub/Sub and SNS/SQS processors pin `=false` (the observed output has its
  own tests); tests that built a generated service by hand (`OwnerScreenTest`, `AggregateRestIntegrationTest`,
  `NoRestApplicationIntegrationTest`) pass `ObservationRegistry.NOOP`.
- Docs: configuration reference, extension-point guide §8.9, readme, cheat sheet hook list, changelog (breaking
  change, `Not automated`), upgrading table.
- Not done: a benchmark task and a recipe. The feature needs no code from an application developer (it is on and
  records nothing until a registry is added), so there is no intent for an agent to get wrong beyond the cheat sheet
  line telling it not to wrap generated operations itself.
- Not verified locally: the Pub/Sub, SNS/SQS and MongoDB showcases and the container-backed tests need Docker, which the
  session lacks; CI covers them.

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 The decision (default on when Micrometer is present, or stay opt-in) is recorded with its compatibility reasoning
- [x] #2 If adopted: observations are generated without the option when Micrometer is on the compile classpath, `=false` turns them off, and the configuration reference and changelog say so
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [x] #1 All acceptance criteria are tested
- [x] #2 The build is green
- [x] #3 Code is clean (refactored)
<!-- DOD:END -->
