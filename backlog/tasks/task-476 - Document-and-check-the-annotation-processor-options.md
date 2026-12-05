---
id: TASK-476
title: Document and check the annotation processor options
status: To Do
assignee: []
created_date: '2026-12-05 16:30'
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
- [ ] #1 Every option in `PrefabProcessor.getSupportedOptions()` is documented in the annotation or configuration reference
- [ ] #2 A test fails when the processor supports an option that the docs do not list
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
