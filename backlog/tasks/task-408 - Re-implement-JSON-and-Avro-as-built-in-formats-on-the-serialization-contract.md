---
id: TASK-408
title: Re-implement JSON and Avro as built-in formats on the serialization contract
status: To Do
assignee: []
created_date: '2026-11-29 12:00'
updated_date: '2026-11-29 16:00'
labels:
  - events
  - refactoring
milestone: m-7
dependencies:
  - TASK-407
priority: high
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Move the existing JSON and Avro handling behind the contract chosen in TASK-407, so they are the first two
implementations rather than special cases. This is a refactoring: generated code and wire formats must not change,
except where TASK-407 decides otherwise and documents the migration.

Absorbs the Avro decoupling of TASK-126 where the two overlap.

Decided in decision-015: a runtime `SerializationFormat` (Spring bean, `be.appify.prefab.core.format`) plus a
compile-time `SerializationFormatPlugin`, selected with `@Event(format = <format class>)`. Avro stays inside
`prefab-core` for now (phase 1), in its final package `be.appify.prefab.avro.format`; TASK-423 moves it out. The
TASK-407 prototype (`be.appify.prefab.test.inmemory.messaging.formatspike`) shows the runtime shape on the in-memory
bus.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 JSON and Avro are implemented as formats on the contract; transports and processor plugins no longer branch on `Serialization`
- [ ] #2 Generated sources of the showcase and its variants are identical before and after, or every difference is explained in the pull request
- [ ] #3 Kafka, Pub/Sub, SNS/SQS, the in-memory bus and Prefab Streams use the contract for values and keys
- [ ] #4 Existing `serialization = JSON | AVRO` code compiles unchanged
- [ ] #5 The extension point guide documents how to write a format, with a test-only custom format as the worked example
- [ ] #6 `@Event(format = …)` takes the runtime format class and defaults to `SerializationFormat.Unspecified`; the format resolves as explicit `format` → explicit `serialization` → `-Aprefab.events.format` → `JsonFormat`, and the `@Event` Javadoc documents that order and the compiler option
- [ ] #7 Setting both `format` and `serialization` is a compile error; a format class without a matching `SerializationFormatPlugin` is a compile error naming the module to add
- [ ] #8 `JsonFormat` is in `be.appify.prefab.core.format` and `AvroFormat` in `be.appify.prefab.avro.format` inside `prefab-core`; Avro converters, reader schemas and the Confluent registry support move out of `EventRegistry` and `KafkaSchemaRegistrySupport` into the Avro format
- [ ] #9 Every transport stamps `prefab-content-type` and base64-encodes payloads of a `binary()` format on text-only transports
- [ ] #10 `PrefabPlugin.avroSchemaOf`, `toAvroValueOf` and `fromAvroValueOf` are deprecated in favour of `SerializationFormatPlugin.customType`
- [ ] #11 The TASK-407 prototype package `formatspike` is removed
- [ ] #12 Cheat sheet, recipes and benchmark tasks use `format = …` instead of `serialization`
<!-- AC:END -->
