---
id: TASK-436
title: Focus CI on affected changes
status: Done
assignee: []
created_date: '2026-11-30 13:55'
updated_date: '2026-11-30 14:15'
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
- [x] #1 CI verifies changed Maven modules and downstream consumers, including inherited dependencies and copied showcase sources.
- [x] #2 Documentation-only and contributor-instruction changes avoid unrelated Maven tests; documentation contracts remain checked.
- [x] #3 Release guard checks run only for relevant changes; shared build changes and unknown paths conservatively get full verification.
- [x] #4 Automated tests cover selection and Git diff edge cases; an explicit full CI run remains available.
- [x] #5 Contributor instructions consistently require focused checks locally and in CI.
<!-- AC:END -->

## Implementation Plan

Use a standard-library Python planner to read reactor POM dependencies and classify Git changes. Install selected modules
and their Maven prerequisites without tests, then verify only affected modules. Test-only changes need not retest downstream
modules, except showcase tests copied by variants. Run recipe/workspace contracts separately when their external inputs
change. Keep the existing `build` job as the stable required check, with conditional steps rather than path-filtered triggers.
Provide manual full verification and cancel superseded runs on the same ref.

Initial fetch confirms HEAD equals origin/main. Rebase is blocked by pre-existing `.idea/encodings.xml` and `.idea/misc.xml`
edits; preserve them. This is contributor/build infrastructure only, with no public Prefab API or generated behaviour change.

## Implementation Notes

- Added a dependency-free Python selector, tested against the actual reactor and temporary Git repositories. PR selection
  uses the merge base; pushes cover the entire pushed range. Renames include old and new paths; unavailable history falls
  back explicitly to full verification.
- The graph includes inherited dependencies, annotation processor paths, exported test JARs and copied showcase inputs.
  Production changes include downstream consumers; ordinary test changes do not. Recipe links also trigger documentation
  contracts when their source targets change, including the newly merged Thymeleaf examples.
- CI retains the stable `build` check without workflow path filters, conditionally sets up Java and runs Maven/release
  checks, prints its scope, supports manual full verification, and cancels superseded runs.
- Prerequisites are installed with `-DskipTests` (not `maven.test.skip`) so exported test JARs remain available.
- Updated AGENTS.md and CONTRIBUTING.md to require focused verification both locally and in CI. No app-developer
  reference/recipe/benchmark changes are warranted: this changes contributor automation, not Prefab's public behaviour.
- Rebased onto origin/main using Git autostash, restoring both unrelated IDE edits. TASK-435 was taken by that upstream
  update, so this task uses TASK-436.
- After rebasing: all 21 selector tests and the five RecipeDocumentationTest/WorkspaceFactoryTest tests passed. IDE build
  validation and workflow error inspections passed. A standalone actionlint download was unavailable because the local
  TLS revocation check failed; no certificate checks were disabled.
