---
id: TASK-066
title: Batch consumption for event handlers
status: To Do
assignee: []
created_date: '2025-12-30 10:26'
updated_date: '2026-11-29 12:00'
labels:
  - feature
  - events
dependencies: []
priority: low
ordinal: 37000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Event handlers consume one event per invocation. High-volume consumers (projections, imports, analytics) benefit from
receiving a batch and persisting it in one transaction. Add an opt-in batch mode, for example an `@EventHandler` method
taking `List<Event>`, with batch size and wait time configured on `@EventHandlerConfig`.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 An event handler can receive a batch of events; size and maximum wait are configurable per handler
- [ ] #2 Works on Kafka, Pub/Sub, SNS/SQS and the in-memory bus, with documented ordering and partitioning guarantees
- [ ] #3 Failure handling is defined: whole-batch retry versus per-event dead-lettering, without losing or duplicating acknowledged events
- [ ] #4 Annotation reference, cheat sheet and recipe are updated
<!-- AC:END -->
