---
id: TASK-356
title: Isolate reused test containers by container name
status: Done
assignee: []
created_date: '2026-11-22 19:45'
updated_date: '2026-12-07 12:00'
labels:
  - test
  - bug
  - agents
milestone: m-14
dependencies: []
priority: medium
type: bug
ordinal: 201000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
`prefab-test` lets applications choose container names (`prefab.test.postgres.container-name`, `...kafka...`, etc.)
and enables Testcontainers reuse. Reuse, however, finds an existing container by a hash of its configuration, and the
name is applied with `withCreateContainerCmdModifier`, which is not part of that hash. Two builds that configure
different container names therefore still reuse the same running container ("Reusing container with ID ..."). When one
of them removes "its" container (by name, via `removeStaleContainer`, or at the end of a run), the other loses its
database or broker mid-test.

Found by the TASK-343 benchmark, which runs two attempts in parallel with per-slot container names: hidden tests failed
with "Connection refused" / "terminating connection due to unexpected postmaster exit". The benchmark now disables
reuse as a workaround. The same happens to developers running builds of two projects, or two worktrees, in parallel.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 Containers with different configured names are never reused for each other (for example by adding the name as a label or another hash-relevant setting)
- [x] #2 Covered by a test with two configurations using different names
- [x] #3 The benchmark can enable reuse again without cross-slot interference
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
**Cause.** Testcontainers finds a reusable container by a hash of the create command. The name is set through a
create-command modifier, and the Docker name is not serialised into that hash, while labels are.

**Fix.** `SharedTestContainers.getOrStart` now passes every container it creates through `named(container, name)`,
which sets the Docker name and the label `prefab.test.container-name=<name>`. Postgres, MongoDB, Kafka, Schema Registry
and LocalStack therefore no longer match a running container with another name; the callers no longer set the name
themselves. The Pub/Sub emulator does not use reuse and keeps its own (already unique) name. A container started by an
earlier version has no label, so it is not matched once; the stale-container removal only touches the configured name.

**Benchmark (AC #3).** `BenchmarkRunner.slotEnvironment` sets `TESTCONTAINERS_REUSE_ENABLE=true` again; the harness
already removes the slot's containers by name before and after each attempt, which is what cleans reused containers up.
`benchmark.md` is updated.

**Tests.** `SharedTestContainersTest`: different names give different labels, the Docker name is still applied, and
`getOrStart` names the container after its registry key. `PostgresContainerNameIsolationIntegrationTest` (Docker)
enables reuse, starts Postgres under two different names and asserts two different container IDs. Verified on a real
Docker daemon, including that it catches the bug: with the label removed from `SharedTestContainers.named`, the two
names share one container and the test fails; with it, they do not. `PostgresContainerSharingIntegrationTest` still
passes. The Docker images were pulled through a registry mirror because Docker Hub rate limited the sandbox.

**Docs.** `configuration.md` ("Container Names and Reuse"), `benchmark.md`, changelog (bug fix). Internal test-support
change: no annotation, generated artefact or public API change, so no cheat sheet, recipe or new benchmark task.
<!-- SECTION:NOTES:END -->
