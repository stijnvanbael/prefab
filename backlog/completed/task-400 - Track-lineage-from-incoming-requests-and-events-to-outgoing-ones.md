---
id: TASK-400
title: Track lineage from incoming requests and events to outgoing ones
status: Done
assignee: []
created_date: '2026-11-26 14:30'
labels:
  - core
  - events
  - observability
dependencies: []
references:
  - backlog/completed/task-302 - Opt-in-message-and-correlation-IDs-for-Prefab-streams.md
  - backlog/tasks/task-366 - Opt-in-Micrometer-observations-for-generated-operations-and-event-consumers.md
  - backlog/tasks/task-110 - Outgoing-webhook-delivery-Webhook.md
priority: medium
type: feature
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
As a developer operating a Prefab application, I want every outgoing event or request to be traceable to the
incoming request or event that caused it, so that I can follow a business flow through the application (and across
applications) and answer "why was this event published?" or "what did this request lead to?".

TASK-302 introduced message IDs and correlation IDs for Prefab **streams**. This task brings the same lineage model
to the rest of the application: generated REST endpoints, event handlers, published domain events and outgoing
requests.

### Concepts (aligned with TASK-302)
- **Message ID**: unique identifier of one incoming request, one consumed event or one published event, carried as
  metadata (HTTP header, broker message header), never in the payload.
- **Correlation IDs**: the message IDs of the incoming request(s) or event(s) that caused a message.

### Rules
1. An incoming HTTP request to a generated endpoint gets a message ID; an ID supplied by the caller is preserved.
2. A consumed event keeps its message ID; an event without one gets a random ID that is used within the application
   (not written back to the source).
3. Every event published while handling a request or event carries correlation IDs referring to that request or
   event, whether it is published from a `@Create`/`@Update` method, an `@EventHandler`, a `@Multicast` fan-out or
   user code using `EventPublisher`.
4. Outgoing requests made while handling a request or event (webhooks, TASK-110, and HTTP clients the application
   uses) carry the same lineage headers.
5. A message that does not originate from a request or event (scheduled job, startup data) has no correlation IDs;
   the metadata is absent rather than empty.
6. Lineage propagates across asynchronous boundaries the application controls (async commit, outbox, retries,
   dead-letter handling), so a retried or replayed event still points at its origin.
7. Lineage is available to user code (current message ID and correlation IDs) and to tests, and appears in logs
   through the MDC.

### Design questions to settle during analysis
- Opt-in or default; how it combines with TASK-302's stream switch so both use one header format.
- Relation to W3C Trace Context / OpenTelemetry (`traceparent`) and Micrometer tracing (TASK-366): reuse or bridge
  rather than invent a parallel mechanism where possible.
- Header names and representation per broker (Kafka, Pub/Sub, SNS/SQS) and for MongoDB/Postgres outbox rows.
- Carrying context across threads and virtual threads (`ScopedValue` rather than `ThreadLocal`).
- Whether lineage is persisted with aggregates (for example last-modifying message ID) or only travels with messages.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 An event published while handling a generated REST request carries a correlation ID equal to that request's message ID
- [x] #2 An event published by an event handler, including `@Multicast` fan-out, carries the consumed event's message ID as correlation ID, on every supported broker
- [x] #3 Outgoing requests made while handling a request or event carry the lineage headers
- [x] #4 Caller-supplied message IDs and IDs on consumed events are preserved, never overwritten
- [x] #5 Messages without a cause carry no correlation IDs
- [x] #6 Lineage survives retries, async commit and dead-letter handling, subject to the documented broker-managed dead-letter limitation for unmarked messages
- [x] #7 Current lineage is readable from user code and tests, and is in the logging MDC
- [x] #8 The header format is shared with stream tracing (TASK-302) and documented, with the decision on W3C Trace Context recorded as an ADR
<!-- AC:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
### Analysis
- TASK-302 established the shared wire contract: `prefab-message-id` and `prefab-correlation-ids` (comma-separated IDs), currently declared by the streams module. Core must own the neutral contract so generated REST/event code and streams use exactly the same names and encoding without introducing a reverse module dependency.
- Core publishers create broker messages in `GenericKafkaProducer`, `GenericPubSubPublisher`/`PubSubMessageEncoder`, and `GenericSnsPublisher`/`SnsMessageEncoder`. Generated Kafka listeners, Pub/Sub subscriptions, and SQS subscriptions currently discard the message metadata before invoking event handlers.
- Generated REST controllers are Spring MVC endpoints. A Servlet filter can provide request-wide lineage without changing generated controller signatures or altering generated source when the feature is disabled.
- `@AsyncCommit` and broker retries execute inside existing invocation scopes; Pub/Sub and SQS hand work to executors and need metadata restored in the worker. Broker retry/DLT flows should retain native headers/attributes rather than synthesize new IDs.

### Decisions
- Add `prefab.lineage.enabled` (default `false`) for request/event lineage. Keep `prefab.streams.tracing.enabled` as its existing stream opt-in; enabling either feature uses the exact same header constants and encoding.
- Incoming HTTP requests and consumed events get a context message ID: preserve the supplied ID, otherwise generate a UUID. Keep incoming correlation IDs readable in the context. Every newly published event or outgoing HTTP request gets a fresh message ID and correlates to the current context message ID; an invocation without a cause emits no correlation header.
- The project compiles with Java 21, where `ScopedValue` is not a stable API. Use a lexically scoped `ThreadLocal`, restoring context and MDC in `finally`; explicitly wrap application-controlled asynchronous work. Expose a small public read API to application code.
- Automatically propagate through Spring-managed `RestTemplate` and `RestClient` builders. The framework cannot intercept arbitrary clients created outside Spring or direct JDK/third-party clients; document the boundary.
- Message lineage is distinct from W3C Trace Context. Do not synthesize or rewrite `traceparent`; Micrometer tracing can bridge these concepts in a separate, explicit integration.
- Transport-specific retry/dead-letter behavior remains owned by each broker. Existing IDs and correlation attributes must survive retries and forwarding. For an unmarked Kafka record, use a deterministic UUID derived from its topic, partition and offset (a user-approved exception to random IDs) so retries, replay and dead-letter forwarding share the same identity without modifying the source. Coordinates are scoped to a Kafka cluster, so identical coordinates on different clusters can collide. With user approval, Pub/Sub and SQS also derive a deterministic fallback from the broker message ID when available, preserving identity on redelivery; if the broker ID is absent, use a random ID per delivery. Broker-managed dead-letter forwarding cannot attach an internally derived ID and may assign a different broker ID, so replay through a dead-letter queue cannot be guaranteed to retain it without durable storage.
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
- Implemented shared lineage headers and opt-in request, generated-consumer, publisher and Spring HTTP-client propagation; the in-memory bus retains metadata across after-commit delivery and mirrors SNS notification attributes.
- Pub/Sub and SQS derive a fallback ID from the broker message ID, stable across redelivery when present; broker-managed dead-letter forwarding may assign a different ID. Unmarked Kafka records use a deterministic UUID from record coordinates, stable through retries and dead-letter forwarding; identical coordinates on different clusters can collide. No transport writes a generated ID back to its source.
- Verified in-memory generated REST, Kafka multicast and async commit; Pub/Sub and SQS retry handling; Kafka dead-letter header forwarding; stream outbox relay and codec round-trip. No local container-dependent tests are permitted; real broker and durable-store verification must run in CI.
- Rebased onto TASK-408's serialization-format refactor and retained both format metadata and lineage in Pub/Sub and SNS messages. The benchmark reference passed and the unmodified starter failed specifically for missing lineage, using standalone in-memory workspaces; the benchmark CLI itself could not complete its Windows workspace cleanup.
- After rebasing onto TASK-428, the focused non-container Maven suite passed across core, generated consumers, streams, in-memory messaging and the showcase, including `RecipeDocumentationTest` and `WorkspaceFactoryTest`. Broker/container integration remains for CI. IntelliJ's project build timed out; Maven compilation passed.
- PR #288 CI follow-up: the isolated Pub/Sub and SQS SpEL tests create their Spring contexts without Boot auto-configuration. Register the real lineage configuration in those fixtures so the generated subscribers get the same default-disabled service as in a Prefab application.
<!-- SECTION:NOTES:END -->
