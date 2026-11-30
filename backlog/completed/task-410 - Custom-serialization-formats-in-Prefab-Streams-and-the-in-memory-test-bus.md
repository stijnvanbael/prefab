---
id: TASK-410
title: Custom serialization formats in Prefab Streams and the in-memory test bus
status: Done
assignee: []
created_date: '2026-11-29 12:00'
updated_date: '2026-11-30 18:00'
labels:
  - streams
  - events
milestone: m-7
dependencies:
  - TASK-408
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Prefab Streams has its own key and value wire handling ("Key Serialization Wire Format (JSON + AVRO)" in the feature
guides), and the in-memory test bus re-uses the Kafka deserializer. Make sure every format implemented on the TASK-407
contract also works for stream keys and values, state stores, global stores and the in-memory bus, so that a new format
does not need stream-specific code.

Decision-015 makes state formats pluggable on the state type: `@StreamState(format = …)`. Without it state stays
JSON, also when the state type is an `@Event` in another format, so existing stores keep their encoding. Stores that
Kafka Streams rebuilds straight from a topic (global stores, source-topic `KTable`s) always use that topic's format.
Stores carry no transport metadata, so only formats that decode without it can be used for state.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 A format implemented on the contract is usable for Streams keys and values on source and sink topics, on the Kafka backend and on the in-process engine
- [x] #2 The in-memory test bus and the topology test harness round-trip events in any registered format
- [x] #3 The key wire format documentation describes the contract instead of listing JSON and Avro only
- [x] #4 Tests prove a test-only custom format end to end in a stream topology
- [x] #5 `@StreamState(format = …)` on a state type selects the format of its stores (Kafka state stores and changelogs, Postgres and MongoDB engine stores); without it state stays JSON
- [x] #6 Stores rebuilt from a topic use the topic's format; a conflicting `@StreamState` fails when the topology is built
- [x] #7 The processor rejects `@StreamState` with a format whose plugin returns `requiresMetadata()`; the docs state that changing a store's format needs a store reset
- [x] #8 `TracedValueSerde` no longer relies on values never starting with its marker bytes, or rejects formats that could
<!-- AC:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
Analysis (2026-11-30), after TASK-408 moved keys and values of every transport behind `SerializationFormat`:

- Source and sink values already go through the format of the topic on Kafka (`DynamicSerializer`/`DynamicDeserializer`),
  the Pub/Sub and SNS/SQS sinks and sources, and the in-memory bus (it reuses the transport encoders). Missing: tests
  that prove a format that Prefab does not know on the Streams paths (AC #1, #2, #4).
- Keys: stores use `JsonKeySerde` (format of the topic, `encodeKey`/`decodeKey`). Source and sink topics use the shared
  key shape (`StreamKeyEncoding`), the same bytes the event publishers write as Kafka key, in every format. Documented.
- State is where JSON is still hard-wired: Kafka store value serdes go through the registry (JSON for internal topics),
  `JsonStreamStateCodec` for the Postgres and MongoDB repositories, `TracedValueSerde` sniffs the first bytes.
- Plan: `@StreamState(format)` (core) + `StreamStates` lookup; `SerializationFormatPlugin.requiresMetadata()` and a
  processor check; Avro plugin generates for `@StreamState` types; Kafka `createStore` registers the changelog topic
  with the state format and uses it for keys and values; global stores that mirror their topic fail on a conflicting
  `@StreamState`; engine `FormatStreamStateCodec` writes `{type, encoding: format-v1, format, payload (base64)}` for
  types that declare a format and keeps JSON otherwise (the stored envelope names the format, so reads never depend on
  the annotation); `TracedValueSerde` wraps any plain payload that starts with its marker so the marker is unambiguous.
- Docs: feature guide (key wire format, state formats, store reset), extension point guide, cheat sheet, recipe,
  benchmark task.
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
**Contract.** `@StreamState(format)` (`be.appify.prefab.core.annotations`) and `StreamStates` (`declaredFormatOf`,
`formatOf`; `JsonFormat` counts as the default). `Wire.state()` is the wire of the engine's database stores.
`SerializationFormatPlugin.requiresMetadata()` (default `false`) and `StreamStateFormats` (processor): `@StreamState`
needs a plugin for the format (error names the module) and rejects `requiresMetadata()`. `AvroPlugin` also generates
converters, schema factory and reader-schema registrar for `@StreamState(format = AvroFormat.class)` types, and
`PrefabProcessor` now also triggers `writeAdditionalFiles` for a compilation that has state types but no events.

**Kafka.** `createStore` uses `StateFormat` when the state type selects a format: the value serde calls the format with
empty metadata and `Target.of(stateType)`, and the first time Kafka Streams hands it a changelog topic it registers the
topic's *format only* in the `EventRegistry` (not the type: a state type that is also written to a topic of its own must
keep resolving to that topic). The key serde of the store is wrapped so that the registration happens before the first
key, so keys follow the state format too. A topic that is registered in another format is an error. A global store whose
store type is its source type checks `@StreamState` against the topic format at `globalStore(...)` and fails with an
`IllegalArgumentException`; `@StreamState` on a generic type is an error; `Aggregation` and generic stores stay JSON.
`AvroFormat` accepts the transport's target class when its name matches the record's schema name, so a changelog topic
needs no type registration.

**Engine.** `JsonStreamStateCodec(SerializationFormats)` writes `{type, encoding: "format-v1", format, payload (base64)}`
for state types with `@StreamState`, and reads a stored envelope with the format it names, whatever the annotation says
now. Outbox messages stay JSON. The Postgres and MongoDB configurations pass the application's `SerializationFormats`
(optional). `AvroFormat` reads a bare datum (Pub/Sub, SNS/SQS, engine state) with the registered reader schema of the
target class, instead of failing without a writer schema; TASK-275 still makes payloads self-describing.

**TracedValueSerde (AC #8).** Chose to make the marker unambiguous instead of rejecting formats: `tolerant` wraps plain
payloads that start with the marker in an envelope with no origins, so every byte sequence that the serde writes and that
starts with the marker is an envelope. Readers are unchanged.

**Keys.** Source and sink keys keep the shared key shape (`StreamKeyEncoding`, the Kafka key the event publishers write),
in every format; store keys use `encodeKey`/`decodeKey` of the format. The feature guide section is rewritten as
"Keys, values and state: serialization formats".

**Test harness.** `KafkaTopologyTestHarness` registers the format an event declares with `@Event(format)` (was always
JSON) and loads extra formats from `META-INF/services/be.appify.prefab.core.format.SerializationFormat`; changelog topics
of `@StreamState` types are registered with their format. The in-process harness keeps objects and never serializes.

**Tests.** Test-only `TextRecordFormat` (engine test-jar, also used by Kafka tests): `CustomFormatTopologyTest` (source,
sink and state on `kafka` and `in-process`, raw bytes on Kafka), `StreamStateFormatTest` (store and changelog format,
global store conflict and match, keys, conflicting changelog), `FormatStreamStateTest` (engine codec), processor tests
(`StreamStateFormatsTest`, `AvroStreamStateTest`), `AvroFormatStateTest`, `TracedValueSerdeTest`,
`InMemoryBusCustomFormatTest`. Not run here (no Docker): the Postgres, MongoDB and SNS/SQS container tests; the codec is
shared and covered by `FormatStreamStateTest`.

**Gaps.** No Streams recipe or benchmark task exists for state yet (living document rule items 3 and 4): TASK-433. The
cheat sheet has an entry for `@StreamState`. The generated agent context is unchanged (it does not describe state types).
<!-- SECTION:NOTES:END -->
