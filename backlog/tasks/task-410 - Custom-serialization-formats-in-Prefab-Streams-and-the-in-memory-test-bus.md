---
id: TASK-410
title: Custom serialization formats in Prefab Streams and the in-memory test bus
status: To Do
assignee: []
created_date: '2026-11-29 12:00'
updated_date: '2026-11-29 16:00'
labels:
  - streams
  - events
milestone: m-7
dependencies:
  - TASK-408
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Prefab Streams has its own key and value wire handling ("Key Serialization Wire Format (JSON + AVRO)" in the feature
guides), and the in-memory test bus re-uses the Kafka deserializer. Make sure every format implemented on the TASK-407
contract also works for stream keys and values, state stores, global stores and the in-memory bus, so that a new format
does not need stream-specific code.

Decision-015 makes state formats pluggable on the state type: `@StreamState(format = …)`. Without it state stays
JSON, also when the state type is an `@Event` in another format, so existing stores keep their encoding. Stores that
Kafka Streams rebuilds straight from a topic (global stores, source-topic `KTable`s) always use that topic's format.
Stores carry no transport metadata, so only formats that decode without it can be used for state.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 A format implemented on the contract is usable for Streams keys and values on source and sink topics, on the Kafka backend and on the in-process engine
- [ ] #2 The in-memory test bus and the topology test harness round-trip events in any registered format
- [ ] #3 The key wire format documentation describes the contract instead of listing JSON and Avro only
- [ ] #4 Tests prove a test-only custom format end to end in a stream topology
- [ ] #5 `@StreamState(format = …)` on a state type selects the format of its stores (Kafka state stores and changelogs, Postgres and MongoDB engine stores); without it state stays JSON
- [ ] #6 Stores rebuilt from a topic use the topic's format; a conflicting `@StreamState` fails when the topology is built
- [ ] #7 The processor rejects `@StreamState` with a format whose plugin returns `requiresMetadata()`; the docs state that changing a store's format needs a store reset
- [ ] #8 `TracedValueSerde` no longer relies on values never starting with its marker bytes, or rejects formats that could
<!-- AC:END -->
