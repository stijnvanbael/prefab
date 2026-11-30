---
id: TASK-436
title: Focus CI on affected changes
status: In Progress
assignee: []
created_date: '2026-11-30 13:55'
updated_date: '2026-11-30 13:55'
labels:
  - ci
  - build
dependencies: []
priority: medium
---

## Description

Replace unconditional full-reactor CI with change-aware verification, and require contributors and agents to run tests
focused on their changes instead of routinely running the full suite.

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 CI verifies changed Maven modules and downstream consumers, including inherited dependencies and copied showcase sources.
- [ ] #2 Documentation-only and contributor-instruction changes avoid unrelated Maven tests; documentation contracts remain checked.
- [ ] #3 Release guard checks run only for relevant changes; shared build changes and unknown paths conservatively get full verification.
- [ ] #4 Automated tests cover selection and Git diff edge cases; an explicit full CI run remains available.
- [ ] #5 Contributor instructions consistently require focused checks locally and in CI.
<!-- AC:END -->

## Implementation Plan

Use a standard-library Python planner to read reactor POM dependencies and classify Git changes. Install selected modules
and their Maven prerequisites without tests, then verify only affected modules. Test-only changes need not retest downstream
modules, except showcase tests copied by variants. Run recipe/workspace contracts separately when their external inputs
change. Keep the existing `build` job as the stable required check, with conditional steps rather than path-filtered triggers.
Provide manual full verification and cancel superseded runs on the same ref.

Initial fetch confirms HEAD equals origin/main. Rebase is blocked by pre-existing `.idea/encodings.xml` and `.idea/misc.xml`
edits; preserve them. This is contributor/build infrastructure only, with no public Prefab API or generated behaviour change.
