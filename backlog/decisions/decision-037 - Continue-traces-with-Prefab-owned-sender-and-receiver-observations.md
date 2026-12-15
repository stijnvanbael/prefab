---
id: decision-037
title: Continue traces with Prefab-owned sender and receiver observations
date: '2026-12-15'
status: accepted
related_tasks:
  - TASK-508
  - TASK-505
  - TASK-507
---

## Context

Generated services and consumers are observed by default (decision-032), but the trace stopped at the broker: no
publisher wrote trace context into Kafka headers, Pub/Sub attributes or SNS message attributes, and no consumer read
it, so an HTTP request that publishes an event and the handler that consumes it were two unrelated traces.
`prefab-core` only carries `micrometer-observation`; Prefab bundles no tracer.

## Decision

1. **Prefab owns the propagation on all platforms.** Spring Kafka's template and listener observations cover Kafka
   only, Spring Cloud GCP and Spring Cloud AWS offer nothing comparable, and a dead-letter publish through an observed
   Kafka template starts a new trace (the observation has no parent in the error handler and the template overwrites
   the copied `traceparent`). One mechanism, tested the same way on three platforms and the in-memory bus, is simpler to
   explain than three.
2. **Tracer-neutral through the observation API.** A publisher runs inside a `prefab.event.publish` observation with a
   `SenderContext` whose carrier is a map. The application's `PropagatingSenderTracingObservationHandler` (added by
   Spring Boot's tracing auto-configuration, for the OpenTelemetry and Brave bridges alike) writes the trace context
   with its configured propagator into the carrier, and the publisher adds the entries to the message next to the
   lineage headers. No bridge, no entries, no change to the messages.
3. **Consumers read the headers they already have.** Every generated consumer handles a message inside
   `MessageLineage.runWithIncoming(headers, ...)`. That call now also binds the raw headers to the thread
   (`IncomingMessage`), also when lineage is off, and the generated `prefab.event.consume` observation is created with
   `IncomingMessage::receiverContext`, a `ReceiverContext` over those headers. The generated signatures do not change;
   a direct call or a message without trace context gets an empty carrier and a new trace.
4. **Generated observations open a scope.** They used to `start()` only, so nothing running inside was their child and a
   chain `request -> service operation -> publish -> consume -> publish` broke after the first hop. They now open and
   close a scope around the body.
5. **Retries and dead-lettering come for free.** Each delivery attempt runs the generated consumer again (its own
   consume span, `outcome=error` when it failed), and the dead-letter mechanisms of the three brokers keep the original
   headers, so the dead-letter consumer joins the trace of the publisher.
6. **Tracing and lineage stay separate.** Lineage (decision-018) is the business correlation: stable message IDs and
   causes, independent of a tracing backend and of sampling. Tracing is the technical correlation. They use different
   headers, are enabled separately and neither generates the other's.

## Compatibility reasoning

- **Nothing breaks.** Generated consumer signatures are unchanged; the public constructors of the publishers and the
  in-memory bus remain, delegating with tracing disabled. The `MessageTracing` bean is optional for the in-memory bus.
- **New observations appear** for applications with a tracing bridge or meter registry: `prefab.event.publish` (tags
  `platform`, `topic`, `event.type`, `outcome`, all bounded by the model). `ObservationPredicate` or a `MeterFilter`
  drops them.
- **Messages gain headers** (`traceparent`, `tracestate`, or `b3`, and `baggage` when configured) only when a bridge
  samples the request. SNS allows ten message attributes per message, so a large `baggage` can exceed that: documented.

## Alternatives rejected

- **Spring Kafka observation support plus per-platform code.** Three mechanisms, and the dead-letter trace breaks on Kafka.
- **A `Propagator` dependency in `prefab-core`.** Forces a tracing dependency on every application and still needs a
  tracer to inject from; the observation API reaches the same result through whatever bridge is present.
- **A second, linked consume span.** Links need the tracer API as well; the parent/child relation is what the debugging
  use case wants, and a `ReceiverContext` gives it for free.

## Not covered

- Prefab Streams (`prefab-streams-*`) uses its own message identity headers and does not propagate trace context yet.
