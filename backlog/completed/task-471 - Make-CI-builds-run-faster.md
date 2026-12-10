---
id: TASK-471
title: Make CI builds run faster
status: Done
assignee: []
created_date: '2026-12-05T14:32:46Z'
updated_date: '2026-12-10 12:30'
labels:
  - build
  - ci
milestone: m-14
dependencies:
  - TASK-531
  - TASK-532
references:
  - .github/workflows/ci.yml
  - .github/scripts/ci_plan.py
  - backlog/completed/task-530 - Spike-CI-and-release-build-duration-and-log-noise.md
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

### Update from the spike TASK-530 (2026-12-10)

Measured on the full run for the 1.0.0 commit (run 48520971199, 17:30 wall clock): prerequisite build 2:47, verify
12:28 (3,645 tests, 625 s of summed test-class time, 31 container starts of 68 s in total, nine image pulls of 56 s in
total), a third whole-reactor build 1:50. The verify step is therefore test-bound: parallelism is the structural lever.
The spike removed the cheaper items from this task and moved them to their own tasks; do those first so the baseline
is lean and the gain of parallelism is measured on what remains:

- TASK-531 removes 60 s of timeouts in `KafkaConfigurationTest`.
- TASK-532 removes the repeated reactor builds and moves image pulls into the background.
- TASK-534 removes repeated showcase variant tests and shares containers.
- TASK-536 removes a 30 s JVM exit hang in `streams-pubsub`.

What remains here, with the facts from the spike:

- Nothing runs in parallel: one Maven thread, test classes run sequentially in one fork per module, one job on a
  4-vCPU runner (the repository is public). Candidate split into parallel jobs by module group: annotation processor
  and core (1:20 + 0:07), messaging platforms (`kafka` 1:16, `pubsub`, `sns-sqs`), streams backends (`streams-sns-sqs`
  1:04, `streams-pubsub` 1:00, `streams-postgres`, `streams-mongodb`), showcase variants (~3:00 together), the rest.
- The annotation processor suite is 770 small compile-testing tests (48.5 s locally, median 47 ms, none above 0.5 s):
  it has no slow test to fix, so JUnit parallel execution (`junit.jupiter.execution.parallel.enabled`, class level)
  is the option; check that compile-testing and the processors' static state allow it.
- The module graph has independent branches, so `-T` is plausible, but the container-backed modules start Postgres,
  Kafka and LocalStack on the same Docker daemon: check memory (16 GB on the runner) and that no test relies on a fixed
  container name or port (TASK-356).
- Target: verify step below 6 minutes for a full run after the dependencies above and this task, with the same
  modules and contracts verified.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 Before and after timings of CI for a change to prefab-core and for a change to one leaf module are recorded in the task
- [x] #2 A change to prefab-core verifies the same modules and contracts as before, in clearly less wall-clock time
- [x] #3 Container-backed tests stay isolated when run in parallel (no shared container names or ports)
- [x] #4 `backlog/docs/` describing the CI selection is updated if the workflow structure changes
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
### Analysis (2026-12-10)

TASK-531 and TASK-536 are merged and TASK-532 (single reactor build, background image pulls) is on `main`, so the
baseline is lean. TASK-534 is still open; its gain (fewer variant tests) lands on top of this change.

Options evaluated:

| Option | Result |
|---|---|
| Parallel jobs by module group | **Done.** The only option that scales, and it keeps container tests apart (see below). |
| `mvn -T` in one job | **Rejected.** The container helpers use fixed container names (`TestContainerNameResolver`, `prefab-<type>-<application name>`, `SharedTestContainers`), so two modules with the same application name would fight over one container on one Docker daemon (TASK-356 is still open). Separate runners have separate daemons, which gives the isolation by construction (AC #3). Memory is also shared on one runner. |
| JUnit parallel execution in the annotation processor | **Rejected.** Measured locally with `junit.jupiter.execution.parallel.enabled=true`, class-level concurrency: `ServiceKeyValidationTest`, `PluralAggregateTest`, `RangeFilterTest`, `GeneratedCodeMarkerTest` and others fail, the processors and the compile-testing harness share static state. |
| Surefire forks in the annotation processor | **Done** (`forkCount=2`): 770 tests, 85 s to 62 s locally on 4 cores; four forks were slower (71 s) than two. |
| Reuse containers across modules | Not pursued here: modules run in separate JVMs and only Postgres/SNS/Mongo/Kafka helpers reuse; belongs to TASK-534. |
| Avoid compiling twice | The prerequisite build skips Javadoc and sources (default `development` profile) and `verify` finds up-to-date classes. The release-profile build (Javadoc, sources) now runs only in the release job, when release inputs changed. |

### Design

- `ci.yml` is split into `plan` (selection, outputs a job matrix), `verify` (matrix, one job per module group),
  `upgrade-recipe`, `contracts` (documentation and boundary), `release` (release-profile reactor and bundle guards) and
  `build`, a final job that keeps the `build` check name and fails when any other job failed or was cancelled.
- `ci_plan.py` assigns the selected modules to groups (`GROUPS`, fallback `other`, so no module is ever dropped) and
  emits the matrix as the `matrix` output. `test_ci_plan.py` checks that a full run verifies every module exactly once
  and that every grouped module exists.
- Each verify job builds only the prerequisites of its own modules (`-pl <group> -am -DskipTests`) instead of waiting for
  an artifact from another job: no cross-job dependency and no artifact transfer.
- Modules verified are unchanged: the union of the groups equals the previous `-pl` selection.

### Measured result (PR run 48554062773, full reactor, 38 modules, 4:00 wall clock)

Before: 17:30 wall clock for the same full run on `main` (run 48520971199; prerequisites 2:47, verify 12:28, release-profile
reactor 1:50, all serial). That baseline predates TASK-531, TASK-532 and TASK-536; a run of `main` with those only was not
measured, so the gain of this task alone is somewhat smaller than 17:30 to 4:00.

After, per job (start to end, including checkout and JDK set-up; every job succeeded, the same modules are verified):

| Job | Wall clock | Build prerequisites | Verify |
|---|---|---|---|
| showcase-cloud | 3:39 | 95 s | 90 s |
| showcase | 3:37 | 99 s | 84 s |
| messaging | 3:35 | 111 s | 90 s |
| web | 2:41 | | |
| tooling | 2:30 | | |
| upgrade recipe | 2:28 | | |
| persistence | 2:23 | | |
| release inputs | 2:18 | | |
| streams-cloud | 1:54 | | |
| streams | 1:48 | 57 s | 42 s |
| processor | 1:45 | 41 s | 55 s |

- A change to `prefab-core` selects the whole reactor (every module depends on it), so the full run is its measurement:
  about 17 minutes before, 4 minutes after (the verify work is now below 2 minutes per job; the rest is the
  per-job prerequisite build).
- A change to one leaf module runs one verify job: its wall clock is that job's row (for example `kafka` in
  `messaging`, about 3.5 minutes on the full run, less when fewer modules of the group are selected). That is not
  faster than the serial run was for the same module, by design: the gain is in broad changes. Not measured as a
  separate run.
- Remaining cost: the prerequisite build (41-111 s) is repeated in each job because each builds its own upstream
  modules. If the longest jobs matter, build once in a `plan`-adjacent job and share the local repository as an artifact,
  or split `messaging` and `showcase`; both are measured trade-offs for a later task. The target "verify step below 6
  minutes for a full run" is met (longest job 3:39), with TASK-534 still to come.
<!-- SECTION:NOTES:END -->
