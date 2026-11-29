---
id: TASK-206
title: Stream-table inner join in the streams DSL
status: To Do
assignee: []
created_date: '2026-05-17 09:15'
updated_date: '2026-11-29 12:00'
labels:
  - feature
  - streams
  - join
milestone: m-2
dependencies: []
priority: high
ordinal: 20600
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Add a stream-table inner join for enrichment: a stream joined with the latest value per key of another stream treated
as a table (KStream-KTable on Kafka, a keyed state store on the in-process engine).

The streams DSL is backend-neutral (TASK-338) and runs on Kafka Streams and on the in-process engine (decision-008,
TASK-360) with Postgres/MongoDB state for Pub/Sub and SNS/SQS. Only KStream-KStream inner joins
(`PrefabStream.join(..., JoinWindow, joiner)`, TASK-205) exist today. New operators must work on both backends, in the
topology test harness (TASK-300) and with stream tracing (TASK-302), and are demonstrated in the showcase streams slice
(`examples/showcase/src/streams*`).
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 The DSL can turn a stream into a table and inner-join a stream with it
- [ ] #2 Kafka maps it to a native KStream-KTable join; the in-process engine keeps the table in its state repository
- [ ] #3 Tests on both backends verify enrichment when the table row exists and no output when it does not, including table updates and deletes (tombstones)
- [ ] #4 The showcase streams slice demonstrates the join; feature guide §7.15 and the operator matrix of decision-008 are updated
<!-- AC:END -->
