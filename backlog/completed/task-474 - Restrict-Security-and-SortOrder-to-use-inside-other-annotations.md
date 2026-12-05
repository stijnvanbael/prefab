---
id: TASK-474
title: Restrict @Security and @SortOrder to use inside other annotations
status: Done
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
- [x] #1 `@Security` and `@SortOrder` declare `@Target({})` and an explicit `@Retention`
- [x] #2 A test (for example in `api-boundary`) fails when an API annotation lacks `@Target` or `@Retention`
- [x] #3 The changelog lists the change under Breaking Changes with `Not automated: only affects annotations that had no effect`
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
- `Security` and `SortOrder` now declare `@Target({})`; `SortOrder` has `@Retention(SOURCE)` like `Security`, `GetList` and the other operation annotations, so nothing reads it from class files.
- New rule `BoundaryRules.annotationsWithoutTargetOrRetention` (with fixtures and `BoundaryRulesTest`) and `ApiBoundaryTest.everyApiAnnotationDeclaresTargetAndRetention` fail for any non-internal public annotation lacking either. It found one more: `EventHandlerConfig` had no `@Retention`; it now declares `CLASS`, its current default, so nothing changes.
- Changelog entry under Breaking Changes (`Not automated`). Cheat sheet, recipes and benchmark are unaffected: no documented usage placed these annotations outside an operation attribute.
- Verified: `api-boundary`, `rest`, `thymeleaf` and `annotation-processor` tests.
<!-- SECTION:NOTES:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [x] #1 All acceptance criteria are tested
- [x] #2 The build is green
- [x] #3 Code is clean (refactored)
<!-- DOD:END -->
