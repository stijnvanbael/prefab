---
id: TASK-366
title: Opt-in Micrometer observations for generated operations and event consumers
status: Done
assignee: []
created_date: '2026-11-23 12:00'
labels:
  - observability
  - feature
dependencies: []
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Generated services, repositories and event consumers only emit `log.debug` lines. Adopters who want latency,
throughput and error metrics or traces per aggregate operation must either add Spring AOP around generated beans
or take over the generated classes. Found by the TASK-324 extension-point spike (decision-009, scenario 11).

Add an opt-in Micrometer `Observation` around each generated service operation and each generated event consumer
invocation, with low-cardinality tags (aggregate, operation, outcome; event type and topic for consumers). Reuse
Spring Boot's `ObservationRegistry`; do not add a dependency for applications that do not enable it.

Out of scope: stream-processing tracing (TASK-302), custom metric names per operation, high-cardinality tags such
as aggregate ids.
<!-- SECTION:DESCRIPTION:END -->

## Analysis

Use the annotation-processor option `prefab.observations.enabled` (default `false`) so applications only compile
generated Micrometer references when they opt in. Emit `prefab.service.operation` observations tagged with
`aggregate`, `operation` and `outcome`, and `prefab.event.consume` observations tagged with `aggregate`,
`event.type`, `topic` and `outcome`. Consumer topic tags must use the actual delivered topic, including when
subscriptions are resolved dynamically. Keep Spring's `ObservationRegistry` constructor-injected and rely on
ordinary Spring observation handlers/filters. Preserve default generated output exactly and document the option and
observation contract in configuration and extension-point guides.

## Implementation Notes

Implemented `prefab.observations.enabled` as an opt-in javac processor option. The shared observation writer wraps
generated service methods and consumer invocations, recording the documented name and low-cardinality tags, marking
runtime exceptions and errors, and rethrowing them unchanged. Kafka uses the received-topic header; Pub/Sub and
SNS/SQS pass the resolved subscription topic to each invocation. Registry injection and generated Micrometer
references are omitted when the option is disabled. Configuration and extension-point documentation now describe
the option and contract.

The annotation-processor test verifies default and explicit-disabled generated sources are identical. Enabled source
generation tests cover services and all three consumer integrations, including success/error recording and topic
forwarding. No runtime broker/database test is added; service generation is shared across persistence backends.

The app-developer cheat sheet entry, recipe, benchmark task, and any affected generated agent context should be
updated when this feature is merged to `main`, in line with the living-document rule.

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 With the option off (default) generated sources and runtime behaviour are unchanged; a test proves byte-identical output.
- [x] #2 With the option on, every generated service operation and event-consumer invocation is wrapped in an observation with documented name and low-cardinality tags, recording errors.
- [x] #3 Applications supply `ObservationHandler`s / `ObservationFilter`s as ordinary Spring beans; no Prefab-specific SPI is added.
- [x] #4 Works for Kafka, Pub/Sub and SNS/SQS consumers and for PostgreSQL and MongoDB backed services; tests cover success and failure tags.
- [x] #5 The option and observation names are documented in configuration.md and the extension point guide.
<!-- AC:END -->
