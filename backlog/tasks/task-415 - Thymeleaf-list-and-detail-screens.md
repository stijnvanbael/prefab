---
id: TASK-415
title: Thymeleaf list and detail screens
status: In Progress
assignee: []
created_date: '2026-11-29 12:00'
updated_date: '2026-11-30 12:00'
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
Note from TASK-042: render screens from `ClassManifest.responseFields()`; `@Omit` fields must never appear in a screen, and are also rejected as filter, autocomplete and view fields. See decision-018.

Follow [decision-017](../decisions/decision-017%20-%20Thymeleaf-generated-frontend.md): generate the thin aggregate/view screen adapter from TASK-430 and render through shared list/detail templates; do not generate HTML per aggregate or call REST controllers. Use the frontend-owned result model from `responseFields()`. List state stays in URL query parameters. For child aggregates, retain the parent path and call the parent-scoped service operation; show child links from the parent's detail screen. Download and reference links are generated from operation metadata. Empty, not-found and error pages remain server rendered and work without JavaScript.
<!-- SECTION:NOTES:END -->
