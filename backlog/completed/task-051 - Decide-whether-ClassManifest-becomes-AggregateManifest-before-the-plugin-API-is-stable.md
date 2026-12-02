---
id: task-051
title: Decide whether ClassManifest becomes AggregateManifest before the plugin API is stable
status: Done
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
- [x] #2 The decision (split, rename, or keep) is recorded in decision-009 and applied before TASK-367 completes
- [x] #3 If split, built-in and external plugin modules compile against the new types without behaviour change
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

Implemented the split: `ClassManifest` remains the shared class/record description; `AggregateManifest` adds
`idField()`, `tenantIdField()` and `isAsyncCommit()`. Aggregate plugin hooks, aggregate operation derivation,
polymorphic subtype manifests, built-in plugins, and the Kafka, Pub/Sub, SNS/SQS and Avro plugin modules now use
the aggregate-specific type. Concrete polymorphic subtypes are wrapped even when they do not declare `@Aggregate`.

Updated the extension-point guide and the TASK-411 prototype to show the new callback types. The agent cheat sheet,
recipes and benchmark tasks remain unchanged: this compile-time extension metadata split does not change application
annotations, generated application behavior, or a common app-developer workflow. Generated files remain unchanged.

Added processor tests for aggregate-only metadata and polymorphic subtype callbacks. Verification: all 726 annotation-processor tests pass, including the new manifest tests. Processor and external plugin
modules compile their main and test sources with
`mvn -pl annotation-processor,kafka,pubsub,sns-sqs,avro-processor -am -DskipTests test-compile`. No Testcontainers
tests are in this verification scope.

PR #312 follow-up: Thymeleaf resolves linked aggregates independently of the frontend callbacks.
Both `ScreenTargets` lookups now use `AggregateManifest.from(TypeElement, ProcessingEnvironment)` so they can
derive operations without widening `AggregateOperations.of` back to `ClassManifest`.
`ScreenModel` uses the same factory for aggregate ID metadata and keeps `ClassManifest` for view fields.
<!-- SECTION:NOTES:END -->
