---
id: TASK-508
title: Continue traces across Kafka, Pub/Sub and SNS/SQS
status: Done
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
Generated services and consumers create Micrometer observations (on by default since TASK-505)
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

## Analysis

- **Spring's own observation support is not enough.** `KafkaTemplate`/listener observations only cover Kafka, and a
  dead-letter publish through an observed template starts a new trace (the observation has no parent in the error
  handler, and the template overwrites the copied `traceparent`). Spring Cloud GCP and Spring Cloud AWS offer nothing
  comparable. One Prefab-owned mechanism for all three platforms and the in-memory bus is simpler to explain and test.
- **Only `micrometer-observation` is available in `prefab-core`** (decision-032: no tracer bundled). The tracer-neutral
  way to propagate context is a `SenderContext`/`ReceiverContext` observation: the application's tracing bridge
  (`PropagatingSenderTracingObservationHandler` / `PropagatingReceiverTracingObservationHandler`) injects into and
  extracts from the carrier with whatever propagator it is configured with (W3C, B3). Without a bridge nothing is
  written and nothing is read.
- **Producer:** a `prefab.event.publish` observation (`SenderContext`, kind producer) around encoding and sending in
  `GenericKafkaProducer`, `GenericPubSubPublisher`, `GenericSnsPublisher` and `InMemoryEventBus`. The injected headers
  are added to the Kafka record headers, Pub/Sub attributes and SNS message attributes next to the lineage headers.
- **Consumer:** every generated consumer already runs inside `MessageLineage.runWithIncoming(headers, ...)` with the
  Kafka headers, Pub/Sub attributes or SQS/SNS attributes. That call now also binds the raw headers to the thread
  (`IncomingMessage`), also when lineage is off, and the generated `prefab.event.consume` observation is created with a
  `ReceiverContext` whose carrier is those headers. No generated signature changes. A consumer without headers (a
  direct call, a message without trace context) gets an empty carrier and starts a new trace.
- **Scopes:** generated observations only `start()`ed, so nested work never saw them as the current observation. They
  now open a scope, which makes `HTTP request -> service operation -> publish` and `consume -> handler -> publish`
  nest.
- **Retries and dead-lettering:** each delivery attempt runs the generated consumer again, so each is its own
  `prefab.event.consume` observation (with `outcome=error`) under the producer span. Kafka's dead-letter recoverer, the
  Pub/Sub dead-letter policy and the SQS redrive policy keep the original headers, so the dead-letter consumer joins
  the same trace.
- **Lineage versus tracing:** lineage (decision-018) stays the business correlation (message ids that survive across
  sampling and without a tracer); tracing is the technical one (timing, parentage). They use different headers and
  can be enabled independently.

## Implementation Notes

- Decision recorded in decision-037. `prefab-core`: `MessageTracing` (publisher support, `prefab.event.publish`
  observation with a `SenderContext`, bean from `MessageTracingConfiguration`, `ObservationRegistry` optional) and
  `IncomingMessage` (headers of the handled message bound by `MessageLineage.runWithIncoming`, `receiverContext()`
  for the generated consumer).
- Publishers: `GenericKafkaProducer`, `GenericPubSubPublisher`, `GenericSnsPublisher` and `InMemoryEventBus` add the
  carrier entries to the record headers, attributes, message attributes and bus headers. The old constructors remain and
  delegate with `MessageTracing.disabled()`.
- Generated code: `ObservationCodeWriter` creates the consume observation from `IncomingMessage::receiverContext` and
  opens a scope for service and consume observations; golden checks in the Kafka, Pub/Sub, SNS/SQS and REST writer
  tests.
- Tests: `MessageTracingTest`, `IncomingMessageTest`, `MessageTracingConfigurationTest` (core, real Micrometer tracing
  handlers with the OpenTelemetry bridge and W3C propagation through `TestTracing`, shared as part of the core
  test-jar); `GenericKafkaProducerTracingTest`, `GenericPubSubPublisherTracingTest`, `GenericSnsPublisherTracingTest`
  (each platform: producer and consumer spans share a trace, a message without context starts a new one);
  `InMemoryEventBusTracingTest`; and `TraceContinuationIntegrationTest` in the showcase, which every variant
  (Kafka, Pub/Sub, SNS/SQS, MongoDB, in-memory) runs against its own broker: request -> service operation -> publish ->
  generated consumer in one trace.
- Found while testing: `KafkaStartupDiagnosticsTest` showed that a context without the core auto-configurations has no
  `MessageTracing`; the in-memory bus therefore takes it as optional. `prefab-test` cannot depend on the core
  test-jar (its `CoreMarker` test configuration leaks into the conformance tests), so the bus test uses a minimal
  handler instead of `TestTracing`.
- Docs: feature guide (distributed tracing across brokers, tracing versus lineage), extension-point guide §8.9 and
  matrix, cheat sheet row, publishing-events recipe rule, changelog (new feature; no breaking change, so no upgrade
  recipe).
- Not done: a benchmark task. The benchmark workspaces generate their pom from the list of Prefab modules, so a task
  that asks for a third-party tracing bridge cannot be expressed without extending the harness; the feature needs one
  dependency and no code, and the cheat sheet row and recipe rule tell an agent not to copy trace headers by hand.
- Not done: Prefab Streams does not propagate trace context (documented).

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 With tracing configured, a trace that starts at an HTTP request continues through publishing and into the consuming handler on Kafka, Pub/Sub and SNS/SQS
- [x] #2 Messages without trace context are consumed as before, starting a new trace
- [x] #3 A test on each platform asserts that producer and consumer spans share a trace
- [x] #4 The feature guide explains how tracing and message lineage relate and how to enable both
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [x] #1 All acceptance criteria are tested
- [x] #2 The build is green
- [x] #3 Code is clean (refactored)
<!-- DOD:END -->
