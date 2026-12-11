---
id: TASK-550
title: Warm the Failsafe provider in the CI Maven cache
status: Done
assignee: []
created_date: '2026-12-11 16:45'
updated_date: '2026-12-11 16:45'
labels:
  - ci
  - build
milestone: m-14
dependencies: []
references:
  - backlog/completed/task-548 - Warm-the-release-tooling-in-the-CI-Maven-cache.md
  - backlog/completed/task-539 - Keep-CI-green-when-Maven-Central-rate-limits-a-cold-cache.md
  - .github/workflows/ci.yml
priority: medium
type: bug
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
`Verify web` was cancelled by `ci_retry.py` on a pull request after three attempts failed with
`Could not transfer artifact org.apache.maven.surefire:surefire-junit-platform:pom:3.5.4 ... status code: 429`.
`maven-failsafe-plugin` 3.5.4, declared only by `rest/integration-tests/no-rest-application`, resolves its own test
provider when its `integration-test` goal runs. The warm job runs `test -pl core,avro-processor` with Surefire 3.6.1, so
it downloads provider 3.6.1 and never 3.5.4: the cache it saves is an exact hit that lacks it, and the first job to run
the integration test downloads it from Maven Central, which rate limits (HTTP 429). The gap only shows when the cache
comes from a run that did not have the artifact by luck.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 The warm job downloads the Failsafe provider that `no-rest-application` needs
- [x] #2 A warm step cannot fail because of a test: only a failed download may fail it
- [x] #3 A cache saved before this change is not an exact hit
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
`Warm the Maven cache` also runs `verify -pl rest/integration-tests/no-rest-application -Dmaven.test.failure.ignore=true`
(`ci.yml`), after the `install` that built the module's dependencies. The shared scope is raised from `ci-v2` to
`ci-v3` so older caches are not exact hits (rule in the workflow comment, documented in `CONTRIBUTING.md`).

Measured against a local repository filled by the previous warm commands: `mvn -o ... -pl
rest/integration-tests/no-rest-application verify` failed with `surefire-junit-platform:jar:3.5.4 (absent)`; after the
new command ran online, `surefire-junit-platform` held 3.5.4 next to 3.6.1 and the offline run no longer reported a
missing artifact. With `-Dmaven.test.failure.ignore=true` the command exits 0 even where the integration test cannot
run (no Docker daemon here), so a test never fails the warm job; an unresolved artifact still does.

Other modules use the Surefire 3.6.1 of the parent, which the existing `test` step downloads. `no-rest-application` is
the only module that declares a Failsafe version of its own.
<!-- SECTION:NOTES:END -->
