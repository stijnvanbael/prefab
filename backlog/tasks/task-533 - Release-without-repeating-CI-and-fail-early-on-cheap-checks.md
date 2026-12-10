---
id: TASK-533
title: Release without repeating CI and fail early on cheap checks
status: To Do
assignee: []
created_date: '2026-12-10 12:00'
labels:
  - release
  - devops
  - ci
milestone: m-14
dependencies: []
references:
  - backlog/completed/task-530 - Spike-CI-and-release-build-duration-and-log-noise.md
  - .github/workflows/release.yml
  - release.sh
  - release/ReleasePublisher.java
priority: medium
type: chore
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Found by the spike TASK-530. The release of 1.0.0 took 29 minutes: 12 minutes for
`mvn clean deploy -P '!development' -DskipUpload=true`, which runs the **full test suite again** for a commit whose CI
run on `main` was already green, and 17 minutes waiting for Maven Central to validate and publish (external, cannot
be shortened).

The attempts of 2026-12-10 show what a failed release costs: of four failed and one cancelled run, three failed within
a minute on configuration or bundle problems, one failed at the very end after 11 minutes of tests because Central
rejected the POM metadata (fixed in #387), and by then `release.sh` had already pushed the release commit and tag to
`main`. Every retry repeats the tests.

Make a release cheaper and fail earlier, without weakening what gates it:

- Release only a commit whose CI `build` check succeeded (look it up through the check-runs API for the release
  commit), then build the bundle with `-DskipTests`. Keep an explicit input to run the tests anyway (for example a
  release from a commit CI never saw). If the release must keep re-running tests, record that decision with the reason
  in `CONTRIBUTING.md` ("Preparing a Maven Central release") or an ADR and instead make the run cheaper (TASK-471).
- Add a dry run that does everything up to, and excluding, the first push: builds the bundle, runs
  `ReleasePublisher verify` and checks what Central validates and CI can check without credentials (POM metadata
  of every module, sources and Javadoc present, expected signatures and checksums for each artifact). Run it in CI when
  a change touches `release/`, `release.sh`, the release workflow or any POM, as `check_release_artifacts.py` does
  today for part of this.
- Update `actions/create-github-app-token@v2` (Node.js 20 deprecation warning in the release log).
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 A release of a commit with a green CI `build` check does not re-run the test suite; a release of any other commit does, or fails with a clear message
- [ ] #2 A documented input forces the full test run
- [ ] #3 A dry run reports every Central requirement CI can check, before anything is pushed or tagged; CI runs it for changes that can affect it
- [ ] #4 `release/test-release-flow.sh`, `ReleaseBundleTest` and the existing recovery paths (confirmed deployment id, retry unpublished) still pass and cover the new branches
- [ ] #5 The release run before and after is recorded (the build and test part should drop from ~12 to ~3 minutes)
- [ ] #6 `CONTRIBUTING.md` describes the new release flow
<!-- AC:END -->
