---
id: TASK-415
title: Thymeleaf list and detail screens
status: To Do
assignee: []
created_date: '2026-11-29 12:00'
updated_date: '2026-11-29 12:00'
labels:
  - frontend
  - thymeleaf
  - feature
milestone: m-9
dependencies:
  - TASK-414
priority: high
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Generate list and detail screens for aggregates and `@ViewOf` views in an optional `prefab-thymeleaf` module, on the
model chosen in TASK-414.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 `@GetList` produces a list screen with sorting, paging and every `@Filter` operator as a filter input; filter state is kept in the URL
- [ ] #2 `@GetById` produces a detail screen; binary fields offer `@Download`, `Reference` fields link to the referenced screen
- [ ] #3 Child aggregates (`@Parent`) are listed on and navigable from their parent's detail screen
- [ ] #4 `@ViewOf` list and detail views render as screens of their own
- [ ] #5 Empty, not-found and error states are rendered, and the screens work without JavaScript
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
Note from TASK-042: render screens from `ClassManifest.responseFields()`; `@Omit` fields must never appear in a screen, and are also rejected as filter, autocomplete and view fields. See decision-015.
<!-- SECTION:NOTES:END -->
