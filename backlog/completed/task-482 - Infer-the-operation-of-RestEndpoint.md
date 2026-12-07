---
id: TASK-482
title: Infer the operation of @RestEndpoint
status: Done
assignee: []
created_date: '2026-12-07 09:00'
labels:
  - rest
  - ergonomics
milestone: m-11
dependencies: []
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
`@RestEndpoint` makes the REST route configuration a chore compared to the old REST annotations, where a route was an
attribute of the operation annotation itself (`@Update(path = "/cancel")`). The replacement needs
`@RestEndpoint(operation = Update.class, path = "/cancel")` next to `@Update`, repeating the operation the element
already declares.

Analysis:

- `operation` is mandatory in the annotation, although the annotated element almost always declares exactly one
  operation annotation (`@Create` on a constructor, `@Update` or `@Streaming` on a method, `@Autocomplete` or
  `@Download` on a field). Only a type that declares several operations, or a type-level override for method-level
  operations, needs the explicit value.
- `method` is already optional and derives from the operation kind in `RestEndpointSettings` (`Create` POST, `Update`
  PUT, `Delete` DELETE, `GetById`/`GetList`/`Streaming`/`Autocomplete`/`Download` GET). The docs and examples still
  spell it out, so this task keeps that behaviour, documents the derivation in one place and stops showing a redundant
  `method` in examples.

Change: `operation` becomes optional. When it is omitted, the REST frontend uses the single operation annotation on the
element that carries `@RestEndpoint`. When the element declares none, or more than one, the compiler reports an error
that names the element and the operation annotations it declares and says to set `operation` explicitly. An
`@RestEndpoint` that omits `operation` twice on one element, or that repeats an operation already configured, is also
an error. This is backwards compatible: every existing `@RestEndpoint` keeps working.
<!-- SECTION:DESCRIPTION:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
- `RestEndpoint.operation` now defaults to `Annotation.class`, a sentinel that means "the only operation annotation on
  the element that carries `@RestEndpoint`". `RestEndpointSettings.configuredOperation` resolves it for the generators,
  using `declaredOperations` (create, update, delete, get-by-id, get-list, streaming, autocomplete, download;
  `@CreateOrUpdate` is a pairing, not a REST operation, so a create constructor with it still infers `@Create`).
  Inference is relative to the element holding the annotation, so the existing fallback from a method to its
  aggregate type never lets an inferred type-level endpoint configure the wrong operation.
- `RestEndpointValidator`, called from `PrefabProcessor` like `ServiceKeyValidator`, reports an endpoint whose
  operation cannot be inferred (none or several declared, naming them and showing the explicit form) and the same
  operation configured twice on one element. It runs without a frontend on the classpath.
- `method` needed no change: `RestEndpointSettings` already derives it from the operation kind. It is now documented in
  the `@RestEndpoint` attribute table, and examples no longer repeat the default (`PUT` for `@Update`).
- Backwards compatible, so no upgrade recipe: every `@RestEndpoint(operation = ...)` keeps working.
- Updated: `annotation-reference.md`, `feature-guides.md`, the cheat sheet entry for custom actions, the
  `aggregate-rest-crud` recipe, the showcase aggregates (now with an import instead of fully qualified names), the
  `rest-custom-action` benchmark reference, and the changelog. The generated agent context describes the resolved
  routes, not the annotation, so it is unchanged.
- Verified: `RestEndpointOperationInferenceTest` (new), the `rest` package tests, `FrontendContractTest`,
  `OperationModelTest`, `SharedRequestFrontendIsolationTest`, `ServiceKeyValidationTest`, `RecipeDocumentationTest`,
  `WorkspaceFactoryTest`, `AgentGuidanceBundleTest`, and a compile of `examples/showcase` with its generated routes.
  Container-based tests were not run.
<!-- SECTION:NOTES:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 `@RestEndpoint(path = ...)` without `operation` configures the single operation annotation on the same element
- [x] #2 With no operation annotation, or more than one, on the element the compiler reports a clear error naming the element, the operations found and the fix
- [x] #3 Two `@RestEndpoint` annotations that resolve to the same operation on one element are a compile error
- [x] #4 An omitted `method` derives from the operation; this is documented, and examples and recipes no longer repeat the default
- [x] #5 Reference docs, cheat sheet, recipe, benchmark task, changelog and the generated agent context are updated or checked
<!-- AC:END -->
