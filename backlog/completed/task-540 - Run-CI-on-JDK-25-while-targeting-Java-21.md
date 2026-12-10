---
id: TASK-540
title: Run CI on JDK 25 while targeting Java 21
status: Done
assignee: []
created_date: '2026-12-10 15:00'
labels:
  - ci
  - build
milestone: m-14
dependencies: []
references:
  - .github/workflows/ci.yml
  - .github/workflows/benchmark.yml
priority: medium
type: chore
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Prefab supports Java 21 as its minimum (`maven.compiler.release=21`). Run the CI and benchmark workflows on JDK 25
instead of JDK 21: the build is faster on a current JDK and every run proves that the processors, generated code and
tests still work on the next LTS. The release workflow keeps JDK 21 so published artifacts come from the minimum
supported toolchain.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 `ci.yml` and `benchmark.yml` set up JDK 25; `maven.compiler.release` stays 21
- [x] #2 `release.yml` stays on JDK 21
- [x] #3 CI is green on JDK 25
- [x] #4 CONTRIBUTING.md explains the split between the build JDK and the target
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
- Local check on JDK 25 (Oracle build 25.0.5.1): full reactor `install -DskipTests` passes; tests of `core`,
  `annotation-processor` and `avro-processor` pass.
- `--release 21` limits the compile-time API to Java 21, but tests run on the 25 runtime, so a Java-21-only runtime
  regression would not be caught. If that matters, add a single JDK 21 job to the CI matrix.
- The Maven cache key (`hashFiles('**/pom.xml')`) does not depend on the JDK, so the cache action needs no change.
- CI on the pull request is green on JDK 25 for all verify jobs (the documentation and boundary job was skipped by the
  CI plan because nothing it covers changed).
<!-- SECTION:NOTES:END -->
