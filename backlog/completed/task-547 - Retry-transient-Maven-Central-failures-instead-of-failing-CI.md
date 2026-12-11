---
id: TASK-547
title: Retry transient Maven Central failures instead of failing CI
status: Done
assignee: []
created_date: '2026-12-11 13:00'
updated_date: '2026-12-11 14:00'
labels:
  - ci
  - build
dependencies: []
references:
  - backlog/completed/task-539 - Keep-CI-green-when-Maven-Central-rate-limits-a-cold-cache.md
  - .github/scripts/ci_retry.py
  - .github/workflows/ci.yml
priority: high
type: bug
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
CI on `main` at commit 33073cd (run 48774478311) failed in `Verify messaging`: Surefire could not resolve
`org.junit.vintage:junit-vintage-engine:pom:6.1.3` because Maven Central answered HTTP 429 (Too Many Requests) after the
tests of `avro-processor` had passed. Re-running the failed job passed. TASK-539 (warm cache, longer Maven retries) was
meant to prevent this, and a red check for a download that Central refused is a false alarm.
<!-- SECTION:DESCRIPTION:END -->

## Analysis

Two causes:

1. **The warm job did not warm everything.** `Warm the Maven cache` ran `test -pl core`, which downloads Surefire's
   JUnit Platform provider for `core`. Surefire also adds `junit-vintage-engine` to the provider of a module that has
   JUnit 4 on its test classpath (`avro-processor` does, transitively). No earlier job downloaded it, so the one verify
   job that ran those tests fetched it at the same moment as other jobs hit Central.
2. **A warm cache can never be airtight.** TASK-539 measured that a block of Central can outlast Maven's own retries
   (6 minutes), and a download outside the cache (a new dependency, a plugin of another profile) is always possible.
   Whatever the cause, the check should not turn red for something the change did not do.

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 The warm job also downloads what a module with JUnit 4 on its test classpath needs from Surefire
- [x] #2 A Maven step that fails on a download problem (429, 502-504, timeout, dropped connection) runs again after a wait, so the job stays in progress, and continues at the module that failed
- [x] #3 When every attempt failed on a download problem the run is cancelled instead of failed, and `build` does not turn red on a cancelled run
- [x] #4 Every other failure, a failing test or a compile error, still fails at once with its own exit code and is never retried
- [x] #5 The behaviour is covered by tests and described in `CONTRIBUTING.md`
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
- `.github/scripts/ci_retry.py` (stdlib, tests in `test_ci_retry.py`, run by the `plan` job) wraps a command. It streams
  the output, and classifies a failure as a download problem only when a Maven `[ERROR]` line holds both a failed
  transfer (`Could not transfer`, `Failed to read artifact descriptor`, `Failed to collect dependencies`, ...) and a
  transient cause (`status code: 429/502/503/504`, `Too Many Requests`, timeouts, resets, DNS). A `[WARNING]` line never
  counts: Maven prints those for downloads it retried and then got, and they must not make a failing test retry. A
  404 is not transient.
- A download problem runs the command again after 60 s and 120 s (3 attempts). For `mvn` it adds `-rf :<module>` from
  Maven's own hint (`[ERROR]   mvn <args> -rf :module`), so modules that passed are not built again; any other command
  (`release.sh`, `verify-showcase-upgrade.sh`) starts over. `--log` receives every attempt; `ci_summary.py` reads the last
  Reactor Summary, so the durations of a resumed run cover the resumed modules only.
- When the last attempt also failed that way, `--cancel-run` POSTs to `actions/runs/{id}/cancel` and waits for the runner
  to be stopped; the check shows as cancelled. Without a token, or when GitHub refuses (fork pull requests have a
  read-only token), the exit code of the command is returned, so the behaviour degrades to the old one. The token is
  passed as `CI_RETRY_TOKEN`, not `GITHUB_TOKEN`, and removed from the environment of the command: `release.sh` and the
  tests must not see it. Jobs that use the script have `permissions: contents: read, actions: write`.
- `build` now has `if: ${{ !cancelled() }}` instead of `always()`: on a cancelled run (ours, or a newer push replacing a
  run) it is skipped and shows as cancelled instead of failing on `*cancelled*`. Failures still fail it.
- The warm job runs `test -pl core,avro-processor`. One module with JUnit 4 is enough: the vintage engine is the same
  artifact for all of them. `avro-processor` has 129 fast tests without containers. Measured with an empty local
  repository: after `install -DskipTests` and `test -pl core` there is no `junit-vintage-engine`; after
  `test -pl avro-processor` it is there (6.1.3, the artifact of the 429).
- Not covered: `release.yml` (it publishes; repeating or cancelling a release automatically is a decision of its own) and
  `benchmark.yml` (not a check on changes).
- Internal CI change: no public behaviour, so no cheat sheet, recipe, benchmark or upgrade recipe.
<!-- SECTION:NOTES:END -->
