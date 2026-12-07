---
id: TASK-180
title: Define PersistenceProvider and MessagingProvider SPIs for extensibility
status: To Do
assignee: []
created_date: '2026-05-08 16:38'
updated_date: '2026-12-07 10:30'
labels: []
dependencies: []
priority: low
ordinal: 161000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Define clean `PrefabPersistenceProvider` and `PrefabMessagingProvider` SPIs in `prefab-core`. All current backends (PostgreSQL, MongoDB, Kafka, Pub/Sub, SNS/SQS) become implementations of these SPIs. This allows community contributions (e.g. MySQL, RabbitMQ, Pulsar) without modifying core processor code.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 PrefabPersistenceProvider SPI is defined in prefab-core
- [ ] #2 PrefabMessagingProvider SPI is defined in prefab-core
- [ ] #3 PostgreSQL, MongoDB, Kafka, Pub/Sub, and SNS/SQS modules implement these SPIs
- [ ] #4 A new persistence or messaging backend can be added without modifying prefab-core or the annotation processor
- [ ] #5 Developer Guide documents the SPIs with a tutorial for writing a custom provider
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
- 2026-12-07 (TASK-484): the runtime side of a third-party transport is open. `Wire.Transport` is a record identified
  by a name, so a messaging provider names its transport (`Wire.Transport.named("rabbitmq")`) and builds its wire with
  `Wire.of(...)`; serialization formats need no change for it.
- What is still closed for a new broker: `@Event(platform)` takes the enum `Event.Platform` (`DERIVED`, `KAFKA`,
  `PUB_SUB`, `SNS_SQS`), and the annotation processor's event platform plugins key on it. An annotation attribute can
  only be an enum, a `String` or a `Class`, so opening it after 1.0 needs a new attribute (for example a provider
  class or a platform name) next to `platform`, which is a compatible addition; `platform` itself must keep working
  for 1.x.
<!-- SECTION:NOTES:END -->
