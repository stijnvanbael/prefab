---
id: decision-018
title: Message lineage and trace context
date: '2026-11-26'
status: accepted
related_tasks:
  - TASK-400
  - TASK-302
  - TASK-366
---

## Context

Applications need to identify the incoming message that caused an event or HTTP request. Prefab Streams
already defines message and correlation headers, while distributed tracing tracks spans rather than business
message causality. Transport retries and application-managed executors introduce separate context boundaries.

## Decision

- Opt in with `prefab.lineage.enabled`; stream tracing retains its independent switch. Both use
  `prefab-message-id` and comma-separated `prefab-correlation-ids`.
- Preserve an incoming message ID or assign an internal UUID when absent. A newly published message gets its
  own ID and points to the current incoming message. Do not persist lineage on aggregates.
- The project targets Java 21, where `ScopedValue` is not a stable API. Bind context lexically with a
  `ThreadLocal` and restore it and MDC on exit. Explicitly capture context for application-managed executors.
- Lineage and W3C Trace Context serve different purposes. Do not create or alter `traceparent`; a future
  Micrometer/OpenTelemetry bridge must be explicit.
- Preserve existing metadata during broker retries and dead-letter forwarding. With user approval, unmarked
  Kafka records use a deterministic UUID derived from topic, partition and offset, instead of a random ID;
  identical coordinates on different Kafka clusters can collide. Retries and dead-letter records retain that ID
  without modifying the source. Unmarked Pub/Sub and SQS messages similarly derive an ID from the broker's
  message ID when available, falling back to a random ID per delivery otherwise. Broker-managed dead-letter
  forwarding cannot attach an internally derived ID and may assign a different broker ID, so replay identity
  is not guaranteed without durable storage.

## Consequences

Metadata is interoperable with stream tracing without coupling application lineage to the stream switch.
Automatic HTTP propagation is limited to Spring-managed `RestTemplate` and `RestClient.Builder` beans; other
clients and unwrapped asynchronous work need explicit integration.
