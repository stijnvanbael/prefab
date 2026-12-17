---
id: decision-015
title: Pluggable serialization format contract
date: '2026-11-29'
status: accepted
related_tasks:
  - TASK-407
  - TASK-408
  - TASK-409
  - TASK-410
  - TASK-021
  - TASK-126
  - TASK-180
  - TASK-275
  - TASK-423
---

## Context

`@Event(serialization = JSON | AVRO)` is a closed enum. TASK-407 inventoried the code that branches on it: four
runtime serializer/deserializer pairs (Kafka, Pub/Sub, SNS/SQS, the Prefab Streams key serde), the `EventRegistry`
with Avro converters and reader schemas, the Kafka schema registry checks, and on the processor side the Avro plugins
plus `@Avsc` checks in shared code (`PrefabContext`, mothers, assertions, AsyncAPI, consumer writers). Adding
Protobuf (TASK-021) or HL7 v2 (TASK-409) today means touching all of them.

The inventory also showed what is already format-neutral and must stay so:

- `EventMigrator` migrates a Jackson `JsonNode` tree; Avro is converted to a tree first (`AvroTrees`).
- Compatibility baselines (`EventContract`) compare field names, types and optionality.
- The in-memory bus and the generated event conformance test reuse the transport encoders.
- Type identity, version headers and generic binding identity (`prefab-event-type`) are transport metadata.

Avro's runtime lives in `prefab-core` (a compile dependency on `org.apache.avro`, `EventRegistry.toAvro/fromAvro`,
`KafkaSchemaRegistrySupport`), so every application carries it.

Prefab Streams stores state with an internal JSON codec, whatever the event format. Stores rebuilt directly from a
topic (global stores, and source-topic `KTable`s when Kafka Streams reuses the source topic as changelog) already
have to use that topic's format.

## Decision

### One format, two halves

A serialization format is a pair, found and wired per ADR-009:

- a runtime **`SerializationFormat`** (interface in `prefab-core`, package `be.appify.prefab.core.format`); each
  implementation is a Spring bean, one per class;
- a compile-time **`SerializationFormatPlugin`** (a `PrefabPlugin`, found by `ServiceLoader`) that names the runtime
  class it belongs to.

A format module ships both, like `prefab-avro` and `prefab-avro-processor` today. JSON and Avro become the first two
formats (TASK-408); no transport or processor plugin branches on a format afterwards.

### Selection

- `@Event(format = AvroFormat.class)`: a class literal of the runtime `SerializationFormat` implementation. Typos
  fail compilation and IDEs navigate to the format. The format module is then on the compile classpath of every
  module that declares events in it, which is accepted.
- The attribute defaults to the sentinel `SerializationFormat.Unspecified.class`. The processor resolves an event's
  format as: explicit `format` → explicit `serialization` (deprecated, mapped to `JsonFormat` / `AvroFormat`; an
  explicit value is visible through `AnnotationMirror.getElementValues()`) → the compiler option
  `-Aprefab.events.format=<fully qualified class name>` → `JsonFormat`. Setting both `format` and `serialization`
  is a compile error.
- The default lives in the build because generated code depends on it. The `@Event.format` Javadoc documents the
  compiler option and the resolution order, so it is found from the annotation.
- Each generated registrar records the resolved format class, so modules compiled with different defaults work
  together.
- A format class with no matching `SerializationFormatPlugin` on the processor path is a compile error that names
  the module to add.
- Settings only one format needs (HL7 message type and trigger event, Protobuf field numbers) go on that format's own
  annotation. Such an annotation on an event whose resolved format is a different one is a compile error.
- Class names are part of the stable contract (ADR-009): `be.appify.prefab.core.format.JsonFormat` and
  `be.appify.prefab.avro.format.AvroFormat`.

### Compile-time responsibilities (`SerializationFormatPlugin`)

- `formatType()`: the runtime class this plugin generates for.
- `validate(type)`: reject unsupported field types with an error on the field.
- `generate(types)`: schemas, converters and registrars for the events and state types of this format.
- `contributeEvents(context)`: schema-first records (AVSC-first, proto-first, HL7 profiles) and the contract
  interfaces they implement. `PrefabContext` exposes them generically (`recordsOf(contract)`, `contractOf(record)`),
  replacing every `@Avsc` check in shared code (absorbs TASK-126).
- `asyncApiSchema(type)`: the AsyncAPI `schemaFormat` media type and schema document.
- `customType(type)`: how a `@CustomType` is written in this format. `PrefabPlugin.avroSchemaOf`, `toAvroValueOf`
  and `fromAvroValueOf` are deprecated in favour of it.
- optional `validateEvolution(baseline, current)`: compatibility rules on top of `EventContract` (Protobuf numbers
  and reserved numbers).
- `requiresMetadata()`: whether a payload can only be decoded with its transport metadata (see state stores).

### Runtime responsibilities (`SerializationFormat`)

- `contentType()` and `binary()`.
- `encode(context)` returns the bytes and format metadata entries (for example a schema id). The context is an
  `EncodeContext` with the topic, the publication and the `Wire` (see decision-024).
- `decode(context)` returns the value. The context carries the topic, the bytes, transport-neutral metadata, the
  transport's type hint and the target `Class` or `EventType`. A format whose payload identifies its own type (Avro
  schema name, HL7 `MSH-9`) may override the hint.
- `decodeTree(context)` returns a `JsonNode` for `EventMigrator`.
- `encodeKey` / `decodeKey` for Prefab Streams keys.

The `EventRegistry` stores a format class per topic. Avro converters and reader schemas move from the registry into
the Avro format.

### Transport metadata

Transports keep type identity, version headers and generic binding identity, and map metadata to Kafka headers,
Pub/Sub attributes and SNS message attributes. They add `prefab-content-type` with the format's content type and
pass format metadata through unchanged. Text-only transports (SNS bodies) base64-encode when `binary()` is true.

Schema identity is the format's responsibility: the payload is self-describing or the identity travels in format
metadata. Avro keeps the Confluent framing on Kafka, so the Kafka wire format does not change. TASK-275 chooses the
Avro encoding for Pub/Sub and SNS/SQS within this rule. Schema registries are optional, format-owned integrations;
the Confluent registry support moves into the Avro format.

### Versioning

- `@Event(version)`, `minSupportedVersion` and the version headers stay transport metadata.
- `@EventMigration` runs on `decodeTree`, so migrations work for every format.
- Baselines stay `EventContract`, extended by `validateEvolution`.
- `@PreviousName` stays format-neutral for type renames; each format maps field renames (Avro aliases, Protobuf field
  numbers, JSON through `EventEvolutionModule`).
- Schema-first formats generate their own migration snapshots, as `AvscSnapshotPlugin` does today.

### Prefab Streams state

State formats are pluggable too, declared on the state type: `@StreamState(format = AvroFormat.class)` in
`be.appify.prefab.core.annotations`, so the processor generates the format's artefacts for it.

- Without `@StreamState`, state stays JSON, also when the state type is an `@Event` in another format. Existing
  stores keep their encoding.
- Stores rebuilt from a topic (global stores, source-topic `KTable`s) always use the topic's format. A conflicting
  `@StreamState` fails when the topology is built.
- Stores carry no transport metadata, so a format used for state must decode with empty metadata and a known target
  type. The processor rejects `@StreamState` with a format whose plugin returns `requiresMetadata()`.
- Changing the format of an existing store needs a store reset; Prefab does not convert stored values.

### Avro moves out of core in two phases

1. TASK-408: Avro is implemented behind the contract but stays in `prefab-core`, in package
   `be.appify.prefab.avro.format`. No dependency or wire change.
2. Next major release: that package moves to `prefab-avro`, unchanged. Avro users add `prefab-avro`; source code
   compiles unchanged. A separate task tracks it.

## Consequences

- A new format is one runtime module and one processor module; transports, Streams and the in-memory bus need no
  change.
- `serialization` is deprecated and removed in a later major release; the cheat sheet and recipes switch to
  `format` in the same pull request as TASK-408 (living document rule).
- `SerializationFormat`, `SerializationFormatPlugin`, `@StreamState` and the format class names become stable
  contracts under ADR-009 (the plugin hook stays internal, outside the plugin API, until the plugin contract is frozen; TASK-367).
- `TracedValueSerde` tells enveloped from legacy values by their first bytes. A format whose values could start with
  `0xFF 'P' 'T' 0x01` breaks that; TASK-410 moves trace origins out of the value bytes or rejects such formats.
- TASK-180: a messaging provider consumes formats and never implements one.

## Alternatives considered

- **String format id** (`format = "avro"`, validated at compile time): keeps event-contract jars free of format
  classes, but typos are only caught by the processor and IDEs cannot navigate. Rejected in favour of type safety.
- **Format selected by the format's own annotation** (`@Hl7Message` implies HL7): less to write, but the format is
  implicit and JSON/Avro have no annotation to imply it.
- **Move Avro out of core at once**: cleaner, but breaks existing Avro builds and turns TASK-408 from a refactoring
  into a breaking change. Keeping core dependent on `prefab-avro` during a transition is impossible (`prefab-avro`
  depends on core).
- **Runtime default format property**: cannot change generated code, so it could only check the compiler option.
- **State always JSON**: simpler, but leaves no way to keep compact Avro state; rejected by the owner.
- **State inherits the event format of its type**: would silently change the encoding of existing stores.

## Implementation notes (TASK-408)

The runtime contract differs from the sketch above in three places, all forced by keeping wire formats unchanged:

- `encode(topic, publication, wire)` and `decodeKey(..., wire)` take a `Wire` (transport plus client properties).
  Avro keeps the Confluent framing and the registry on Kafka and bare binary on Pub/Sub and SNS/SQS, and the Streams
  key serde needs the streams client properties. Formats that do not care ignore it. `publication` is a
  `TypedEvent` for a generic binding.
- `read(context)` returns a `Payload` (`target()`, `value()`, `tree()`); `decode` and `decodeTree` are defaults on it.
  This lets a transport plan the migration for the type that a self-describing format resolved (Avro schema name)
  without parsing the payload twice. `Target` is either a plain event class or a concrete generic binding.
- `prepare(wire)` lets a format fail at startup when a transport is created (Avro without a schema registry).

`SerializationFormatPlugin` has `formatType()` and `customType(type)` for now. `validate`, `contributeEvents`,
`asyncApiSchema`, `validateEvolution` and `requiresMetadata` arrive with the work that needs them (TASK-126, TASK-409,
TASK-410); Avro and `@Avsc` awareness in shared processor code is untouched here.

## Implementation notes (TASK-410)

- `@StreamState(format)` is in `be.appify.prefab.core.annotations`; `SerializationFormatPlugin.requiresMetadata()` exists and
  the processor rejects such a format for state. The Avro plugin generates for `@StreamState` types too.
- Kafka state stores register the changelog topic with the format only, never the state type; global stores that mirror their
  topic fail on a conflicting `@StreamState`. The engine stores a JSON envelope `{type, encoding: format-v1, format, payload}`,
  so a stored row always names the format that wrote it.
- `TracedValueSerde` was made unambiguous (plain payloads that start with the marker are wrapped in an envelope without origins)
  instead of rejecting formats.
- Source and sink keys keep the shared key shape in every format; keys of stores follow the format.

## Implementation notes (TASK-275)

Avro on Pub/Sub and SNS/SQS uses **Avro single-object encoding** (`C3 01`, the CRC-64-AVRO fingerprint of the writer
schema, the binary datum), implemented in `AvroFormat` and not in the transports. The format also returns the metadata
entry `prefab-avro-encoding: single-object`, which transports pass through as an attribute.

- **Why not the Confluent wire format**: it needs a schema registry on transports that have none, and Kafka already
  uses it. Single-object encoding needs no infrastructure and the fingerprint is computed from the schema that the
  generated `*SchemaFactory` beans already provide.
- **Writer schemas**: the format maps fingerprints to schemas. Every registered reader schema (the current version of
  each event) is in the map; `AvroFormat.registerWriterSchema` adds older versions, which an application keeps. The
  fingerprint covers the parsing canonical form, so defaults, aliases and documentation do not change it.
- **Decoding** reads the datum with its writer schema into a `GenericRecord` and then follows the path of Kafka: type
  resolution by schema name and previous names, resolution against the reader schema (defaults, aliases, type
  promotion) and `decodeTree` for event migrations.
- **Migration**: a payload without the attribute and without a marker followed by a known fingerprint is a bare datum
  and is read against the reader schema, as before. Consumers are upgraded before publishers.
- **State stores** (`Wire.STATE`) keep the bare encoding: a stored row carries no attribute and Prefab does not convert
  stored values.
