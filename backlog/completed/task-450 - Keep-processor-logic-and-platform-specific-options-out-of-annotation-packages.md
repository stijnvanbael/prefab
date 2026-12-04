---
id: TASK-450
title: Keep processor logic and platform-specific options out of annotation packages
status: Done
assignee: []
created_date: '2026-12-01 12:00'
labels:
  - annotations
  - refactoring
  - api-boundary
milestone: m-11
dependencies: []
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Found in the pre-1.0 API boundary scan (decision-020, rule 2).

The annotation packages of `prefab-core` contain implementation that becomes API by accident:

- `EventHandlerConfig.Util` (`core/.../annotations/EventHandlerConfig.java`) is processor logic, used only by the Kafka,
  Pub/Sub and SNS/SQS processor plugins.
- `AvscFiles.resolve(Avsc)` (`core/.../annotations/AvscFiles.java`) is processor logic for `@Avsc`.
- `ContentTypeValidator`, `FileSizeValidator` and the `MultipartFile*Validator` classes are public in
  `core.annotations.validation` (the multipart ones move with TASK-448).
- `EventHandlerConfig.autoOffsetReset` is a Kafka-only option on a platform-neutral annotation.

Move the logic to the processor, make validators non-API (decision-020), and decide where platform-specific consumer
options belong (for example a Kafka-specific annotation, or keep them and document which platforms honour each one).
The Avro annotations (`@Avsc`, `@AvscFile`, `@AvroSchema`, `@AvscInterface`) are handled by TASK-423.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 Annotation packages contain only annotations, their enums and constants
- [x] #2 Each `EventHandlerConfig` attribute is either honoured by every platform or clearly scoped to its platform, and the annotation reference says which
- [x] #3 Processor plugins compile against the relocated helpers with no behaviour change
- [x] #4 Breaking changes are listed in `CHANGELOG.md`; annotation reference and cheat sheet are updated where attributes change
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [x] #1 All acceptance criteria are tested
- [x] #2 The build is green
- [x] #3 Code is clean (refactored)
<!-- DOD:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
- `EventHandlerConfig.Util` moved to `be.appify.prefab.processor.event.EventHandlerConfigs` (annotation-processor); Kafka, Pub/Sub and SNS/SQS plugins use it.
- `AvscFiles` moved to `be.appify.prefab.avro.processor` (avro-processor); Kafka plugin and Avro processor updated.
- `ContentTypeValidator` and `FileSizeValidator` moved to `be.appify.prefab.core.internal.validation`. The `MultipartFile*Validator` classes stay in `prefab-rest` until TASK-448.
- Decision: `autoOffsetReset` stays on `@EventHandlerConfig`, documented as Kafka-only in the annotation reference and Javadoc; a separate Kafka annotation would add API surface for one attribute.
- The japicmp acknowledged-break list in `core/pom.xml` and the changelog (`Not automated`) and `upgrading.md` list the moves. No cheat-sheet/recipe/benchmark change: no attribute changed.
- Verified: core, avro-processor, kafka, pubsub and sns-sqs tests pass.
<!-- SECTION:NOTES:END -->
