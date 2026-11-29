---
id: TASK-210
title: Outer join for stream-stream joins
status: To Do
assignee: []
created_date: '2026-05-17 09:15'
updated_date: '2026-11-29 12:00'
labels:
  - feature
  - streams
  - join
milestone: m-4
dependencies:
  - TASK-209
priority: medium
ordinal: 21000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Add a stream-stream outer join after inner and left joins are in place.

The streams DSL is backend-neutral (TASK-338) and runs on Kafka Streams and on the in-process engine (decision-008,
TASK-360) with Postgres/MongoDB state for Pub/Sub and SNS/SQS. Only KStream-KStream inner joins
(`PrefabStream.join(..., JoinWindow, joiner)`, TASK-205) exist today. New operators must work on both backends, in the
topology test harness (TASK-300) and with stream tracing (TASK-302), and are demonstrated in the showcase streams slice
(`examples/showcase/src/streams*`).
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 The DSL offers an outer stream-stream join
- [ ] #2 Both backends emit left-only, right-only and matched records, and handle records outside the window
- [ ] #3 Tests on both backends cover all three output categories
- [ ] #4 Feature guide, operator matrix and showcase are updated
<!-- AC:END -->
