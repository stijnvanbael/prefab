---
id: TASK-408
title: Re-implement JSON and Avro as built-in formats on the serialization contract
status: To Do
assignee: []
created_date: '2026-11-29 12:00'
updated_date: '2026-11-29 12:00'
labels:
  - events
  - refactoring
milestone: m-7
dependencies:
  - TASK-407
priority: high
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Move the existing JSON and Avro handling behind the contract chosen in TASK-407, so they are the first two
implementations rather than special cases. This is a refactoring: generated code and wire formats must not change,
except where TASK-407 decides otherwise and documents the migration.

Absorbs the Avro decoupling of TASK-126 where the two overlap.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 JSON and Avro are implemented as formats on the contract; transports and processor plugins no longer branch on `Serialization`
- [ ] #2 Generated sources of the showcase and its variants are identical before and after, or every difference is explained in the pull request
- [ ] #3 Kafka, Pub/Sub, SNS/SQS, the in-memory bus and Prefab Streams use the contract for values and keys
- [ ] #4 Existing `serialization = JSON | AVRO` code compiles unchanged
- [ ] #5 The extension point guide documents how to write a format, with a test-only custom format as the worked example
<!-- AC:END -->
