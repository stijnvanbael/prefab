---
id: decision-032
title: Observe generated operations by default
date: '2026-12-12'
status: accepted
related_tasks:
  - TASK-505
  - TASK-366
  - TASK-508
  - TASK-525
---

## Context

TASK-366 added Micrometer observations around generated service operations and event-consumer invocations behind
`-Aprefab.observations.enabled` (default `false`). Almost every Spring Boot application already has
`micrometer-observation` through Actuator, which `prefab-rest` brings, and an observation without a handler or meter
registry records nothing. The opt-in therefore mostly meant applications missed operation metrics and traces they
would have wanted, and that the tracing work of TASK-508 and the security metrics of TASK-525 had nothing to build on
in a default application.

## Decision

Observations are on by default, in 1.1, not 2.0.

1. **`prefab-core` depends on `micrometer-observation`** (version from the Spring Boot BOM). That one artefact is the
   whole battery: Prefab adds no meter registry, no tracing bridge and no exporter. The application chooses where
   observations go by adding the registry or bridge it already uses; until then they record nothing.
2. **The option has three states.** Absent: on when `io.micrometer.observation.ObservationRegistry` is on the compile
   classpath (checked by the processor, so it follows what the application compiles against), off otherwise. `true`:
   always on. `false`: always off, with generated sources free of Observation API references, as before.
3. **`prefab-core` registers an empty `ObservationRegistry`** (`@ConditionalOnMissingBean`, after Boot's
   `ObservationAutoConfiguration`) so an application without Actuator still starts. Boot's registry, with the
   application's handlers and filters, wins when it exists.
4. **The in-memory Kafka bus of `prefab-test` supplies `kafka_receivedTopic`**, as a broker does. Observed consumers read
   the delivered topic from that header; it had never been exercised in an application before.

## Compatibility reasoning

- **Generated sources change.** A generated service gains an `ObservationRegistry` constructor argument and a Kafka
  consumer method gains a `topic` header parameter. Code that builds a generated service by hand (tests) or calls a
  generated consumer directly stops compiling. These are generated, not API-tier, types, and the fix is mechanical
  (`ObservationRegistry.NOOP`, or `=false`), but it is a break, so it is listed under Breaking Changes. No recipe: the
  right argument depends on the test, and `=false` is a build setting.
- **New meters and spans appear after the upgrade** for applications that have a meter registry or tracing bridge:
  `prefab.service.operation` and `prefab.event.consume`. An application with a metrics backend with per-meter limits
  or cost can drop them with a `MeterFilter` or `=false`.
- **Tag cardinality is bounded by the model.** `aggregate`, `operation`, `event.type` and `topic` come from the
  application's code and configuration, `outcome` has two values, and ids are never tags. Dynamic topics are bounded by
  the topics the application subscribes to.
- **Runtime cost without a handler** is one observation context per generated operation or consumed event. It was not
  benchmarked; a service call also costs a database round trip, which dominates it.

## Alternatives rejected

- **Stay opt-in.** Safe, but the default application misses what it most likely wants, and every later observability
  feature (TASK-508, TASK-525) would need its own opt-in.
- **Wait for 2.0.** The break is limited to hand-built generated types and has a one-line fix; holding it for a major
  release only delays the benefit.
- **Ship a registry (Prometheus or OTLP).** A backend is a deployment decision, and bundling one would add dependencies
  and endpoints the application did not ask for.
