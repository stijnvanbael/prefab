---
id: TASK-508
title: Continue traces across Kafka, Pub/Sub and SNS/SQS
status: To Do
assignee: []
created_date: '2026-12-07 15:00'
labels:
  - observability
  - events
dependencies: []
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
With `-Aprefab.observations.enabled=true`, generated services and consumers create Micrometer observations
(`prefab.service.operation`, `prefab.event.consume`), but the trace stops at the broker. Producers do not write
trace context (W3C `traceparent` or B3) into Kafka headers, Pub/Sub attributes or SNS/SQS message attributes, and
consumers do not read it. No Prefab messaging module enables Spring Kafka's observation support or an equivalent, and
the lineage guide says so: "Lineage does not generate or modify W3C `traceparent`; distributed tracing is configured
separately." So an HTTP request that publishes an event and the handler that consumes it appear as two unrelated
traces, which is exactly where debugging an event chain gets hard.

## Analysis to do

- Kafka: whether enabling observation on Prefab's `KafkaTemplate` and listener containers (Spring Kafka's
  `KafkaTemplateObservation` / `KafkaListenerObservation`) is enough, or whether Prefab's own producer and consumer
  code needs `SenderContext` / `ReceiverContext` observations that carry the context.
- Pub/Sub and SNS/SQS: what Spring Cloud GCP and Spring Cloud AWS offer, and otherwise propagate the context through
  message attributes in Prefab's publishers and subscribers.
- The in-memory event bus used by tests and local runs should keep the context too, so a test can assert one trace.
- How this relates to message lineage (decision-018): lineage stays the business-level correlation, tracing the
  technical one; document when to use which.
- Make the consumer observation a child of (or linked to) the producer's span, and keep retries and dead-lettering
  visible in the trace.

Suggested by an external review (2026-12-07).
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 With tracing configured, a trace that starts at an HTTP request continues through publishing and into the consuming handler on Kafka, Pub/Sub and SNS/SQS
- [ ] #2 Messages without trace context are consumed as before, starting a new trace
- [ ] #3 A test on each platform asserts that producer and consumer spans share a trace
- [ ] #4 The feature guide explains how tracing and message lineage relate and how to enable both
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
