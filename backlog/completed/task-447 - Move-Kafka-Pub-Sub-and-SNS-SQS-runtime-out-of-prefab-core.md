---
id: TASK-447
title: Move Kafka, Pub/Sub and SNS/SQS runtime out of prefab-core
status: Done
assignee: []
created_date: '2026-12-01 12:00'
labels:
  - refactoring
  - breaking-change
  - kafka
  - pubsub
  - sns-sqs
  - api-boundary
milestone: m-11
dependencies:
  - TASK-446
priority: high
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Found in the pre-1.0 API boundary scan (decision-020, rule 3).

The packages `be.appify.prefab.core.kafka`, `...core.pubsub` and `...core.sns` (about 35 runtime classes, including
`KafkaConfiguration`, `PubSubConfiguration`, `SnsConfiguration`, serializers, deserializers and subscription
infrastructure) live in `prefab-core` and are registered in its `AutoConfiguration.imports`. Their platform libraries are
`provided` there. The artifacts named after the platforms (`prefab-kafka`, `prefab-pubsub`, `prefab-sns-sqs`) contain
only processor plugins, while `modules.md` describes them as "producer/consumer configuration". The Avro equivalent is
TASK-423.

Move each runtime into the artifact that names the platform, keeping package names where possible so applications
only change dependencies (the approach of TASK-423). Platform-neutral pieces (`EventRegistry`, `DynamicSerializer`
concepts used by all transports, `EventType`) are reviewed individually: keep in core only what is truly shared.
Fix TASK-403 before or with this move. Coordinate the artifact split with TASK-446.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 `prefab-core` contains no Kafka, Pub/Sub or SNS/SQS classes and no `provided` dependency on their client libraries
- [x] #2 Each platform's auto-configuration is registered by its own artifact
- [x] #3 Applications using a platform keep compiling after the documented dependency change; the showcase variants prove it
- [x] #4 An ArchUnit test keeps platform packages out of `prefab-core`
- [x] #5 `CHANGELOG.md` upgrade guidance, `modules.md`, cheat sheet, recipes and the generated agent context reflect the new module contents
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->

TASK-454 marked the tiers of the types this task moves (`package-info.java` per package, or a marker per type). Carry the markers along: a moved package needs its own `package-info.java`, otherwise the `api-boundary` test fails.

### Analysis

- Platform-neutral pieces stay in `prefab-core`, in the new package `be.appify.prefab.core.messaging`: `EventRegistry`, `EventRegistryCustomizer`, `PrefabRegistryConfiguration`, `UnknownEventTypeException` and `TopicProvisioning`. Keeping them in `core.kafka` would have split that package across two artifacts, so they moved (recipe `MoveEventRegistry`).
- Everything else keeps its package and moves to the artifact of its platform: `core.kafka` to `prefab-kafka`, `core.pubsub` to `prefab-pubsub`, `core.sns` to `prefab-sns-sqs`. Applications therefore only change dependencies.
- Core had three cross-platform classes that reached into a platform: `GenericEventProvisioningConfiguration` (now one `*TopicProvisioningConfiguration` per platform on top of `TopicProvisioning`), `MessagingBeanFailureAnalyzer` (now one analyzer per platform) and `JsonFormat`, which used Spring Kafka's `JacksonMapperUtils`. `JsonFormat` now builds the same mapper itself.
- `KafkaSchemaRegistrySupport` was the only reason `prefab-avro` needed Kafka types. It is renamed `SchemaRegistrySupport` and holds the settings only; this avoids the reactor cycle avro, kafka, avro-processor.

### Implementation notes

- Each platform module registers its auto-configuration through its own `AutoConfiguration.imports` and its failure analyzer through `spring.factories`. The core imports list `AuditConfiguration`, `MessageLineageConfiguration`, `PrefabRegistryConfiguration`, `FormatConfiguration` and `TenantConfiguration`.
- `prefab-streams-kafka` and `prefab-streams-sns-sqs` depend on the runtime artifact of their platform. `prefab-test` has the three runtime artifacts as `provided` dependencies, and its test compilation runs without annotation processing because three platform plugins cannot derive a platform together.
- Tests that touched several platforms (custom format, generic Avro transport, platform dispatch) moved to `prefab-test`. Per-platform tests moved with their runtime.
- `api-boundary`: `RuntimeArtifacts` lists the three artifacts, `ProcessorArtifacts` only counts `be.appify.prefab.processor` of the mixed modules as processor types, and two ArchUnit tests keep the platform packages and client libraries out of `prefab-core`. `prefab-pubsub` got its own japicmp include for `PubSubConnectionDetails`.
- Verified with focused tests of every touched module, the api-boundary tests, the rewrite module, the documentation tests and a full reactor install. Docker-based tests (3 in `prefab-test`, 1 in `streams-pubsub`) were left to CI.
- The `core.kafka.EventRegistry#...` excludes of the core japicmp configuration named a class that no longer exists under that name; they were removed once the TASK-451 pull request had merged.
<!-- SECTION:NOTES:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [x] #1 All acceptance criteria are tested
- [x] #2 The build is green
- [x] #3 Code is clean (refactored)
<!-- DOD:END -->
