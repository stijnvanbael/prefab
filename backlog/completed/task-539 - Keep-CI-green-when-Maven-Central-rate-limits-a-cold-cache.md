---
id: TASK-539
title: Keep CI green when Maven Central rate limits a cold cache
status: Done
updated_date: '2026-12-10 15:30'
assignee: []
created_date: '2026-12-10 15:00'
labels:
  - ci
  - build
milestone: m-14
dependencies: []
references:
  - backlog/completed/task-471 - Make-CI-builds-run-faster.md
  - .github/actions/maven-cache/action.yml
  - .github/workflows/ci.yml
priority: high
type: bug
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
CI on `main` failed at commit 7e5584d (TASK-471, run 48558007890) in `Verify tooling`:
`Could not transfer artifact org.springframework.boot:spring-boot-starter-parent:pom:4.2.0 from central: status code:
429, reason phrase: Too Many Requests`. The pull request run of the same change was green.

Cause:

1. The change edited `annotation-processor/pom.xml`. The cache key of `actions/setup-java` (`cache: maven`) is a hash
   of every `pom.xml`, and it has no fallback key, so the new key matched nothing.
2. Caches saved on a pull request are visible only to that pull request. `main` therefore started with no cache for
   the new key, and all 11 parallel `Verify` jobs (new in the same change) downloaded the whole dependency tree from
   Maven Central at the same moment. One of them was rate limited. Before TASK-471 a pom change meant one cold job.
3. Maven already retries a 429, but only 3 times with waits of 5, 10 and 15 seconds, which is too short for a limit
   that many runners share. The failed step ended after about 40 seconds.

Why the pull request did not catch it: its first run was equally cold (11 jobs, "maven cache is not found") and passed
by luck; every later run restored a cache saved by the pull request itself, a cache `main` cannot read.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 A changed `pom.xml` no longer makes every CI job download the whole dependency tree: the most recent cache is restored as a fallback
- [x] #2 Maven waits a little longer than before for a Maven Central rate limit (HTTP 429) in every workflow that builds with Maven, without hanging a job for minutes per artifact
- [x] #3 The CI selector treats a change of the shared action as a shared CI change (full verification), covered by a test
- [x] #4 The contributor documentation describes the cache and the retries
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
Both changes live in one local composite action, `.github/actions/maven-cache`, used by every job that builds with
Maven in `ci.yml`, `release.yml` and `benchmark.yml` (after `actions/setup-java`, which no longer enables a cache):

- `actions/cache` for `~/.m2/repository` with key `maven-<os>-<scope>-<hash of all poms>` and `restore-keys` for the
  same scope and then any scope (see the second run below). A
  pom change restores the most recent cache and saves a new one at the end of the job, so only the difference is
  downloaded. The artifacts of this project (`be/appify/prefab`) are excluded: every job rebuilds them, and a restored
  stale snapshot must never be used. The upgrade recipe downloads the released Prefab artifacts it needs from Central.
- `MAVEN_ARGS` with `aether.connector.http.retryHandler.count=4` and `.interval=10000` (first version: 8, see below). The resolver's default
  `serviceUnavailable` list is already `429,503`. Measured against a local repository that always answers 429 (Maven
  3.9.11, resolver 1.9.24): the default makes 4 attempts waiting 5, 10 and 15 seconds; with the settings above the wait
  grows by one interval per attempt (10, 20, 30 and 40 seconds). `intervalMax` is a limit, not a cap:
  a retry whose wait would exceed it is dropped, so it is left at its default of 5 minutes.

First pull request run (head 721d3ee) failed in `Verify web` with the same 429: Maven waited 6 minutes 7 seconds (the
whole retry window) and then gave up, so a block of Central can outlast the retries and only a warm cache avoids it.
That run was cold because the new key prefix `maven-Linux-` had never been saved, while the caches of `actions/setup-java`
(`setup-java-Linux-x64-maven-`) existed on `main`. The action therefore also lists that prefix in `restore-keys`, so
the switch itself is warm, on the pull request and on the first `main` run. That one restore can bring back stale
`be/appify/prefab` snapshots from the old cache. Every job rebuilds what it uses with `-am`, as it did before, and the
cache saved afterwards excludes them. The action also appends to `MAVEN_ARGS` instead of replacing it, to keep the
`-ntp` option `actions/setup-java` sets.

Second pull request run (head c870992): `Verify the release inputs` hung in `Dry-run the release` for 20 minutes until
the job timeout (the step takes about 4 minutes) and printed nothing. The cache was an exact hit, but it had been saved
by `Verify streams` alone (all 11 jobs share one key and the first to finish saves; the others log "Unable to reserve
cache"). It lacked the plugins of the release profile, so Maven had to download them, silently (`-q`, `-ntp`) and, with
Central still throttling, once per blocked artifact with the 6 minute window above. The live log of a running job
cannot be read, so the 429 itself is inferred, not seen. Changes: one cache per job kind (`scope` input: the module
group, `upgrade-recipe`, `contracts`, `release`, `release-workflow`, `benchmark`), a retry window of 4 retries, and a
10 minute limit on the dry-run step. The shared pre-existing weakness (a cache hit that is incomplete for the job) came
with `cache: maven` and was only hidden because Central answered.

Third step (a request on the pull request): one job that fills the cache before the fan-out, and Maven honoring
`Retry-After`.

- `Retry-After`: the resolver in Maven 3.9.11 (1.9.24) already honors it. Against a local repository that answered 429
  with `Retry-After: 7` it waited 7, 7 and 7 seconds instead of its own 1, 2 and 3. The waits of the two failed CI runs
  (about 40 seconds, and 6 minutes 7 seconds) match the linear back-off exactly, so Maven Central sends no
  `Retry-After`; there is nothing to configure.
- `Warm the Maven cache` (job `warm` in `ci.yml`) runs after `plan` and before every Maven job. What it has to run was
  measured, each time by filling an empty local repository and then verifying the whole reactor with `mvn -o`:
  `dependency:go-offline` (125 s) fails offline on `com.google.auto:auto-common` (an annotation processor dependency);
  `install -DskipTests` fails on `surefire-junit-platform`, which Surefire resolves only when it runs tests, also with
  `-Dtest=NoSuchTest`; `install -DskipTests` followed by `test -pl core` (168 s + 9 s locally, 193 tests in 6 s)
  verifies the whole reactor offline with the default profile in 54 s. The release profile and `release.sh`
  (`help`, `versions`, `deploy`, signing plugins) need more, so the release job keeps its own cache.
- The `Verify` matrix restores the shared cache with `mode: restore` and never saves it, so eleven jobs no longer race
  to save a cache that holds what only one of them needed. The upgrade recipe, contracts and release jobs also wait for
  `warm`, and fall back to its cache when their own is cold.
- Cost: with an exact cache match the job takes the time of a checkout and a cache restore. After a pom change the
  verify jobs wait for the build of the whole reactor (about 3 minutes) instead of each downloading on its own.

First run of the warm job (head 06cd893): the warm job passed in 68 s and the verify jobs restored its cache with an
exact hit, but `Verify tooling` failed with a 429 for `jackson-bom:pom:2.22.4` while resolving `prefab-api-boundary`,
although the warm job had built that module. Cause: Maven records the repository ID of every download in
`_remote.repositories` and treats an artifact from another ID as "present, but unavailable". Third-party poms (14 files,
mostly Google BOMs) declare Maven Central a second time with the ID `maven-central`; `jackson-bom-2.22.4.pom` was
recorded as `>maven-central=`, and a job that builds only some modules asks for `central`, so it downloaded the file
again. Reproduced offline with the same module list (`install -pl <group> -am`, then `verify -pl <group>`); the whole
reactor verified offline because there the extra repository is in scope. `-Dmaven.legacyLocalRepo=true` does not
help in Maven 3.9.11; `-Daether.enhancedLocalRepository.trackingFilename=<unused name>` does, and is now in `MAVEN_ARGS`
with the retry options. This weakness is as old as the shared cache: it only showed once jobs stopped downloading
everything themselves.

Not done: the cache is never rotated. It only grows when dependency versions change (about 150 MB now) and GitHub
evicts caches that are unused for 7 days, so a stale artifact can survive as long as caches keep being restored from
each other. If the size becomes a problem, add a year-month to the key prefix.

The change cannot be verified by a pull request run alone, because a pull request cannot show the cold start on
`main`. The first `main` run after a pom change is the real test: it should log "Cache restored from key: maven-Linux-"
with a different key than the one it saves.

Internal CI change: no public behaviour, so no cheat sheet, recipe, benchmark or upgrade recipe.
<!-- SECTION:NOTES:END -->
