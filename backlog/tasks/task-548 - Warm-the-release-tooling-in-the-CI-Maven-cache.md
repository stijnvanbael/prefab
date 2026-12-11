---
id: TASK-548
title: Warm the release tooling in the CI Maven cache
status: In Progress
assignee: []
created_date: '2026-12-11 15:00'
labels:
  - ci
  - build
milestone: m-14
dependencies: []
references:
  - backlog/completed/task-539 - Keep-CI-green-when-Maven-Central-rate-limits-a-cold-cache.md
  - backlog/completed/task-547 - Retry-transient-Maven-Central-failures-instead-of-failing-CI.md
  - .github/actions/maven-cache/action.yml
  - .github/workflows/ci.yml
priority: medium
type: bug
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
`Verify the release inputs` (job `release` in `ci.yml`) failed on a pull request that changed `CHANGELOG.md`: the first
attempt hung in `Dry-run the release` until the 10 minute step limit, the second was cancelled by `ci_retry.py` after
three attempts failed to download `org.codehaus.mojo:versions-maven-plugin:pom:2.23.0` from Maven Central.

Why the cache did not help:

1. `Warm the Maven cache` fills the `ci` cache with `install -DskipTests` and `test -pl core,avro-processor`. Neither
   runs `versions:set`, `help:evaluate` or the plugins of the release build (`deploy -P '!development'`), which only
   `release.sh` uses.
2. The release job has its own cache (scope `release`), saved only when the job succeeds. While it keeps failing on a
   cold cache it is never saved, and its `restore-keys` then fall back to the most recent cache of any scope (here
   `upgrade-recipe`), which lacks the release tooling.
3. The release job runs only when a change selects it, so a `release` cache can be absent on `main` for a long time.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 The warm job downloads everything `release.sh --dry-run` needs, so the release job finds it in the cache
- [ ] #2 The release job restores the cache that the warm job fills instead of keeping a cache that only a successful run can create
- [ ] #3 An existing cache without the release tooling is not an exact hit for the new setup
- [ ] #4 Measured: the dry-run of the release succeeds offline (`mvn -o`) on a local repository filled only by the warm steps
- [ ] #5 The contributor documentation of the cache is updated
<!-- AC:END -->
