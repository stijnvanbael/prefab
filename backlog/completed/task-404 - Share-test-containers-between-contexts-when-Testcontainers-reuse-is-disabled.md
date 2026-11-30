---
id: TASK-404
title: Share test containers between contexts when Testcontainers reuse is disabled
status: Done
assignee: []
created_date: '2026-11-25 09:00'
labels:
  - test
  - bug
dependencies: []
references:
  - TASK-376
  - TASK-356
priority: medium
type: bug
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Found while checking the other container setups for TASK-376. Postgres, Kafka, Schema Registry, LocalStack and MongoDB
share one container per name and rely on Testcontainers reuse (`withReuse(true)`) to give a second Spring context in the
same JVM the container of the first. Reuse only works when `TESTCONTAINERS_REUSE_ENABLE=true` (or
`testcontainers.reuse.enable=true` in `~/.testcontainers.properties`). Without it `withReuse(true)` is ignored, the second
context tries to create a container with the already used name, and `removeStaleContainer` deliberately keeps the running
one, so Docker answers 409 (name conflict). The benchmark disables reuse (TASK-343, TASK-356), and so does any developer
who has not enabled it.

The failure is loud, not a hang, but it makes two cached containers contexts in one module impossible without reuse.
This was reasoned from the Testcontainers start path and could not be run where it was found (no Docker daemon).
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 Reproduce with two cached containers contexts and `TESTCONTAINERS_REUSE_ENABLE=false`, covered by a test
- [x] #2 Two cached containers contexts in one JVM start without a 409 and share the container, with and without reuse
- [x] #3 The fix never removes a container that another cached context still uses
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
**Cause.** With reuse disabled `withReuse(true)` is ignored, so the second context of a JVM built a new container with the
name of the running one; `removeStaleContainer` keeps a running container of the expected image, hence Docker 409.

**Fix.** `SharedTestContainers.getOrStart(name, image, factory)` keeps a JVM-wide registry of started containers per
name. A running registered container is returned as-is (nothing is removed or created); otherwise stale containers are
removed, the container is created from the factory, started under a lock and registered. Postgres, Kafka, Schema
Registry, LocalStack and MongoDB use it. Their `@Bean`s declare `destroyMethod = ""`: Spring would otherwise call
`close()` when one cached context is evicted and stop the container the other contexts still use (AC #3). Testcontainers'
resource reaper removes them at JVM end; with reuse enabled they stay, as before. The helper starts the container itself
so a cached one is never seen as "not started yet"; Spring's lifecycle start is then a no-op.

**Tests.** `SharedTestContainersTest` (unit, Mockito): same container for the same name, no stale removal while it
runs, replacement when stopped, separate names, never stopped. `PostgresContainerSharingIntegrationTest` (Docker): two
contexts share one Postgres container with reuse disabled and enabled. The Docker test could not be run where this was
implemented (no Docker daemon); it runs in CI.

**Docs.** `configuration.md` ("Container Names and Reuse"). Internal test-support change: no annotation, generated artefact
or API change, so no cheat sheet, recipe or benchmark update.
<!-- SECTION:NOTES:END -->
