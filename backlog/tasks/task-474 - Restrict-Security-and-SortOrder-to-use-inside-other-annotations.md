---
id: TASK-474
title: Restrict @Security and @SortOrder to use inside other annotations
status: To Do
assignee: []
created_date: '2026-12-05 16:30'
labels:
  - api
  - annotations
milestone: m-11
dependencies: []
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Found in the second pre-1.0 compatibility scan of 2026-12-05 (decision-020).

`be.appify.prefab.core.annotations.operation.Security` and `SortOrder` have no `@Target`, so they compile on any
declaration (a class, a field, a method), where the processor ignores them. They are only meant as values of
`@Create(security = ...)`, `@GetList(sorted = ...)` and the like. `AvscFile` already declares `@Target({})` for the
same purpose.

Adding `@Target({})` after 1.0 makes code that compiles today fail, so it is a breaking change then; now it only
affects misuse. `SortOrder` also has no `@Retention` (defaults to `CLASS`); give it an explicit one, consistent with
`Security` (`SOURCE`), unless the processor needs it in class files.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 `@Security` and `@SortOrder` declare `@Target({})` and an explicit `@Retention`
- [ ] #2 A test (for example in `api-boundary`) fails when an API annotation lacks `@Target` or `@Retention`
- [ ] #3 The changelog lists the change under Breaking Changes with `Not automated: only affects annotations that had no effect`
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
