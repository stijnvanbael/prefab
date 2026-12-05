---
id: TASK-459
title: Unify dead-letter and retry configuration properties across messaging platforms
status: To Do
assignee: []
created_date: '2026-12-05 12:00'
labels:
  - messaging
  - configuration
  - bug
milestone: m-11
dependencies: []
priority: high
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Found in the pre-1.0 API audit of 2026-12-05 (decision-020).

The dead-letter and retry properties have different names per platform, so documented properties are silently ignored:

| Setting | Documented (`configuration.md`, `@EventHandlerConfig`) | Kafka default error handler (`KafkaConfiguration`) | Pub/Sub (`PubSubUtil`), SNS/SQS (`SqsUtil`) |
|---|---|---|---|
| Dead-letter topic | `prefab.dlt.topic.name` | `prefab.dlt.topic.name` | `prefab.dlt.name` |
| First backoff | `prefab.dlt.retries.minimum-backoff-ms` | `prefab.dlt.retries.initial-interval-ms` | `prefab.dlt.retries.minimum-backoff-ms` |
| Maximum backoff | `prefab.dlt.retries.maximum-backoff-ms` | `prefab.dlt.retries.max-interval-ms` | `prefab.dlt.retries.maximum-backoff-ms` |
| Multiplier | `prefab.dlt.retries.backoff-multiplier` | `prefab.dlt.retries.multiplier` | `prefab.dlt.retries.multiplier` |

Kafka consumers with `@EventHandlerConfig` get the documented names through `KafkaConsumerConfigWriter`; consumers
without it fall back to `defaultKafkaErrorHandler`, which reads the other names. `prefab.dlt.non-retryable-exceptions`
(Kafka) is not documented. Other properties that are read but not in `configuration.md`: `prefab.streams.state.*`,
`prefab.streams.processing-guarantee`, `prefab.openapi.*` and `prefab.flyway.auto-clean-on-mismatch`.

After 1.0 a rename needs the old names supported for all of 1.x, so settle the names now: every platform reads the
documented names, the undocumented aliases are removed (breaking change with a changelog entry; an OpenRewrite recipe
for `application.properties`/`.yml` if feasible), and `configuration.md` lists every `prefab.*` property.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Kafka, Pub/Sub and SNS/SQS read the same dead-letter and retry property names, with and without `@EventHandlerConfig`
- [ ] #2 A test per platform proves each documented dead-letter and retry property takes effect
- [ ] #3 `configuration.md` lists every `prefab.*` property that a runtime artifact reads, and a test keeps the list complete
- [ ] #4 The removed property names are a breaking change in `CHANGELOG.md` with a recipe or `Not automated:` reason, also listed in `upgrading.md`
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
