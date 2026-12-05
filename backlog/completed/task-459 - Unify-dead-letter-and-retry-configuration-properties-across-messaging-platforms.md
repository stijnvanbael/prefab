---
id: TASK-459
title: Unify dead-letter and retry configuration properties across messaging platforms
status: Done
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
- [x] #1 Kafka, Pub/Sub and SNS/SQS read the same dead-letter and retry property names, with and without `@EventHandlerConfig`
- [x] #2 A test per platform proves each documented dead-letter and retry property takes effect
- [x] #3 `configuration.md` lists every `prefab.*` property that a runtime artifact reads, and a test keeps the list complete
- [x] #4 The removed property names are a breaking change in `CHANGELOG.md` with a recipe or `Not automated:` reason, also listed in `upgrading.md`
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [x] #1 All acceptance criteria are tested
- [x] #2 The build is green
- [x] #3 Code is clean (refactored)
<!-- DOD:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
- Kafka (`defaultKafkaErrorHandler`), Pub/Sub (`PubSubUtil`) and SNS/SQS (`SqsUtil`) now read `prefab.dlt.topic.name`,
  `prefab.dlt.retries.{limit,minimum-backoff-ms,maximum-backoff-ms,backoff-multiplier}`; the aliases
  `prefab.dlt.name`, `...retries.multiplier`, `...initial-interval-ms` and `...max-interval-ms` are removed. Generated
  `@EventHandlerConfig` code already used the documented names, so with and without it behave the same now.
- Tests per platform bind the documented properties through an `ApplicationContextRunner`:
  `KafkaDeadLetterPropertiesTest`, `PubSubUtilDeadLetterPropertiesTest`, `SqsUtilDeadLetterPropertiesTest`. `PubSubUtil`
  and `SqsUtil` got package-private `retryTemplate()` and dead-letter name accessors for them.
- `configuration.md` lists every runtime `prefab.*` property (`prefab.dlt.non-retryable-exceptions`, `prefab.full-text.language`,
  `prefab.streams.*`, `prefab.openapi.*`, `prefab.flyway.auto-clean-on-mismatch`, `prefab.mock-schema-registry.enabled`,
  `prefab.test.*`). `ConfigurationReferenceTest` (`api-boundary`) scans the runtime artifacts' sources for `${prefab.*}`
  placeholders, quoted keys, `@ConditionalOnProperty` and `@ConfigurationProperties` prefixes and fails on an
  undocumented one or a revived alias.
- Recipe `MigrateDeadLetterProperties` renames the four aliases in `.properties` and `.yml` files (YAML keeps `topic.name`
  as one dotted key, which Spring binds the same). Changelog entry and `upgrading.md` row added. Environment variables and
  command-line arguments are not covered.
- No cheat sheet, recipe or benchmark change: none of them mentions `prefab.dlt.*`; the configuration table is the
  reference.
<!-- SECTION:NOTES:END -->
