---
id: TASK-217
title: Default grace periods and late-record policies for windowed operations
status: To Do
assignee: []
created_date: '2026-05-17 09:38'
updated_date: '2026-11-29 12:00'
labels:
  - feature
  - streams
  - windowing
milestone: m-5
dependencies: []
priority: medium
ordinal: 168000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Windowed aggregations and joins take a grace period per operator (`AggregationWindow`, `JoinWindow`, TASK-211). Records
that arrive after the grace period are dropped silently. Add an application-wide default grace period and a policy for
too-late records (drop, log with a metric, or route to a dead-letter destination), overridable per operator.

The streams DSL is backend-neutral (TASK-338) and runs on Kafka Streams and on the in-process engine (decision-008,
TASK-360) with Postgres/MongoDB state for Pub/Sub and SNS/SQS. Only KStream-KStream inner joins
(`PrefabStream.join(..., JoinWindow, joiner)`, TASK-205) exist today. New operators must work on both backends, in the
topology test harness (TASK-300) and with stream tracing (TASK-302), and are demonstrated in the showcase streams slice
(`examples/showcase/src/streams*`).
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 An application-wide default grace period applies to windowed operators that do not set one
- [ ] #2 A late-record policy (drop, log and count, dead-letter) can be set globally and per operator
- [ ] #3 Both backends apply the same policy; tests cover on-time, late-within-grace and too-late records
- [ ] #4 configuration.md and feature guide §7.15 document the defaults and the policy matrix
<!-- AC:END -->
