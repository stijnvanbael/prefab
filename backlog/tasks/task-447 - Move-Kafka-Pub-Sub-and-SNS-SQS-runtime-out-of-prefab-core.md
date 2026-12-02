---
id: TASK-447
title: Move Kafka, Pub/Sub and SNS/SQS runtime out of prefab-core
status: To Do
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
- [ ] #1 `prefab-core` contains no Kafka, Pub/Sub or SNS/SQS classes and no `provided` dependency on their client libraries
- [ ] #2 Each platform's auto-configuration is registered by its own artifact
- [ ] #3 Applications using a platform keep compiling after the documented dependency change; the showcase variants prove it
- [ ] #4 An ArchUnit test keeps platform packages out of `prefab-core`
- [ ] #5 `CHANGELOG.md` upgrade guidance, `modules.md`, cheat sheet, recipes and the generated agent context reflect the new module contents
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->

TASK-454 marked the tiers of the types this task moves (`package-info.java` per package, or a marker per type). Carry the markers along: a moved package needs its own `package-info.java`, otherwise the `api-boundary` test fails.
<!-- SECTION:NOTES:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
