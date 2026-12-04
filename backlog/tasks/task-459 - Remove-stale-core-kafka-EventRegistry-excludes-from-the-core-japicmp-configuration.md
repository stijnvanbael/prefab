---
id: TASK-459
title: Remove stale core.kafka.EventRegistry excludes from the core japicmp configuration
status: To Do
assignee: []
created_date: '2026-12-04 12:00'
labels:
  - refactoring
  - api-boundary
dependencies:
  - TASK-447
  - TASK-451
priority: low
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
TASK-447 moved `EventRegistry` from `be.appify.prefab.core.kafka` to `be.appify.prefab.core.messaging` and updated the
japicmp includes in `core/pom.xml`. The acknowledged-break excludes still name `be.appify.prefab.core.kafka.EventRegistry#...`
and no longer match anything. They were left untouched because the pull request of TASK-451 edits the same lines.

Once TASK-451 is merged, remove the stale excludes (or rewrite them to the new package if the break is still in the
baseline), and check that `RuntimeApiCompatibilityTest` still passes.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 `core/pom.xml` has no exclude that names the former `core.kafka.EventRegistry`
- [ ] #2 `RuntimeApiCompatibilityTest` and the japicmp check of `prefab-core` pass
<!-- AC:END -->
