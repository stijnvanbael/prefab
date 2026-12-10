---
id: TASK-538
title: Make CI logs and failures easier to use
status: Done
assignee: []
created_date: '2026-12-10 12:00'
updated_date: '2026-12-10 21:00'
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
- [x] #1 A full CI run produces a Maven log below 10,000 lines without hiding a failure; a deliberately failing test shows its output through the uploaded report
- [x] #2 The job summary shows module durations and the ten slowest test classes
- [x] #3 A test class above the budget produces a visible annotation or failure unless allow-listed with a reason; the script has unit tests
- [x] #4 The decision on JDK 25 verification and the supported JDK range is recorded (ADR or notes) and, if a job is added, it does not slow the required check
- [x] #5 Dependabot and cache findings are recorded and fixed where cheap
- [x] #6 `backlog/docs/` (or CONTRIBUTING.md) describes how to read the CI output and the duration budget
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
### What changed

- **Test output to files and reports on failure** (`ci.yml`, `Verify <group>`): `-Dmaven.test.redirectTestOutputToFile=true`;
  the step tees the Maven log to `$RUNNER_TEMP/verify.log`; a failed job uploads `**/target/surefire-reports` as
  `surefire-reports-<group>` (7 days). Checked locally with a deliberately failing test: its stdout is absent from the
  Maven log and present in `target/surefire-reports/<class>-output.txt`. The logs of the runs before this change were
  already 700 to 5,600 lines per job after TASK-535 (the 10 MB, 70,000-line log of the spike is gone), so the limit of
  10,000 lines holds with margin; the redirect keeps it so whatever a test prints.
- **Job summary and duration guard**: `.github/scripts/ci_summary.py` (stdlib, tests in `test_ci_summary.py`, run by the
  plan job with the other script tests). Writes module durations (Reactor Summary), the ten slowest test classes (from
  the Surefire XML), container starts (log plus redirected output) and Maven warnings to `$GITHUB_STEP_SUMMARY`.
  Annotates a test class above 30 s unless `.github/ci-duration-allowlist.txt` has `class: reason` (an entry without a
  reason is itself reported), and a run more than 50 % above `.github/ci-duration-baselines.json` (per group, seeded
  from the Verify step times of the last CI runs on `main`). Annotation only; `--strict` fails. Tried on a real CI log.
  The allow-list starts empty: the classes above 30 s in the last run (`ConcurrentQueuesOnPostgresTest`, 34 s) will show
  as annotations until TASK-536 or a reasoned allow-list entry deals with them.
- **JDK coverage**: CI already ran verify on JDK 25 (TASK-540) and the cache job builds the reactor on JDK 21. Added the
  non-required job `Test the annotation processor on JDK 21` (not in `build`'s `needs`, parallel with the verify jobs).
  The 770 processor tests pass on JDK 21 locally. Decision and supported range: decision-028.
- **Dependabot**: the Maven ecosystem listed 17 of the 38 module directories (no `rest`, `streams-engine`, `examples/*`,
  `starter-*`, `maven-plugin`, `rewrite`, `bom`, ...), the GitHub Actions ecosystem did not cover the local composite
  action. Now every reactor module and `/.github/actions/maven-cache` are listed; `test_dependabot.py` fails when a
  module is missing.
- **Cache**: from the step timings of the last 10 CI runs: `Set up JDK` takes 0 to 1 s (the Temurin build is on the
  runner image), the cache restore takes 4 to 7 s, also on a changed pom (the fallback keys restore the latest cache),
  and the only cost of a miss is the warm job's download, 47 s once per pom change instead of once per parallel job.
  Nothing to fix; the cache setup of TASK-539 already does what this task asked to check.

### Verification

- `python3 -m unittest discover -s .github/scripts -p 'test_*.py'`: 70 tests pass.
- `mvn test -pl annotation-processor` on JDK 21 with the redirect: 770 tests, 202 log lines, summary rendered from it.
- Documented in CONTRIBUTING.md, "Reading the CI output". No public behaviour of Prefab changed, so no cheat sheet,
  recipe, benchmark or upgrade recipe applies.
<!-- SECTION:NOTES:END -->
