---
id: TASK-471
title: Make CI builds run faster
status: To Do
assignee: []
created_date: '2026-12-05T14:32:46Z'
updated_date: '2026-12-07 12:00'
labels:
  - build
  - ci
milestone: m-14
dependencies: []
references:
  - .github/workflows/ci.yml
  - .github/scripts/ci_plan.py
priority: medium
type: chore
ordinal: 216000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
A pull request that touches `prefab-core` or the annotation processor takes 11-15 minutes in CI (measured on the runs of 2026-12-05, e.g. the TASK-464 PRs: 14 min). Almost all of it is one serial step.

Measured on the TASK-464 PR run (`ci.yml`, one `ubuntu-latest` job):

| Step | Time |
|---|---|
| Checkout, CI selection, JDK set-up | ~15 s |
| Build affected modules and prerequisites without tests (`install -am -DskipTests`) | ~55 s |
| Verify affected modules (`verify -pl $MODULES`, sequential reactor) | ~12.7 min |
| Documentation, boundary and release checks | ~10 s |

Slowest modules in the verify step: annotation processor 1:19, Kafka 1:16, showcase Postgres + Pub/Sub 1:16, Streams SNS/SQS backend 1:04, Streams Pub/Sub backend 1:00, showcase 56 s, REST frontend 45 s, prefab-test 37 s, showcase SNS/SQS 34 s. Most of these are container-backed tests (about 74 container starts in that run), and the reactor runs them one module at a time on a single runner.

`ci_plan.py` already limits the run to affected modules (TASK-384 shortened the local loop), but a change to a module near the root still selects nearly the whole reactor.

Options to evaluate, measured before and after:

- Split the verify step into parallel jobs (a matrix by module group, e.g. processor/core, messaging platforms, streams backends, showcase variants), each building its prerequisites from a shared cache or an uploaded local repository.
- Build the reactor in parallel (`-T 1C`) where modules and their container tests are independent; check that tests do not share fixed container names or ports (TASK-356).
- Run the slow annotation processor tests in parallel inside the JVM (JUnit parallel execution or surefire forks), if compile-testing allows it.
- Reuse containers across modules in one job (`TESTCONTAINERS_REUSE_ENABLE` is set already; check that reuse actually happens) and pre-pull images.
- Avoid compiling twice: the build step installs without tests, then `verify` compiles the affected modules again.

CI keeps verifying every affected module and contract (AGENTS.md), only faster.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Before and after timings of CI for a change to prefab-core and for a change to one leaf module are recorded in the task
- [ ] #2 A change to prefab-core verifies the same modules and contracts as before, in clearly less wall-clock time
- [ ] #3 Container-backed tests stay isolated when run in parallel (no shared container names or ports)
- [ ] #4 `backlog/docs/` describing the CI selection is updated if the workflow structure changes
<!-- AC:END -->
