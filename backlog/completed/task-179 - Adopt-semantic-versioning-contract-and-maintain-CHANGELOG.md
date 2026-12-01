---
id: TASK-179
title: Adopt semantic versioning contract and maintain CHANGELOG
status: Done
assignee: []
created_date: '2026-05-08 16:38'
updated_date: '2026-12-01 15:22'
labels: []
dependencies: []
priority: medium
ordinal: 160000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Adopt a formal semantic versioning contract with a `CHANGELOG.md`. Breaking annotation-level or behavior changes must be preceded by at least one minor-version deprecation cycle. This gives users a reliable upgrade path and signals framework maturity.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 CHANGELOG.md is added to the repository root
- [x] #2 All future releases include a changelog entry distinguishing breaking changes, new features, and bug fixes
- [x] #3 Breaking annotation or behavior changes are preceded by a deprecation cycle of at least one minor version
- [x] #4 The release process (release.sh) is updated to require a changelog entry before tagging
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [x] #1 All acceptance criteria are tested
- [x] #2 The build is green (release-flow checks pass; no Maven source or build configuration changed)
- [x] #3 Code is clean (refactored)
<!-- DOD:END -->

## Implementation Notes
<!-- SECTION:NOTES:BEGIN -->
Added `CHANGELOG.md` with the SemVer and one-minor-version deprecation policy and categorized notes under Unreleased. `release.sh` now requires the matching release section to contain non-empty Breaking Changes, New Features, and Bug Fixes categories before changing versions or tagging. The release-flow harness covers missing and mismatched entries, incomplete categories, and the successful path; CONTRIBUTING.md documents the format. The existing CI release gate runs this harness. No Maven source or build configuration changed.
<!-- SECTION:NOTES:END -->
