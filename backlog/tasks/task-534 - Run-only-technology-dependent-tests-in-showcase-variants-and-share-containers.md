---
id: TASK-534
title: Run only technology-dependent tests in showcase variants and share containers
status: To Do
assignee: []
created_date: '2026-12-10 12:00'
labels:
  - ci
  - testing
  - examples
milestone: m-14
dependencies: []
references:
  - backlog/completed/task-530 - Spike-CI-and-release-build-duration-and-log-noise.md
  - examples/showcase-variant-parent/pom.xml
  - backlog/completed/task-404 - Share-test-containers-between-contexts-when-Testcontainers-reuse-is-disabled.md
  - backlog/tasks/task-487 - Stabilise-test-containers-on-Podman-and-Windows.md
priority: medium
type: chore
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Found by the spike TASK-530. The four showcase variants (`showcase-mongodb`, `-pubsub`, `-sns-sqs`, `-inmemory`)
copy the hand-written showcase sources **and tests** and run all of them again: 144-171 tests each, 122 s of wall
clock in a full CI run, on top of the 56 s of `showcase` itself. Most of those tests exercise code that does not
depend on the technology under test (validation, REST contracts, security rules, documentation endpoints, mappers).
What a variant has to prove is that persistence, messaging and streams work on that technology.

Containers are the other half: a full run starts 31 containers (68 s) and pulls nine images, yet only Postgres and
SNS use `withReuse(true)`, and the CI log shows one reuse against 8 `postgres:18.6-alpine` creations. One conformance
test (`ShipmentDispatchedEventConformanceTest`, 35.8 s) starts Kafka and Schema Registry for a single test.

Decide and implement:

1. **Inventory**: classify every copied showcase test as technology-dependent (touches a repository, a publisher or
   subscriber, a stream, a generated infrastructure class) or independent. Record the list in the task notes.
2. **Variants run the dependent tests only** (for example through a JUnit tag or by copying a subset), the independent
   ones run once in `showcase`. The capability and coverage matrix (TASK-337.02) must still show every capability
   proven on every technology it claims.
3. **Containers**: evaluate sharing per module and per job: `withReuse(true)` for Kafka, Schema Registry, MongoDB,
   LocalStack and the Pub/Sub emulator as for Postgres (only effective when reuse is enabled, as CI does); one shared
   container per technology for the test classes of a module; the conformance test reusing the module's existing
   Kafka. Keep tests repeatable and isolated (TASK-067, TASK-092): shared infrastructure needs per-test topics, queues,
   databases or cleanup, and a failure must never depend on test order.

Expected saving: up to 2 minutes of wall clock, to be measured. This does not remove container-backed tests that
verify a technology; it removes repetition.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 The classification of the showcase tests is recorded in the task notes
- [ ] #2 Technology-independent showcase tests run once; each variant keeps every test that proves its technology
- [ ] #3 The coverage matrix still shows every capability proven on each technology it claims; `backlog/docs/` and the showcase documentation describe how a test is classified
- [ ] #4 Container reuse or sharing is evaluated per technology; the notes list what was shared, what was not and why
- [ ] #5 Tests stay isolated and repeatable (run twice in a row, and in a different order, both pass)
- [ ] #6 Before and after timings of the variant modules and of a full run are recorded
<!-- AC:END -->
