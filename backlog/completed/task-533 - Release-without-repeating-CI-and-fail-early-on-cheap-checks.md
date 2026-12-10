---
id: TASK-533
title: Release without repeating CI and fail early on cheap checks
status: Done
updated_date: '2026-12-10 14:00'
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
- [x] #1 A release of a commit with a green CI `build` check does not re-run the test suite; a release of any other commit does, or fails with a clear message
- [x] #2 A documented input forces the full test run
- [x] #3 A dry run reports every Central requirement CI can check, before anything is pushed or tagged; CI runs it for changes that can affect it
- [x] #4 `release/test-release-flow.sh`, `ReleaseBundleTest` and the existing recovery paths (confirmed deployment id, retry unpublished) still pass and cover the new branches
- [x] #5 The release run before and after is recorded (the build and test part should drop from ~12 to ~3 minutes)
- [x] #6 `CONTRIBUTING.md` describes the new release flow
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
### Decisions

- **Gate**: `release.sh` looks up the latest `build` check run (app `github-actions`, so a third-party check named
  `build` cannot satisfy it) of the commit it is about to build (`git rev-parse HEAD`, which on the first attempt is the
  commit CI saw, and on a resumed attempt the release commit) through `gh api repos/{repo}/commits/{sha}/check-runs`.
  Success builds the bundle with `-DskipTests`; a failed, pending, missing or unreadable check runs the tests and says
  why. This is the "run them anyway" option of the task, not a failure, because the tests still gate the release
  when CI cannot vouch for the commit. `--run-tests` (workflow input **Run tests**) forces the run and skips the lookup.
- The lookup uses `CI_STATUS_TOKEN` (the workflow's `github.token`, `checks: read`) rather than the App token, so the
  release App needs no new permission.
- Known limit, documented in `CONTRIBUTING.md`: CI on `main` verifies the modules affected by each push, so a green
  check vouches for that selection, not for a full reactor run. A release that needs every module's tests uses
  `--run-tests`. No ADR: the decision is the documented default plus the override.
- **Dry run** (`release.sh --dry-run [--skip-changelog] [--run-tests] [version [next]]`, also a workflow input): reuses
  `stage_release`, so it cannot drift from the real release. It signs with a throwaway key in a temporary `GNUPGHOME`,
  needs no credentials, `main` checkout or GitHub token, skips the tests by default, and restores only the files
  `versions:set` changed. `--skip-changelog` exists because CI runs it before the changelog section is written.
- **Bundle guard** (`ReleaseBundle`): now also parses every deployed POM and requires a name, URL, licenses,
  developers and SCM (inherited from a parent in the bundle, except the name) and no `-SNAPSHOT`. This is what Central
  rejected in #387, checked on the artifact that is uploaded rather than on the source POMs. `description` is not
  required: 1.0.0 was published without it on 20 modules.
- **CI**: the step "Verify release-profile documentation artifacts" became "Dry-run the release", which runs
  `check_release_artifacts.py` itself after building the bundle. It runs when `release.sh`, `release/`, the release
  workflow or any POM changes (`ci_plan.py` already sets `release` for those).
- `actions/create-github-app-token` moved from v2 (Node 20) to v3 (Node 24, same inputs).

### Verification

- `release/test-release-flow.sh` covers: green check skips the tests and queries the right commit and check name;
  failure, in-progress, missing and unreadable checks run them; `--run-tests` forces them without a lookup; the dry
  run's defaults, order (build, verify, artifacts check, restore), no push/tag/upload/GitHub call, no credentials needed,
  failure of verify, artifacts check or key creation, dirty tree, missing changelog and invalid options. The existing
  recovery paths (confirmed deployment id, retry unpublished, rejected pushes) still pass unchanged.
- `ReleaseBundleTest` covers each POM rule, inheritance from the parent and malformed XML.
- A real `bash release.sh --dry-run --skip-changelog` on this branch succeeded locally: 108 artifacts, 648 files
  verified, 4 min 26 s Maven time (5 min 35 s wall clock including dependency downloads and the throwaway key).

### Timing (AC #5)

- Before (release of 1.0.0, from TASK-530): build and test part 12 min 09 s (`clean deploy` with the full suite).
- After: the same build without tests measured 4 min 26 s locally in the dry run (Javadoc and sources of 38 modules,
  signing, japicmp); CI measured 2 min 47 s for the comparable prerequisite install. Expect roughly 3-4.5 min, so a
  release drops from ~29 to ~21 min with the unchanged 17 min Central wait. The first real release records the actual
  figure in its run; a failed Central validation no longer repeats tests, and cheap failures surface in the PR.

No public behaviour of the framework changed (internal release tooling), so no reference docs, cheat sheet, recipe,
benchmark or changelog entries are needed.
<!-- SECTION:NOTES:END -->
