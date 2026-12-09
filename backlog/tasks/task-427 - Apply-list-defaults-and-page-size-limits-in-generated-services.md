---
id: TASK-427
title: Apply list defaults and page-size limits in generated services
status: To Do
assignee: []
created_date: '2026-11-29 20:30'
updated_date: '2026-12-09 12:00'
labels:
  - frontend
  - rest
milestone: m-15
dependencies: []
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
`getList(Pageable, ...)` relies on the REST controller for `@GetList(sorted)` (`@SortDefault`) and on Spring Data
web's `max-page-size` for an upper bound; only the `getList(<Aggregate>Query)` overload applies the default sort
(decision-016, gap G4). Views have the same split. Another frontend gets unsorted, unbounded pages.

TASK-042 added `SortRestrictions`, which rejects a client sort on an `@Omit` field in the generated list service. The
general rule of which properties a client may sort and filter by still lives in controller conventions; make it a
service rule here too.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Generated list services apply `@GetList(sorted)` when the requested sort is empty, for aggregates and views
- [ ] #2 Generated list services cap the page size with a documented `prefab.*` property defaulting to today's effective REST limit
- [ ] #3 Generated list services reject sorting by a property that is not a sortable response field, building on `SortRestrictions`
- [ ] #4 REST behaviour is unchanged; tests cover both service overloads
- [ ] #5 Configuration reference documents the property
<!-- AC:END -->
