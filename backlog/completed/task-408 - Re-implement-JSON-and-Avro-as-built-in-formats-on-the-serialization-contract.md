---
id: TASK-408
title: Re-implement JSON and Avro as built-in formats on the serialization contract
status: Done
assignee: []
created_date: '2026-11-29 12:00'
updated_date: '2026-11-30 12:00'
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
- [x] #1 JSON and Avro are implemented as formats on the contract; transports and processor plugins no longer branch on `Serialization`
- [x] #2 Generated sources of the showcase and its variants are identical before and after, or every difference is explained in the pull request
- [x] #3 Kafka, Pub/Sub, SNS/SQS, the in-memory bus and Prefab Streams use the contract for values and keys
- [x] #4 Existing `serialization = JSON | AVRO` code compiles unchanged
- [x] #5 The extension point guide documents how to write a format, with a test-only custom format as the worked example
- [x] #6 `@Event(format = …)` takes the runtime format class and defaults to `SerializationFormat.Unspecified`; the format resolves as explicit `format` → explicit `serialization` → `-Aprefab.events.format` → `JsonFormat`, and the `@Event` Javadoc documents that order and the compiler option
- [x] #7 Setting both `format` and `serialization` is a compile error; a format class without a matching `SerializationFormatPlugin` is a compile error naming the module to add
- [x] #8 `JsonFormat` is in `be.appify.prefab.core.format` and `AvroFormat` in `be.appify.prefab.avro.format` inside `prefab-core`; Avro converters, reader schemas and the Confluent registry support move out of `EventRegistry` and `KafkaSchemaRegistrySupport` into the Avro format
- [x] #9 Every transport stamps `prefab-content-type` and base64-encodes payloads of a `binary()` format on text-only transports
- [x] #10 `PrefabPlugin.avroSchemaOf`, `toAvroValueOf` and `fromAvroValueOf` are deprecated in favour of `SerializationFormatPlugin.customType`
- [x] #11 The TASK-407 prototype package `formatspike` is removed
- [x] #12 Cheat sheet, recipes and benchmark tasks use `format = …` instead of `serialization`
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
**Runtime (`prefab-core`).** `be.appify.prefab.core.format` holds `SerializationFormat`, `Wire`, `SerializationFormats`
(lookup by class), `FormatDecoding` (read, then migrate on the tree when the version requires it), `JsonFormat` and the
`FormatConfiguration` auto-configuration (imported by the Kafka, Pub/Sub and SNS configurations too). `AvroFormat`,
`AvroFormatCustomizer` and `AvroKeyRecordMapper` (moved from `prefab-streams-kafka`) are in `be.appify.prefab.avro.format`.
`EventRegistry` stores one format class per topic (`format(topic)`, `formatOrDefault`, `topicsWithFormat`); reader schemas
and converters moved into `AvroFormat`, the registry validation into `AvroFormat.clientProperties`, `KafkaSchemaRegistrySupport`
keeps the constants and `enableMockSchemaRegistry`. The `Event.Serialization` overloads of `register*` stay, deprecated.

**Transports.** `DynamicSerializer`/`DynamicDeserializer`, `PubSub*`, `Sns*`/`Sqs*` and the Streams `JsonKeySerde` only look the
format up; they stamp `prefab-content-type` plus format metadata (Kafka headers, Pub/Sub attributes, SNS message attributes)
and SNS base64-encodes when `binary()`. The in-memory bus and the Streams sinks reuse them. Kafka and the other transports
keep their previous bytes: `JsonFormat` uses Spring Kafka's mapper on the Kafka wire and the application's mapper elsewhere;
`AvroFormat` uses the Confluent framing on Kafka and bare binary on Pub/Sub and SNS/SQS (TASK-275 still open).

**Processor.** `SerializationFormatPlugin` (`formatType`, `customType`), `JsonFormatPlugin`, `EventFormats` (resolution:
explicit `format`, explicit `serialization` read from the annotation mirror, `-Aprefab.events.format`, `JsonFormat`; both set is
an error; no plugin is an error naming the module). `AvroPlugin` is the Avro plugin and selects its events through `EventFormats`;
`AvroCustomTypes` asks format plugins first, then the deprecated `avroSchemaOf`/`toAvroValueOf`/`fromAvroValueOf` hooks.
Generated Avro reader-schema registrars implement `AvroFormatCustomizer`.

**AC #2 (generated sources).** Built the showcase and the pubsub, sns-sqs, mongodb and in-memory variants before and after:
the only differing generated files are `*EventTypeRegistrar` (`Event.Serialization.X` became `XFormat.class`, the `Event` import
became the format import) and `*ReaderSchemaRegistrar` (`EventRegistryCustomizer` became `AvroFormatCustomizer`).
The in-memory showcase (160 tests, including Avro over the Kafka codec) passes.

**Decisions and gaps.** The runtime signature differs from the ADR sketch (`Wire`, `read`/`Payload`, `prepare`); noted in
decision-015. Not done here, left to their tasks: `PrefabContext.recordsOf/contractOf` and the `@Avsc` checks in shared code
(TASK-126), `asyncApiSchema`/`validateEvolution`/`requiresMetadata` (TASK-409, TASK-410), `@StreamState` (TASK-410), moving
Avro out of core (TASK-423), self-describing Avro on Pub/Sub and SNS/SQS (TASK-275). The worked example of the extension
guide is the test-only `KeyValueTextFormat` with `CustomFormatTransportTest`; the TASK-407 `formatspike` package is gone.
Container-based tests (Postgres, Pub/Sub emulator) were not run here: no Docker in this environment.
<!-- SECTION:NOTES:END -->
