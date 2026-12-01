---
id: TASK-453
title: Remove unused and misleading helpers from core.spring and core.util
status: To Do
assignee: []
created_date: '2026-12-01 12:00'
labels:
  - cleanup
  - refactoring
  - api-boundary
milestone: m-11
dependencies: []
priority: low
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Found in the pre-1.0 API boundary scan (decision-020).

- `core.util.ServiceLocator` and `core.spring.SpringServiceLocator` (a `@Component` picked up by
  `PrefabCoreConfiguration`'s component scan) have no users in Prefab, the examples or generated code. Delete them.
- `core.spring.Page` is a record that implements `org.springframework.data.domain.Page` under the same simple name,
  inviting wrong imports in applications. Decide whether it is API (then rename, for example `PrefabPage`) or
  generated-code support (then mark it).
- `core.spring.StorageService` is a public `@Component` that writes uploads to `deleteOnExit` temp files and throws a
  bare `RuntimeException`. Decide whether it is API (then document the lifecycle, throw a specific exception and
  consider an SPI for other storage), or internal.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 `ServiceLocator` and `SpringServiceLocator` are removed
- [ ] #2 `Page` and `StorageService` are assigned a decision-020 tier and changed accordingly
- [ ] #3 Removals and renames are listed in `CHANGELOG.md`
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
