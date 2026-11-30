---
id: TASK-435
title: Thymeleaf screens for polymorphic aggregates
status: To Do
assignee: []
created_date: '2026-11-30 12:30'
updated_date: '2026-11-30 12:30'
labels:
  - frontend
  - thymeleaf
  - feature
milestone: m-9
dependencies:
  - TASK-415
priority: low
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
TASK-415 generates list and detail screens for plain aggregates and `@ViewOf` views only. A polymorphic (sealed)
aggregate has operations in the model (`AggregateOperations.isPolymorphic()`), but the screen model has no way yet to
show the fields of its subtypes: the list can only use the common fields and the detail screen needs the fields of the
concrete subtype of the item.

Decide how a polymorphic aggregate is presented (common columns plus a type column on the list; the subtype's
`responseFields()` on the detail screen) and generate its screens through the same shared templates.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 A polymorphic aggregate with `@GetList` and `@GetById` gets a list screen with its common fields and a detail screen with the fields of the item's subtype; `@Omit` fields never appear
- [ ] #2 References to a polymorphic aggregate link to its detail screen
- [ ] #3 Feature guide 7.22 no longer lists polymorphic aggregates as not covered
<!-- AC:END -->
