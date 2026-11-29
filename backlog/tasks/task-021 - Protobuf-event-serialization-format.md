---
id: task-021
title: Protobuf event serialization format
status: To Do
assignee: []
created_date: '2025-10-10 13:37'
updated_date: '2026-11-29 12:00'
labels:
  - events
  - feature
  - new-module
milestone: m-7
dependencies:
  - TASK-408
priority: medium
ordinal: 687.5
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Provide an optional `prefab-protobuf` format module on the serialization contract (TASK-407) so an `@Event` can be
published and consumed as Protocol Buffers on Kafka, Pub/Sub, SNS/SQS, the in-memory bus and Prefab Streams.

Mirror the two Avro styles where they make sense: Java-first (generate a `.proto` schema from the event record) and
proto-first (generate event records from `.proto` files, like AVSC-first). Field numbers must be stable across
versions; decide whether they come from an explicit annotation, a generated and committed baseline (like the event
compatibility baselines), or the `.proto` file.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Java-first events generate a `.proto` schema with stable field numbers that survive field reordering, renames (`@PreviousName`) and removals (reserved numbers)
- [ ] #2 Proto-first `.proto` files generate event records usable with `@EventHandler`
- [ ] #3 Events round-trip on every supported transport and in a stream topology; a message written with an older schema is read with the current one
- [ ] #4 Optional schema registry integration (Confluent Protobuf serde) on Kafka is supported or explicitly out of scope
- [ ] #5 Unsupported field types fail at compile time with a clear error
- [ ] #6 Annotation reference, feature guide, cheat sheet entry, recipe and a benchmark task are added
<!-- AC:END -->
