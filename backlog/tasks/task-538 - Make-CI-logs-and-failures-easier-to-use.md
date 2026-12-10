---
id: TASK-538
title: Make CI logs and failures easier to use
status: To Do
assignee: []
created_date: '2026-12-10 12:00'
labels:
  - ci
  - build
  - testing
milestone: m-14
dependencies: []
references:
  - backlog/completed/task-530 - Spike-CI-and-release-build-duration-and-log-noise.md
  - .github/workflows/ci.yml
priority: medium
type: chore
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Found by the spike TASK-530. The job log of a full run is 10 MB. It has no per-test timing, nothing is uploaded when a
test fails, and nothing watches the duration of the pipeline, which is how a 60 s wait in a unit test went unnoticed.
The same analysis that the spike needed a script for (slowest modules and classes, warnings by kind) should be
available on every run.

Improvements to evaluate:

- **Redirect test output to files** (`-Dmaven.test.redirectTestOutputToFile=true`) and upload the Surefire reports
  (`**/target/surefire-reports`) as an artifact **when a run fails**. The Maven log then shows results and failures
  only, a failing test still has its full output and stack trace, and the log shrinks to a few thousand lines.
  This complements TASK-535: that task quiets the output at its source (also useful locally), this one keeps the CI
  log readable whatever a test prints.
- **Job summary** (`$GITHUB_STEP_SUMMARY`): module durations from the Reactor Summary, the ten slowest test classes
  from the Surefire XML reports, number of warnings and of container starts. A small script in `.github/scripts/`
  with a unit test like `ci_plan.py` has.
- **Duration guard**: fail or annotate when a single test class exceeds a budget (for example 30 s) without an
  explicit allow-list entry that carries a reason, and when the whole verify step exceeds its last known time by a
  margin. Start as an annotation, tighten when it has proved stable.
- **JDK coverage**: CI and release run on JDK 21 (`maven.compiler.release` 21) while AGENTS.md states Java 25 as the
  target. Decide what must be verified on 25 (for example the modules that run annotation processing and the showcase,
  as an extra, non-required job) so that JDK-specific breakage, such as disallowed dynamic agents, is seen before users
  see it. Record the decision on the supported JDK range either way.
- **Dependabot and caches**: check that `.github/dependabot.yml` covers the GitHub Actions and Maven ecosystems, and
  that the Maven cache key does not miss on every POM change in a way that costs minutes (compare "Set up JDK" with
  and without a cache hit in the run history).
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 A full CI run produces a Maven log below 10,000 lines without hiding a failure; a deliberately failing test shows its output through the uploaded report
- [ ] #2 The job summary shows module durations and the ten slowest test classes
- [ ] #3 A test class above the budget produces a visible annotation or failure unless allow-listed with a reason; the script has unit tests
- [ ] #4 The decision on JDK 25 verification and the supported JDK range is recorded (ADR or notes) and, if a job is added, it does not slow the required check
- [ ] #5 Dependabot and cache findings are recorded and fixed where cheap
- [ ] #6 `backlog/docs/` (or CONTRIBUTING.md) describes how to read the CI output and the duration budget
<!-- AC:END -->
