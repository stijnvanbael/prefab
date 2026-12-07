---
id: TASK-503
title: Ship sensible test defaults with prefab-test
status: To Do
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
- [ ] #1 With `prefab-test`, tests get fast retries, Flyway clean-on-mismatch for Prefab-managed containers, and the schema registry when Avro and Kafka are present, without configuration
- [ ] #2 Application properties override each default
- [ ] #3 Flyway clean is never enabled for a datasource Prefab did not start
- [ ] #4 The examples and benchmark template drop the repeated lines; the configuration reference documents the defaults
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
