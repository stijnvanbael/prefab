---
id: TASK-430
title: 'Operation model, frontend hook and frontend selection'
status: Done
assignee: []
created_date: '2026-11-29 20:30'
updated_date: '2026-11-30 10:00'
labels:
  - frontend
  - architecture
  - feature
milestone: m-8
dependencies: []
priority: high
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Implement the contract of decision-016 in the annotation processor:

- the immutable, sealed operation model per aggregate and view (kinds, service binding with parameter roles, input,
  result fields, `Access`, exposure, documentation, context), prototyped in `backlog/prototypes/task-411`;
- a frontend hook on the provisional plugin API (frontend id, default policy, per-aggregate generation, test support,
  agent-context section);
- the `frontends` attribute on `@Aggregate`, the operation annotations and `@ViewOf`, `Frontend` id constants, the
  `-Aprefab.frontend.<id>.default` option and the compile error for unknown ids;
- the REST-only consumers (`AggregateEndpoints` in the agent context, `HandWrittenControllerCheck`,
  `ConformanceTestPlugin`) moved onto the model, and the agent context restructured into a shared operations section
  plus per-frontend sections.

Generated REST output must stay byte-identical for existing applications.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 The operation model covers every kind listed in decision-016, including parents, path variables, binary, streaming, views and polymorphic aggregates, with unit tests
- [x] #2 The `frontends` attribute and default policies behave as decision-016 specifies, covered by parameterized tests
- [x] #3 All existing annotation-processor and showcase tests pass with unchanged generated REST output
- [x] #4 Annotation reference, extension-point guide, generated-artefacts §6.12, cheat sheet entry and recipe are updated; a benchmark task exercises `frontends`
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:IMPLEMENTATION_NOTES:BEGIN -->
- `prefab-core`: `Frontend` id constants and a `frontends` attribute (`String[]`, default `{}`) on `@Aggregate`, `@Create`,
  `@Update`, `@Delete`, `@GetById`, `@GetList`, `@Download`, `@Streaming`, `@Autocomplete` and `@ViewOf`.
- Operation model in `processor.operation`: sealed `Operation` (`Create`, `AsyncCreate`, `Update`, `AsyncUpdate`,
  `Delete`, `GetById`, `GetList`, `Download`, `Streaming` pull/push, `Autocomplete`, `ViewQuery`, `ViewCommand`) with
  service binding by parameter role, input, result (fields from `responseFields()` plus `@Computed`), `Access`,
  resolved exposure, declared frontends, default description and the annotated `source()` element.
  `AggregateOperations.of(ClassManifest | PolymorphicAggregateManifest)`, `ViewOperations.ofView/ofCommands`.
  Parent, tenant field, polymorphic subtypes, filters and default sort are carried too. Added a `PRINCIPAL` role for view
  services on top of the seven roles of decision-016. Update operations have no `PARENT_ID` parameter
  because the service has none yet (TASK-426).
- Hook in `processor.frontend`: `FrontendPlugin` (id, default policy, per-aggregate and per-view generation, test
  support, agent-context section), `FrontendPolicy`, `FrontendSelection` (INTERNAL wins, operation replaces aggregate,
  else default policy), `Frontends` (registry, `-Aprefab.frontend.<id>.default=all|explicit`), `FrontendValidator`
  (unknown id and invalid option are compile errors naming the module to add). REST is always a known id.
- REST honours the selection: all REST plugins call `ExposureResolver.isExposed(context, ...)`; view controllers, create
  forms and view commands honour `frontends` too (the view `exposure` is still ignored for view controllers, as before).
  Services are always generated.
- Moved onto the model: `AggregateEndpoints` became `RestEndpoints` (also lists downloads, streams and autocompletes,
  and only endpoints REST exposes), used by the agent context, `HandWrittenControllerCheck` and `ConformanceTestPlugin`.
  The paired update of a create-or-update is no longer listed separately, so its conformance test is not duplicated.
  The agent context lists operations once per aggregate (access and exposing frontends) and each frontend adds its own
  section (`RestFrontendPlugin`: "REST endpoints").
- Verified: compiled the showcase with the previous and the new processor; all generated main, test and test-support
  sources are identical, only `agent-context.md` differs. `FrontendSelectionTest` (parameterized policy matrix),
  `OperationModelTest`, `FrontendContractTest` added.
- Docs: annotation reference ("Frontend selection"), extension points 8.11, generated-artefacts 6.12, cheat sheet row,
  recipe `choose-frontends`, benchmark task `rest-frontend-selection` (not run: needs Docker).
- Follow-ups: the REST operation plugins still derive their own logic next to the model (TASK-412 moves them);
  view operations are not listed in the agent context.
<!-- SECTION:IMPLEMENTATION_NOTES:END -->
