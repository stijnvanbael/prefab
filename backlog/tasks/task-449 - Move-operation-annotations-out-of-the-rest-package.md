---
id: TASK-449
title: Move operation annotations out of the rest package
status: To Do
assignee: []
created_date: '2026-12-01 12:00'
labels:
  - annotations
  - breaking-change
  - frontend
  - api-boundary
milestone: m-11
dependencies:
  - TASK-412
priority: high
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Found in the pre-1.0 API boundary scan (decision-020).

`be.appify.prefab.core.annotations.rest` holds the frontend-neutral operation model: `@Create`, `@Update`, `@Delete`,
`@GetById`, `@GetList`, `@Filter`/`@Filters`, `@Security`, `@Parent`, `@ViewOf`, `@Streaming`, `@Download`,
`@Autocomplete`, `@SortOrder`. Since decision-016, REST is one frontend among REST, Thymeleaf, MCP and GraphQL, and only
`HttpMethod` and the `method` / `path` attributes are REST-specific. Every application imports this package, so
renaming it after 1.0 breaks all of them; before 1.0 it is one mechanical change.

Decide the target package (for example `be.appify.prefab.core.annotations.operation`), and whether `method` / `path`
stay as attributes or move to a REST-specific annotation. Provide an OpenRewrite recipe (TASK-379) or a documented
search-and-replace for the import change.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 The target package and the placement of `method` / `path` are recorded in decision-016 or decision-020
- [ ] #2 Frontend-neutral operation annotations live in the new package; `core.annotations.rest` keeps only REST-specific types, or is removed
- [ ] #3 The processor, all frontends, the showcase, examples, recipes, cheat sheet, annotation reference, benchmark tasks and generated agent context use the new package
- [ ] #4 `CHANGELOG.md` gives the migration (recipe or exact import replacement)
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->

TASK-454 marked the tiers of the types this task moves (`package-info.java` per package, or a marker per type). Carry the markers along: a moved package needs its own `package-info.java`, otherwise the `api-boundary` test fails.
<!-- SECTION:NOTES:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
