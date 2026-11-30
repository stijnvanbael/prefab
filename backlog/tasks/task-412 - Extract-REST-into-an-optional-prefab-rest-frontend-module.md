---
id: TASK-412
title: Extract REST into an optional prefab-rest frontend module
status: To Do
assignee: []
created_date: '2026-11-29 12:00'
updated_date: '2026-11-29 12:00'
labels:
  - frontend
  - refactoring
  - rest
milestone: m-8
dependencies:
  - TASK-411
priority: high
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Move REST controller, request record, OpenAPI and HTTP test-client generation into a `prefab-rest` frontend module on
the contract from TASK-411, so that REST is one frontend among others. Existing applications must keep working: the
dependency path that users have today keeps generating exactly the same REST API.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 REST generation lives in `prefab-rest` and uses only the frontend contract
- [ ] #2 Existing applications get the same controllers, paths, OpenAPI and test clients without code changes; the showcase and its variants prove it
- [ ] #3 An application without `prefab-rest` compiles and gets services but no controllers
- [ ] #4 modules.md, getting-started, the cheat sheet and recipes describe the new module and the upgrade path
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
Note from TASK-042: keep `OmittedFields` validation and `SortRestrictions` in the shared layer; only the response record writer (`HttpWriter`) moves to `prefab-rest`. See decision-015.
<!-- SECTION:NOTES:END -->
