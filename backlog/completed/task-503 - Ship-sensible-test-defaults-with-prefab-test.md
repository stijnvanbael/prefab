---
id: TASK-503
title: Ship sensible test defaults with prefab-test
status: Done
assignee: []
created_date: '2026-12-07 12:00'
labels:
  - testing
  - configuration
  - developer-experience
milestone: m-14
dependencies:
  - TASK-498
priority: low
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Every `application-test.yml` in the examples and the benchmark template repeats the same lines:

```yaml
spring.flyway.clean-disabled: false
prefab:
  flyway.auto-clean-on-mismatch: true
  dlt.retries.minimum-backoff-ms: 10      # after TASK-498
```

and the Avro + Kafka variants add `prefab.test.schema-registry.enabled: true`. These are the right defaults for a
throwaway test database and broker, and an application that forgets them gets slow retry tests or a failing migration
after editing an unreleased migration.

Contribute them from `prefab-test` as low-precedence defaults (an application value still wins), and enable the schema
registry container automatically when Avro and Kafka are on the classpath. Apply the Flyway clean defaults only when the
datasource is a container Prefab started, never when `spring-boot:test-run` or a test points at a real database.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 With `prefab-test`, tests get fast retries, Flyway clean-on-mismatch for Prefab-managed containers, and the schema registry when Avro and Kafka are present, without configuration
- [x] #2 Application properties override each default
- [x] #3 Flyway clean is never enabled for a datasource Prefab did not start
- [x] #4 The examples and benchmark template drop the repeated lines; the configuration reference documents the defaults
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [x] #1 All acceptance criteria are tested
- [x] #2 The build is green
- [x] #3 Code is clean (refactored)
<!-- DOD:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
- `PrefabTestEnvironmentPostProcessor` (registered in `spring.factories`, ordered last) adds a low-precedence
  `prefabTestDefaults` property source: `prefab.dlt.retries.minimum-backoff-ms=10`, and
  `prefab.test.schema-registry.enabled=true` when `AvroFormat` and `KafkaConfiguration` are on the classpath. The
  schema registry container still starts only in containers mode (`KafkaTestcontainerAutoConfiguration`). Spring Boot's
  `defaultProperties` source is always moved to the very end of the environment, so these defaults rank just above it.
- The Flyway defaults cannot be environment-level: they must hold only for a database Prefab started.
  `PostgresTestAutoConfiguration` registers `spring.flyway.clean-disabled=false` in the same `DynamicPropertyRegistrar`
  that points the datasource at the container, unless the application sets the property. With `prefab.test.containers=false`
  or a user-provided datasource, the registrar does not run, so Flyway keeps `clean-disabled=true`.
- `prefab.flyway.auto-clean-on-mismatch` could not use `@ConditionalOnProperty` any more (conditions are evaluated before
  dynamic properties exist). `FlywayChecksumMismatchMigrationStrategy` now always registers the strategy and decides
  when it runs: an explicit property wins; otherwise the reset is on only when a Prefab `PostgreSQLContainer` bean exists
  and `spring.datasource.url` points at its host and port. The bean is `@ConditionalOnMissingBean`, so an application's
  own `FlywayMigrationStrategy` is not joined by a second one.
- Verified: unit tests for the post-processor, the registrar default and the strategy decision (container, real database,
  explicit true/false, mismatch with and without cleaning); the showcase (Postgres, Kafka, schema registry on
  Testcontainers) passes `ProductIntegrationTest`, `PaymentIntegrationTest` and `ShipmentIntegrationTest` with no
  retry, Flyway or schema-registry configuration, and a throwaway test confirmed `clean-disabled=false`, the 10 ms
  backoff and the schema registry flag in that context.
- The repeated lines are gone from all examples and the benchmark template; empty `application-test.yml` files were
  deleted. The `avro-publish-and-handle` benchmark starter no longer sets the schema registry, so that task exercises
  the default. Docs: configuration reference (new "Test defaults" section), database migrations, cheat sheet row,
  testing recipe, changelog.
- Not touched: the Pub/Sub and SNS/SQS variants keep their `limit` and `maximum-backoff-ms` overrides; their Postgres and
  emulator tests were not run locally.
<!-- SECTION:NOTES:END -->
