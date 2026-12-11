---
id: TASK-548
title: Warm the release tooling in the CI Maven cache
status: Done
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
- [x] #1 The warm job downloads everything `release.sh --dry-run` needs, so the release job finds it in the cache
- [x] #2 The release job restores the cache that the warm job fills instead of keeping a cache that only a successful run can create
- [x] #3 An existing cache without the release tooling is not an exact hit for the new setup
- [x] #4 Measured: the dry-run of the release succeeds offline (`mvn -o`) on a local repository filled only by the warm steps
- [x] #5 The contributor documentation of the cache is updated
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
**Change** (`ci.yml`, `CONTRIBUTING.md`): the warm job gets a step `Download the release tooling` (only on a cache
miss). The release job restores the warm cache (`mode: restore`) instead of keeping a `release` cache. The shared
scope is renamed `ci` -> `ci-v2`, because the key is only a hash of the poms and an old `ci` cache would be an exact hit
without the new downloads; the workflow comment says to raise it when the warm steps change.

**What the step runs, and why each part** (found by running `release.sh --dry-run` offline against a repository filled
only by the warm steps, and fixing what was missing, one gap per run):

1. `-P '!development' clean deploy -DskipTests -DskipUpload=true -Dgpg.skip=true`: the release build. `clean` is part of
   it (`maven-clean-plugin` is not downloaded by `install`).
2. `versions:help help:evaluate ...`: the plugins `release.sh` calls by prefix, at the version the Spring Boot parent
   manages (2.23.0).
3. `-f bom/pom.xml versions:help`: the BOM has no parent, so Maven resolves the newest `versions-maven-plugin` from the
   repository metadata (2.26.0 at the time), a different version and a metadata file the other runs never fetch.
4. `versions:set-property -DnewVersion=0`: resolves the plugins of the benchmark module (`exec-maven-plugin`). Last,
   because it edits the poms of the throwaway checkout.

**Verification (AC #4).** Fresh local repository, filled by exactly the commands of the workflow (`install`, `test -pl
core,avro-processor`, and the four above), then `release.sh --dry-run --skip-changelog` with `mvn -o` in a clean
worktree: every Maven run is `BUILD SUCCESS` with no unresolved plugin or descriptor warning. The dry-run itself still
ends in `NoSuchFileException: bom/target/central-publishing/central-bundle.zip`, because the Central publishing plugin
skips `publish` when Maven is offline ("Goal publish requires online mode"); the same dry-run online, on the same
repository, succeeds ("Dry run of release 1.1.0 succeeded"). The newest `versions-maven-plugin` is resolved from
metadata, so a newer release than the cached one is downloaded once, by the release job, until the next cold warm-up.

**Not covered.** The job was seen to hang silently for 10 minutes on a cold cache before (TASK-539); this removes the
cause (a cold `release` cache) but cannot remove a Maven Central outage, which `ci_retry.py` still handles.
<!-- SECTION:NOTES:END -->
