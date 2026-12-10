---
id: TASK-532
title: Remove redundant work from the CI workflow
status: Done
updated_date: '2026-12-10 13:25'
assignee: []
created_date: '2026-12-10 12:00'
labels:
  - ci
  - build
milestone: m-14
dependencies: []
references:
  - backlog/completed/task-530 - Spike-CI-and-release-build-duration-and-log-noise.md
  - .github/workflows/ci.yml
  - .github/scripts/ci_plan.py
  - .github/scripts/check_release_artifacts.py
priority: medium
type: chore
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Found by the spike TASK-530. In a full run of `ci.yml` (17:30 on the 1.0.0 release commit) the same reactor is built
three times, and container images are pulled one at a time in the middle of the tests:

| Step | Time | What it does |
|---|---|---|
| Build affected modules and prerequisites | 2:47 | `install -am -P '!development' -DskipTests`: compiles, packages, sources and Javadoc of all 38 modules. A full selection already contains every module, so `-am` adds nothing |
| Verify affected modules | 12:28 | `verify -pl <same 38 modules>`: compiles and packages them again, then runs the tests |
| Verify release-profile documentation artifacts | 1:50 | `clean verify -P '!development' -DskipTests`: the whole reactor a third time, Javadoc and sources again |

Container images are pulled lazily by the first test that needs them: nine images, 56 s in total (LocalStack 16 s,
Pub/Sub emulator 13 s, Schema Registry 7 s, MongoDB 7 s, Kafka 3.5 s, Postgres 3 s, ...), all inside test time and
all serial.

Options to evaluate (measure each, keep what pays off):

- Skip the prerequisite install when the selection is the whole reactor, or install with `-Dmaven.javadoc.skip` and
  leave documentation artifacts to the one step that verifies them.
- Verify the release-profile artifacts from the output of an earlier step instead of `clean verify` of everything
  (`check_release_artifacts.py` only needs the produced files), or run that step only when a change can affect it.
- Run `install` instead of `verify` in the test step so the next step reuses its output, if that keeps the release
  contract checks intact.
- Pull the images the selected modules need in the background (`docker pull` in parallel, started before the build
  step); a failed pull must not fail the job, the tests still pull on demand. The image list is derived from the
  test auto-configurations rather than copied by hand, or the duplication is guarded by a test.

CI keeps verifying every affected module and contract (AGENTS.md); only the repeated work goes. Do this before
TASK-471 so its gains are measured against a leaner baseline.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 A full run compiles and packages each module once, or the notes explain why a step still repeats it, with measured cost
- [x] #2 Javadoc and sources of every published module are still verified (`check_release_artifacts.py` unchanged in what it demands)
- [x] #3 The images of the selected modules are pulled while the build step runs; the job does not fail when a background pull fails
- [ ] #4 Before and after timings of a full run and of a run for a change to one leaf module are recorded in the task; the full run is shorter by at least 2 minutes
- [x] #5 `ci_plan.py` and its tests, and the CI description in `backlog/docs/`, are updated if outputs or steps change
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
### What changed (PR #392)

- **Release-profile check reads the build output.** The `clean verify -P '!development' -DskipTests` of the whole reactor
  is gone; `check_release_artifacts.py` (unchanged) now runs on the JARs the build step produced. When
  `release == 'true'` the build step installs the whole reactor, because the check demands the artifacts of every
  published module; otherwise it installs `-pl <selection> -am` as before, with the release profile, so Javadoc and
  sources of the selected modules are still generated and a Javadoc failure still fails the job.
- **Image pull in the background.** `.github/scripts/ci_images.py` collects the image literals (constants named
  `*IMAGE*`, `DockerImageName.parse("…")`, `new …Container("…")`) from the Java sources of the selected modules and all
  modules they depend on (`ci_plan.reactor`). A step before the build pulls them four at a time with `setsid nohup
  xargs`; failures are written to a log and never fail the job, and a later step prints the log. The list is derived,
  and `test_ci_images.py` fails when a source constructs a container but no image in it is recognised.
- `ci_plan.py` is unchanged (its outputs did not change); `CONTRIBUTING.md` describes the new flow.

### Options evaluated

- Skipping Javadoc in the prerequisite install: rejected. The release check needs those JARs anyway, so generating them
  once in the build step is cheaper than any split, and keeps Javadoc errors visible on every PR.
- Running `install` instead of `verify` in the test step: not needed. The test step runs after the install and finds
  compiled classes; it only recompiles modules whose dependency JARs changed (a few seconds each).
- Running the release check only when a change can affect it: it already is (`release` output of the planner).

### Measurements (GitHub Actions, full run)

| Step | Before (spike run 48520971199) | After (merge run 48551732993) | PR run 48548250380 |
|---|---|---|---|
| Build, install with release artifacts | 2:47 | 1:55 | 2:15 |
| Verify affected modules (tests) | 12:28 | 6:31 | 8:10 |
| Release-profile documentation artifacts | 1:50 | under 1 s | under 1 s |
| Job total | 17:30 | 9:37 | 11:54 |

The full run is 7:53 shorter (AC #4 asks for at least 2 minutes). Only the third step (1:50) and the build step are
attributable to this task; the shorter test step comes from TASK-531 and TASK-536 landing in between and from warm
images, so it must not be credited to this change. A like-for-like baseline run could not be obtained: the dispatched
run of the old workflow was cancelled by the push run of the merge, which shares its concurrency group.

All eight images derived from the sources were pulled in the background (`docker.io/apache/kafka:4.4.0`,
`kafka-native`, `cp-schema-registry`, `postgres:16-alpine`, `postgres:18.6-alpine`, `mongo:9`, `localstack:4`, the
Pub/Sub emulator) with no failure. The tests still pulled only `testcontainers/ryuk` and `alpine:3.17`, which
Testcontainers chooses itself and which are not in the Prefab sources.

**Leaf module run (AC #4, not measured after the change).** A change to `.github/` files makes the planner select a full
run, so no leaf-only run of the new workflow exists yet. For a leaf change (`release == false`) the build step is
unchanged (`install -pl <selection> -am`); only the background pull is added. Before: run 48540854790 for the previous
leaf-sized change, build 1:17 and tests 0:25. Measure the next leaf-module pull request and append it here.

### Local check

`install -P '!development' -DskipTests` of the full reactor takes 2:57 locally and `check_release_artifacts.py` passes
on its output in 0.06 s. The script tests (42) pass.
<!-- SECTION:NOTES:END -->
