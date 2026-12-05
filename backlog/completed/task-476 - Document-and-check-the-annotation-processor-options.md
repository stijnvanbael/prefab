---
id: TASK-476
title: Document and check the annotation processor options
status: Done
assignee:
  - '@claude'
created_date: '2026-12-05 16:30'
updated_date: '2026-12-05 18:00'
labels:
  - api
  - configuration
  - testing
milestone: m-11
dependencies: []
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Found in the second pre-1.0 compatibility scan of 2026-12-05 (decision-020).

The compatibility policy makes every `-Aprefab.*` option that the annotation and configuration references document
stable, but nothing checks that the options the processor accepts are documented:

- `prefab.builder.setterPrefix` is declared in `PrefabProcessor`'s `@SupportedOptions` and read by
  `PrefabContext`, but no document mentions it, so it is not covered by the policy.
- `ConfigurationReferenceTest` compares the runtime `prefab.*` properties with `configuration.md`, but not the
  processor options. `@SupportedOptions` (plus the `prefab.plugin.*` and `prefab.frontend.*` families added in
  `getSupportedOptions()`) is the source of truth.

Document every supported option (or stop supporting the undocumented one) and add a test, like
`ConfigurationReferenceTest`, that fails when a supported option is missing from the docs. Renaming the inconsistent
option names is TASK-478.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 Every option in `PrefabProcessor.getSupportedOptions()` is documented in the annotation or configuration reference
- [x] #2 A test fails when the processor supports an option that the docs do not list
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [x] #1 All acceptance criteria are tested
- [x] #2 The build is green
- [x] #3 Code is clean (refactored)
<!-- DOD:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
`PrefabProcessor.getSupportedOptions()` supports ten names: eight fixed options and `prefab.frontend.<id>.default` for
`rest`, `mcp`, `graphql` and `thymeleaf`. Undocumented before this task: `prefab.builder.setterPrefix` (only mentioned
in `generated-artefacts.md`), `prefab.diagnostics.stacktrace` (extension points §8.8) and `prefab.handwritten.severity`
(generated artefacts §6.13), none of them in the annotation or configuration reference. The other options were only
described in prose across the annotation reference.

- The "Annotation Processor Options" section of `configuration.md` is now the complete table of options, each with its
  default and a link to the detailed description. `prefab.plugin.<id>.enabled` is listed too although
  `getSupportedOptions()` does not claim it (side issue TASK-480: javac warns about it).
- `ProcessorOptionsReferenceTest` (api-boundary, next to `ConfigurationReferenceTest`) reads the table rows and fails
  when an option of `new PrefabProcessor().getSupportedOptions()` matches none of them; a `<placeholder>` in a
  documented name stands for one segment. Verified that removing the `setterPrefix` row fails the test.
- `compatibility.md` now points the stable option names at that table and lists the test under "What the build checks".
- No public behaviour changed, so the cheat sheet, recipes and benchmark need no update.
<!-- SECTION:NOTES:END -->
