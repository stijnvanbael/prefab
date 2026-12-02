---
id: task-051
title: Decide whether ClassManifest becomes AggregateManifest before the plugin API is stable
status: In Progress
assignee: []
created_date: '2025-12-24 08:54'
updated_date: '2026-12-02 09:00'
labels:
  - refactoring
  - annotation-processor
milestone: m-11
dependencies: []
priority: low
ordinal: 34000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
`ClassManifest` is used for aggregates, but also for other types the processor inspects, and its name hides which
accessors are aggregate-specific. decision-009 lists the read accessors of `ClassManifest` as part of the provisional
plugin contract, so renaming or splitting it later breaks plugins. Decide now, before TASK-367 declares the API stable,
whether to introduce an `AggregateManifest` (with aggregate-specific accessors) and keep `ClassManifest` generic.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 Usages of `ClassManifest` for non-aggregate types are inventoried
- [ ] #2 The decision (split, rename, or keep) is recorded in decision-009 and applied before TASK-367 completes
- [ ] #3 If split, built-in and external plugin modules compile against the new types without behaviour change
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
Decision recorded in decision-009: retain `ClassManifest` for classes and records generally, and introduce an
aggregate-facing `AggregateManifest` for plugin callbacks.

Non-aggregate use inventory:
- `ViewWriter` and `ViewOperations` describe `@ViewOf` views; `ViewCommandWriter` also describes create forms.
- `DbMigrationWriter` traverses nested record/value-object fields for columns and indexes.
- `MongoIndexWriter`, `MongoIndexPlugin`, and `MongoMigrationWriter` traverse nested records.
- `VariableManifest.dependsOn` traverses record and list element types.

`PolymorphicAggregateManifest` also builds class manifests for concrete subtypes. Those subtypes may not themselves
carry `@Aggregate`; their aggregate role comes from the annotated sealed parent.

Implementation remains open: define the aggregate wrapper and migrate the aggregate-facing callback surface,
including built-in and external plugins, without changing generated behaviour. Update the extension documentation
and applicable agent-facing documentation and benchmark contracts for the public API change before TASK-367.
<!-- SECTION:NOTES:END -->
