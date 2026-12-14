---
id: decision-036
title: Put the generated call in the logging context
date: '2026-12-14'
status: accepted
related_tasks:
  - TASK-507
  - TASK-505
---

## Context

A log line written inside a generated service operation or event consumer did not say which aggregate, operation or
event it belonged to. `MessageLineage` was the only MDC writer, and only with `prefab.lineage.enabled=true`.

## Decision

1. **An `ObservationHandler` writes the MDC.** `LoggingContextObservationHandler` (`prefab-core`, registered by
   `ObservationConfiguration`) mirrors the `aggregate`, `operation`, `event.type` and `topic` tags of
   `prefab.service.operation` and `prefab.event.consume` as `prefab.aggregate`, `prefab.operation`, `prefab.event`
   and `prefab.topic` in `onStart`, and restores what was there in `onStop`. The generated code already starts and
   stops an observation around every call, `stop()` runs in `finally`, so restoration also holds when the call throws,
   and the keys cannot drift from the tags. The generated sources gain one line, not a second try/finally.
2. **On by default**, `prefab.logging.context.enabled=false` turns it off. The values are names from the application's
   model, not personal data, and cost one MDC write per key.
3. **Identifiers are opt-in.** `prefab.logging.context.aggregate-id` adds `prefab.aggregateId` and
   `prefab.logging.context.tenant` adds `prefab.tenant`, both off, because an aggregate or tenant ID can be personal
   data. Generated operations with a `String id` parameter put it on the observation *context* (not as a key value), so
   it never reaches metrics or traces whatever the option says; only this handler reads it. The tenant comes from the
   `TenantContextProvider` at call time.
4. **It needs the generated observations.** With `-Aprefab.observations.enabled=false` the MDC is not written; building a
   second mechanism for that case was not worth it.

## Alternatives rejected

- **Generate MDC code next to the observation.** Duplicates the try/finally in every service method and consumer.
- **Make the ID a high-cardinality key value.** Tracing handlers export those as span attributes, so the opt-in would
  have to be a compile-time switch.
