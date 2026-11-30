---
id: TASK-430
title: 'Operation model, frontend hook and frontend selection'
status: To Do
assignee: []
created_date: '2026-11-29 20:30'
updated_date: '2026-11-29 20:30'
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
- [ ] #1 The operation model covers every kind listed in decision-016, including parents, path variables, binary, streaming, views and polymorphic aggregates, with unit tests
- [ ] #2 The `frontends` attribute and default policies behave as decision-016 specifies, covered by parameterized tests
- [ ] #3 All existing annotation-processor and showcase tests pass with unchanged generated REST output
- [ ] #4 Annotation reference, extension-point guide, generated-artefacts §6.12, cheat sheet entry and recipe are updated; a benchmark task exercises `frontends`
<!-- AC:END -->
