---
id: TASK-209
title: Left join variants for stream-stream and stream-table joins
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
  - TASK-206
priority: medium
ordinal: 20900
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Add left join variants for stream-stream and stream-table joins, emitting unmatched left records.

The streams DSL is backend-neutral (TASK-338) and runs on Kafka Streams and on the in-process engine (decision-008,
TASK-360) with Postgres/MongoDB state for Pub/Sub and SNS/SQS. Only KStream-KStream inner joins
(`PrefabStream.join(..., JoinWindow, joiner)`, TASK-205) exist today. New operators must work on both backends, in the
topology test harness (TASK-300) and with stream tracing (TASK-302), and are demonstrated in the showcase streams slice
(`examples/showcase/src/streams*`).
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 The DSL offers left joins for stream-stream and stream-table joins, with an explicit null or `Optional` right side
- [ ] #2 Both backends emit unmatched left records according to left join semantics, including window close for stream-stream joins
- [ ] #3 Tests on both backends cover matched and unmatched records
- [ ] #4 Feature guide, operator matrix and showcase are updated
<!-- AC:END -->
