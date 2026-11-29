---
id: TASK-410
title: Custom serialization formats in Prefab Streams and the in-memory test bus
status: To Do
assignee: []
created_date: '2026-11-29 12:00'
updated_date: '2026-11-29 12:00'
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
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 A format implemented on the contract is usable for Streams keys, values, state and global stores on the Kafka backend and on the in-process engine
- [ ] #2 The in-memory test bus and the topology test harness round-trip events in any registered format
- [ ] #3 The key wire format documentation describes the contract instead of listing JSON and Avro only
- [ ] #4 Tests prove a test-only custom format end to end in a stream topology
<!-- AC:END -->
