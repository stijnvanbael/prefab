---
id: TASK-312
title: Publish formal GitHub releases alongside Maven Central releases
status: Done
assignee: []
created_date: '2026-11-16 15:43'
labels: [release, devops]
dependencies: []
priority: medium
---

## Description
<!-- SECTION:DESCRIPTION:BEGIN -->
Extend the existing release workflow so users receive a formal GitHub Release for a successfully published Prefab version, not only a Git tag and Maven deployment.

Related: completed TASK-041 (Maven publication) and TASK-179 (semantic versioning/changelog). `.github/workflows/release.yml` invokes `release.sh`, which tags and deploys but does not create a GitHub Release. Preserve the repository's existing tag convention.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 A release is created against the exact release tag/commit only after artifact publication is confirmed; failed publication never produces a success-shaped public release.
- [x] #2 Notes identify version, changes, breaking changes/upgrade guidance when applicable, Maven coordinates and documentation links; use TASK-179's changelog when available.
- [x] #3 Reruns are idempotent for an existing tag/release and support recovery after partial failure without republishing or retagging artifacts.
- [x] #4 Stable versus prerelease classification is explicit, permissions are minimal, and release inputs are validated.
- [x] #5 Document and verify successful, failed-publication and rerun paths using existing workflow/script test conventions.
<!-- AC:END -->

## Implementation Plan
<!-- SECTION:PLAN:BEGIN -->
Map release phases and publication confirmation, add an idempotent GitHub Release step using the existing automation, and document recovery before enabling it.
<!-- SECTION:PLAN:END -->

## Analysis
- `release.sh` verifies the Central bundle, commits and pushes the release tag, publishes the bundle, then advances and pushes the next development version. A GitHub Release must be created only after `ReleasePublisher upload` succeeds.
- Keep a durable Central publication record with the next-development commit so a rerun after publication skips deployment and retagging. If a run stops after the tag push but before that record is committed, require an operator-confirmed Central deployment ID and verify its published state before recovering.
- `release/test-release-flow.sh` is the existing mocked shell-flow test convention. It can assert publication/release ordering, failure behavior, and reruns without network access.
- `CHANGELOG.md` was added on `main` while this change was being rebased. The release guard now requires the matching complete changelog section, and GitHub Release notes use that tagged section. Preserve plain version tags, accept semantic-version prerelease suffixes, and explicitly mark those GitHub Releases as prereleases.

## Implementation Notes
- Central uploads now request automatic publication, and the release process waits for the definitive `PUBLISHED` state before recording the deployment or creating a GitHub Release.
- The publication ledger ties each version to its tag commit and Central deployment ID. Reruns use it to create a missing GitHub Release without uploading or tagging again; recovery without a ledger requires an operator-provided deployment ID confirmed as published by Central.
- Release notes use the required tagged changelog section and include the version, Maven coordinates, documentation links, and upgrade guidance. Stable and prerelease versions are explicitly classified.
- `bash -n release.sh release/test-release-flow.sh`, `bash release/test-release-flow.sh`, and the focused JDK 21 compile/run of `ReleaseBundleTest` passed. `actionlint` was unavailable locally, so the workflow YAML was not checked with that tool.
