---
id: TASK-415
title: Thymeleaf list and detail screens
status: Done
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
- [x] #1 `@GetList` produces a list screen with sorting, paging and every `@Filter` operator as a filter input; filter state is kept in the URL
- [x] #2 `@GetById` produces a detail screen; binary fields offer `@Download`, `Reference` fields link to the referenced screen
- [x] #3 Child aggregates (`@Parent`) are listed on and navigable from their parent's detail screen
- [x] #4 `@ViewOf` list and detail views render as screens of their own
- [x] #5 Empty, not-found and error states are rendered, and the screens work without JavaScript
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
Note from TASK-042: render screens from `ClassManifest.responseFields()`; `@Omit` fields must never appear in a screen, and are also rejected as filter, autocomplete and view fields. See decision-018.

Follow [decision-017](../decisions/decision-017%20-%20Thymeleaf-generated-frontend.md): generate the thin aggregate/view screen adapter from TASK-430 and render through shared list/detail templates; do not generate HTML per aggregate or call REST controllers. Use the frontend-owned result model from `responseFields()`. List state stays in URL query parameters. For child aggregates, retain the parent path and call the parent-scoped service operation; show child links from the parent's detail screen. Download and reference links are generated from operation metadata. Empty, not-found and error pages remain server rendered and work without JavaScript.
<!-- SECTION:NOTES:END -->

## Implementation Notes

<!-- SECTION:IMPLEMENTATION_NOTES:BEGIN -->
- New module `thymeleaf` (`prefab-thymeleaf`): the `ThymeleafFrontendPlugin` (`FrontendPlugin`, id `thymeleaf`, policy
  `ALL_PUBLIC`) plus the runtime in one jar, like `prefab-kafka`. Applications only add the dependency.
- The plugin writes one `{Name}ScreenController` per aggregate and `@ViewOf` view in `{package}.infrastructure.thymeleaf`
  from the operation model (`AggregateOperations`/`ViewOperations`, never from REST types). It binds query parameters,
  calls the generated service (`getList(<Aggregate>Query)` for aggregates, `getList(Pageable, Principal, filters...)` for
  views) and fills the frontend-owned screen model (`ListScreen`, `DetailScreen`, `ScreenField`, `ScreenFilter`,
  `ChildSection`). Result fields come from `Operation.result().fields()`, i.e. `responseFields()` plus `@Computed`, so
  `@Omit` fields are never rendered. `@PreAuthorize` per operation comes from `Access.expression()`, as in REST.
- Shared templates live under `META-INF/prefab/thymeleaf/templates/prefab/{screens,fragments,widgets}`; no
  per-aggregate HTML is generated. Widgets are chosen by `FieldType` (`prefab/widgets/<type>`). Templates use method calls
  (`screen.title()`), plain links and GET forms, no script.
- Routes: `/ui/{kebab-plural}`, `/ui/{plural}/{id}`, `/ui/{plural}/{id}/{field}` (download). Child aggregates reuse
  `ControllerUtil.pathOf` so the parent path is preserved (`/ui/products/{productId}/product-variants`), and the child
  detail/download keeps the `belongsToParent` guard that REST has until TASK-426 moves it into the service.
- List state (page, size, `sort=property,dir` and one query parameter per filter) lives in the URL (`ScreenQuery`). Only
  columns the list offers as sortable are passed on to the service; the page size is capped at 100. Every `@Filter`
  operator has an input (text/search/number/date/datetime/select), derived from the filter parameter type.
- Child listing on a parent's detail screen: the child's controller implements `ChildSectionProvider` (annotated with the
  child list's `@PreAuthorize`), `ChildSections` (lazy, so a child that is also a parent does not depend on itself) asks
  the providers and skips a child list the user may not read.
- Error states: `@PrefabScreens` (a `@Controller` stereotype) lets `ScreenExceptionHandler` render `NotFoundException`
  (404), bad request/constraint/type mismatch (400), conflict (409) and unexpected failures (500, cause only logged) as
  server-rendered pages. Security exceptions are rethrown to the filter chain; `SecurityExceptions` recognizes them by
  name because Spring Security is optional.
- Template resolution is explicit (`PrefabThymeleafAutoConfiguration`): application `templates/prefab/**` (order 10), then
  Prefab defaults (order 20), both limited to `prefab/*` logical names. `ScreenViews` resolves
  `prefab/screens/<fully.qualified.Type>/<kind>` before the shared `prefab/screens/<kind>`. Deviation from the prototype
  of TASK-414: the per-type name uses the fully qualified type (as decision-017 says) instead of the kebab simple name, so
  two types with the same simple name cannot collide. Theme layer, widget/fragment overrides and the manifest check stay
  with TASK-418/TASK-419.
- Tests (60): generated source assertions with compile-testing (`ScreenControllerGenerationTest`), end-to-end rendering of
  the real generated controllers with MockMvc over mocked generated services and the real template engine
  (`ListScreenTest`, `DetailScreenTest`), unit tests of the runtime, auto-configuration test. The fixtures are Prefab
  aggregates processed by `PrefabProcessor` in the module's test compilation. A throwaway build of the showcase with the
  module on the classpath generated and compiled screens for all its aggregates (the showcase integration is TASK-422).
- Benchmark task `thymeleaf-list-and-detail` (validated: reference passes against the in-memory backend, starter fails);
  `PrefabModule.THYMELEAF` added. Docs: feature guide 7.22, generated artefacts 6.16, modules, cheat sheet row, recipe
  `thymeleaf-screens`.
- Limits recorded as follow-ups: create/update forms (TASK-416), shell/navigation (TASK-417), themes (TASK-418),
  fragment/widget overrides (TASK-419), labels and reference display fields (TASK-420; references show their id until
  then), CSRF and tenant scoping (TASK-421), showcase (TASK-422), polymorphic aggregates (TASK-435).
<!-- SECTION:IMPLEMENTATION_NOTES:END -->
