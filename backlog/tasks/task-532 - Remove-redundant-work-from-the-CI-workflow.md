---
id: TASK-532
title: Remove redundant work from the CI workflow
status: To Do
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
- [ ] #1 A full run compiles and packages each module once, or the notes explain why a step still repeats it, with measured cost
- [ ] #2 Javadoc and sources of every published module are still verified (`check_release_artifacts.py` unchanged in what it demands)
- [ ] #3 The images of the selected modules are pulled while the build step runs; the job does not fail when a background pull fails
- [ ] #4 Before and after timings of a full run and of a run for a change to one leaf module are recorded in the task; the full run is shorter by at least 2 minutes
- [ ] #5 `ci_plan.py` and its tests, and the CI description in `backlog/docs/`, are updated if outputs or steps change
<!-- AC:END -->
