---
id: TASK-213
title: Declarative lookup join against a global store
status: To Do
assignee: []
created_date: '2026-05-17 09:37'
updated_date: '2026-11-29 12:00'
labels:
  - feature
  - streams
  - join
milestone: m-4
dependencies: []
priority: medium
ordinal: 165000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Global stores (TASK-260) let a processor look up reference data by any key, but only from hand-written
`ContextualStreamProcessor` code. Add a declarative join operator against a global store with a key selector and a
value joiner (KStream-GlobalKTable on Kafka), so the common enrichment case needs no custom processor.

The streams DSL is backend-neutral (TASK-338) and runs on Kafka Streams and on the in-process engine (decision-008,
TASK-360) with Postgres/MongoDB state for Pub/Sub and SNS/SQS. Only KStream-KStream inner joins
(`PrefabStream.join(..., JoinWindow, joiner)`, TASK-205) exist today. New operators must work on both backends, in the
topology test harness (TASK-300) and with stream tracing (TASK-302), and are demonstrated in the showcase streams slice
(`examples/showcase/src/streams*`).
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 The DSL offers inner and left joins against a `globalStore(...)` with key-selector and joiner callbacks
- [ ] #2 Kafka maps them to KStream-GlobalKTable joins; the in-process engine reads the global store from its state repository
- [ ] #3 Tests verify results when stream and table keys differ and when the table entry is missing or updated
- [ ] #4 Feature guide §7.15 (global state stores) documents the operator and when a custom processor is still needed
<!-- AC:END -->
