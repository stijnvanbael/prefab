---
id: TASK-449
title: Move operation annotations out of the rest package
status: Done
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
- [x] #1 The target package and the placement of `method` / `path` are recorded in decision-016 or decision-020
- [x] #2 Frontend-neutral operation annotations live in the new package; `core.annotations.rest` keeps only REST-specific types, or is removed
- [x] #3 The processor, all frontends, the showcase, examples, recipes, cheat sheet, annotation reference, benchmark tasks and generated agent context use the new package
- [x] #4 `CHANGELOG.md` gives the migration (recipe or exact import replacement)
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
TASK-454 marked the tiers of the types this task moves (`package-info.java` per package, or a marker per type). Carry the markers along: a moved package needs its own `package-info.java`, otherwise the `api-boundary` test fails.
Owner decision: move reusable operation annotations to `be.appify.prefab.core.annotations.operation`. Keep `HttpMethod` and introduce repeatable `@RestEndpoint(operation = OperationAnnotation.class, method, path)` in `be.appify.prefab.core.annotations.rest`; it supplies REST-specific overrides while the REST frontend retains current operation-kind defaults when absent. The operation type is required to disambiguate multiple type-level routes. The shared processor may inspect path placeholders only to preserve service-key bindings; it does not generate routes. Other frontends do not interpret this metadata. A migration recipe is preferred because TASK-379 provides the upgrade module. The annotations, processor integration, migration recipe, and remaining fixture/feature-guide route migrations are in place; focused recipe and operation-model tests pass. The accepted extension-extraction work in TASK-412 is still incomplete.

Benchmark migration analysis: starter, reference, mutant, and brownfield base sources still contain legacy
`@Update(path = ..., method = ...)` attributes. Preserve their existing paths, methods, and security settings by
moving only the route attributes to `@RestEndpoint`; retain intentional differences between mutants and references.
The benchmark template explicitly includes `prefab-rest` so its HTTP tasks still discover the frontend after it is
removed from core; workspace tests check this dependency. The 57 legacy route annotations in 43 benchmark
starter, reference, mutant, and base-app files have been migrated, and a source contract test guards against
reintroducing the removed imports and update attributes. Container-backed benchmark application acceptance is skipped locally by policy and remains for CI. Focused migration, operation package, agent guidance, benchmark catalog, recipe documentation, and workspace tests pass.
<!-- SECTION:NOTES:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [x] #1 All acceptance criteria are tested
- [x] #2 The focused build and acceptance tests are green; container-backed benchmark tasks remain CI-only under the local image policy
- [x] #3 Code is clean (refactored)
<!-- DOD:END -->
