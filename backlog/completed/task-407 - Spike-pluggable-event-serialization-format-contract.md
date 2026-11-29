---
id: TASK-407
title: 'Spike: pluggable event serialization format contract'
status: Done
assignee: []
created_date: '2026-11-29 12:00'
updated_date: '2026-11-29 16:00'
labels:
  - spike
  - events
  - architecture
milestone: m-7
dependencies: []
priority: high
type: spike
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
`@Event(serialization = ...)` is a closed enum (`JSON`, `AVRO`), and format-specific branching is spread over the
annotation processor (schema generation, AVSC-first records, AsyncAPI, mothers) and the runtime (`DynamicSerializer` /
`DynamicDeserializer` on Kafka, `PubSubSerializer`/`PubSubDeserializer`, `SnsSerializer`/`SqsDeserializer`, the
in-memory bus, the Streams key wire format, the schema registry support). Adding Protobuf or HL7 today means touching
all of them.

Design one contract that a format module implements once and that every transport uses. Questions to settle:

- How a format is selected: open the enum into an identifier (for example `@Event(format = "protobuf")`) while keeping
  `serialization = JSON | AVRO` source compatible, plus an application-wide default.
- Compile-time side: schema generation or schema-first code generation (as AVSC-first does today), validation of
  supported field types with clear processor errors, AsyncAPI schema contribution, mother and example support.
- Runtime side: encode/decode for values and Streams keys, content type and schema identity in transport metadata
  (headers/attributes), registry integration as an optional part of a format.
- Versioning: how `@Event(version)`, `@EventMigration`, compatibility baselines and `@PreviousName` work per format.
- Relation to TASK-180 (provider SPIs), TASK-126 (Avro concerns leaking into other plugins) and TASK-275 (schema
  identity on Pub/Sub and SNS/SQS).
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 The contract is recorded as an ADR in `backlog/decisions/`, covering selection, compile-time and runtime responsibilities, transport metadata and versioning
- [x] #2 Every current JSON/Avro branch in the processor and runtime is inventoried and mapped to a contract method, or listed as transport-specific with a reason
- [x] #3 A throw-away prototype format (for example a trivial text format) round-trips one event over the in-memory bus through the proposed contract
- [x] #4 Implementation tasks of this milestone are updated to match the decision
<!-- AC:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
1. Analysis and inventory (below) — done.
2. Owner decides the open questions at the end of the analysis — done.
3. Write the ADR in `backlog/decisions/` (AC #1) from the proposed contract — done, decision-015 (accepted).
4. Throw-away prototype: a trivial text format (`key=value` lines) on a draft `EventFormat` interface, wired into
   `KafkaMessageCodec` only, round-tripping one event over the in-memory bus in a test (AC #3). Not merged as API. — done.
5. Update TASK-408, TASK-409, TASK-410, TASK-021, TASK-126 and TASK-275 to match the ADR (AC #4). — done, plus TASK-423.
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
### Analysis (2026-11-29)

#### Findings that shape the contract

- **Migrations already have a format-neutral model.** `EventMigrator` works on a Jackson `JsonNode`; Avro gets there
  through `AvroTrees.toTree`. So a format only has to decode to a tree; `@EventMigration` needs no per-format work.
- **Compatibility baselines are format-neutral too.** `EventContract` compares field names, types and optionality.
  Only formats with positional identity (Protobuf field numbers) need to add their own checks.
- **The in-memory bus and the event conformance test add no format branches.** `KafkaMessageCodec`,
  `PubSubMessageCodec` and `SnsMessageCodec` reuse the transport encoders, and `ConformanceTestPlugin` round-trips
  through `MessageCodec`. Once the transports use the contract, both work with any format for free.
- **Type identity is split between format and transport.** JSON on Kafka uses Spring's `__TypeId__` header, Pub/Sub
  the `type` attribute, SNS the `subject`, and generic bindings `prefab-event-type`. Avro on Kafka ignores all of
  these and resolves the class from the writer schema name (plus `@PreviousName` and reader-schema aliases). The
  transport has to pass its type hint to the format, and the format may override it.
- **Avro is wired into `prefab-core`.** Core has a compile dependency on `org.apache.avro`, `EventRegistry` has
  `toAvro`/`fromAvro`/`registerReaderSchema`, and the Kafka path depends on Confluent's
  `GenericAvroSerializer`. To make Avro a regular format, its runtime has to leave core.
- **SNS bodies are text.** `SnsSerializer` base64-encodes Avro. That is a transport rule ("binary payloads are
  base64 on text-only transports"), not an Avro rule, so a format should declare whether its output is binary.
- **Streams state is internal storage, not wire format.** `JsonStreamStateCodec` (Postgres/Mongo engine stores) and
  `StreamKeyEncoding` always use JSON, whatever the event format. Kafka Streams changelogs are also registered as
  JSON (`AutoRegisterPrefabStreamsTestDecorator`). Only source topics, sink topics and global stores fed from topics
  cross the wire.
- **`TracedValueSerde` sniffs the first bytes** (`0xFF 'P' 'T' 0x01`) to tell enveloped from legacy values. That is
  safe for JSON, Confluent Avro (`0x00`), Avro single-object (`0xC3 0x01`) and Protobuf (`0xFF` has wire type 7,
  which is invalid). A format that writes raw, unframed binary could collide. TASK-410 should move the trace origins
  to headers or keep JSON for traced stores.

#### Inventory of JSON/Avro branches (AC #2)

Runtime:

| Location | What branches | Contract mapping |
|---|---|---|
| `core/kafka/DynamicSerializer` (`serialize` x2, eager Avro serializer) | JSON via Spring `JsonSerializer`; Avro via `ConversionService` → `GenericRecord` → Confluent serializer; typed events via `EventRegistry.toAvro` | `EventFormat.encode` |
| `core/kafka/DynamicDeserializer` (`deserialize`, `deserializeAvro/Json`, `resolveTargetClass`, `resolveAgainstReaderSchema`) | type from `__TypeId__` vs from schema name; reader/writer schema resolution | `EventFormat.decode` (type hint in, format may resolve its own) |
| same, migration branch | `mapper.readTree` vs `AvroTrees.toTree` | `EventFormat.decodeTree` |
| `core/kafka/KafkaSchemaRegistrySupport` | registry required only when an AVRO topic exists | Avro format's optional Kafka registry integration, transport-specific |
| `core/pubsub/PubSubSerializer`, `PubSubDeserializer` (x3) | JSON text vs raw Avro binary without writer schema (broken, TASK-275) | `encode` / `decode` / `decodeTree`; schema identity via metadata or self-describing payload |
| `core/sns/SnsSerializer`, `SqsDeserializer` (x4) | JSON text vs base64 Avro | `encode` / `decode`; base64 is transport-specific (driven by `EventFormat.binary()`) |
| `core/serialization/ConcreteAvroSupport` | Avro read for generic bindings | `decode` with an `EventType` target |
| `core/versioning/AvroTrees` | Avro → tree | moves into the Avro format's `decodeTree` |
| `core/kafka/EventRegistry` (`register*(…, Serialization)`, `serialization(topic)`, `hasSerialization`, `topicsWithSerialization`, `toAvro`/`fromAvro`, `readerSchemaFor`) | per-topic format and Avro converters/schemas | registry stores a format **id** per topic; Avro converters and schemas move into the Avro format |
| `streams-kafka/JsonKeySerde`, `AvroKeyRecordMapper` | key bytes JSON vs Avro by topic format | `EventFormat.encodeKey` / `decodeKey` |
| `streams-kafka/KafkaPrefabStream.resolveSerialization`, `streams-pubsub/PubSubStreamSink.serializationFor`, `test/…/InMemoryBusStreamSink.serializationFor` | inherit the format of an output type, default JSON | registry `formatFor(type)` with the application default |
| `streams-kafka/testing/AutoRegister*TestDecorator` (x6) | internal topics registered as JSON | transport-specific: internal topics keep JSON |
| `streams-kafka/TracedValueSerde` | relies on first-byte sniffing | transport-specific, see finding above |
| `streams-engine/JsonStreamStateCodec`, `streams/StreamKeyEncoding` | always JSON | transport-specific: internal state, not on the contract |
| `test/inmemory/messaging/*MessageCodec` | none (delegates to transport encoders) | follows automatically |

Compile time:

| Location | What branches | Contract mapping |
|---|---|---|
| `core/annotations/Event.serialization()` + `enum Serialization` | closed selection | `@Event(format = "…")`, see selection below |
| `processor/event/EventTypeRegistrarWriter` (`buildRegistrarType`, `writeAvscRegistrar`) | writes the enum into registrars | writes the resolved format id |
| `avro-processor/AvroPlugin.writeAdditionalFiles` | selects events with `AVRO` or `@Avsc` | `EventFormatPlugin.generate(events of this format)` |
| `avro-processor/EventSchemaFactoryWriter`, `EventToGenericRecordConverterWriter`, `GenericRecordToEventConverterWriter`, `ReaderSchemaRegistrarWriter` | Avro schema, converters, reader schema registration | private to the Avro format |
| `avro-processor/AvscPlugin`, `AvscEventWriter`, `AvscRecordRegistry`, `AvscSnapshotPlugin` | schema-first records and migration snapshots | `EventFormatPlugin.contributeEvents` (schema-first) + snapshot generation |
| `processor/PrefabContext.eventElements()` / `localAvscInterfaces`, `PrefabProcessor.hasAvscAnnotations` (round deferral) | `@Avsc` scanning in shared code | generic contributed-events API (TASK-126 AC #1, #2) |
| `processor/mother/MotherPlugin`, `assertion/AssertionPlugin`, `event/ConsumerWriterSupport` (`isConcreteAvscRecordOf`, `hasAvscEventWithoutConcreteType`), `event/EventPlatformPluginSupport.isAvscGeneratedRecord` | map generated record ↔ contract interface | `PrefabContext.contractOf(record)` / `recordsOf(contract)` fed by contributing formats |
| `processor/event/asyncapi/EventSchemaDocumentationPlugin` (`resolveAvscEvents`, `isAvscInterface`) | AVSC expansion; JSON Schema for all | `EventFormatPlugin.asyncApiSchema` returns `schemaFormat` + schema (AsyncAPI 3 multi-format schemas) |
| `processor/event/EventBindings` line 173 | rejects generic Avro bindings on `@Avsc` | `EventFormatPlugin.validate` |
| `processor/PrefabPlugin.avroSchemaOf` / `toAvroValueOf` / `fromAvroValueOf` | Avro-named `@CustomType` hooks on every plugin | format-scoped custom-type mapping hook; Avro-named hooks deprecated |
| `processor/agent/AgentContextRenderer` line 191 | prints ", Avro" | format display name |
| `processor/ConformanceTestPlugin`, `event/EventContract`, `EventVersioningValidator` | none | unchanged; formats may add evolution checks |

#### Proposed contract (input for the ADR)

Follows ADR-009: compile-time hooks are `PrefabPlugin`s found by `ServiceLoader`, runtime hooks are Spring beans.
A format module ships both halves (like `prefab-avro` + `prefab-avro-processor` today).

**Selection.** Add `String format() default ""` to `@Event`; `serialization` becomes deprecated and is mapped to
`"json"`/`"avro"`. The processor resolves: explicit `format` → explicit `serialization` (detectable through
`AnnotationMirror.getElementValues()`, which only holds explicit values) → application default from
`-Aprefab.events.format` → `"json"`. The default must be a compiler option because generated code depends on it.
An unknown id is a compile error listing the formats on the processor path, so typos still fail at compile time.
Constants such as `EventFormats.JSON` / `EventFormats.AVRO` in core keep it typo-safe in source.

**Compile time — `EventFormatPlugin` (processor SPI).**
- `id()`, `displayName()`.
- `validate(event)`: reject unsupported field types with a processor error on the field.
- `generate(events)`: schemas, converters and registrars for events of this format.
- `contributeEvents(context)`: schema-first records (AVSC-first, proto-first, HL7 profiles) and their contract
  interfaces, consumed through `PrefabContext` instead of `@Avsc` checks (absorbs TASK-126).
- `asyncApiSchema(event)`: `schemaFormat` media type plus schema document.
- `customType(type)`: how a `@CustomType` is written for this format, replacing the Avro-named hooks.
- optional `validateEvolution(baseline, current)`: extra compatibility rules (Protobuf numbers).

**Runtime — `EventFormat` (Spring bean in core, one per id).**
- `id()`, `contentType()`, `binary()`.
- `encode(topic, payload)` → bytes + format metadata entries (for example a schema id).
- `decode(context)` → event; the context carries topic, bytes, transport-neutral metadata, the transport's type hint
  and the target `Class`/`EventType`.
- `decodeTree(context)` → `JsonNode` for `EventMigrator`.
- `encodeKey` / `decodeKey` for Streams keys.

**Transport metadata.** Transports keep owning type identity, version headers and the mapping to Kafka headers,
Pub/Sub attributes and SNS message attributes. They add `prefab-content-type` with the format's content type, so a
consumer can detect a format mismatch, and they pass format metadata entries through unchanged. Text-only
transports (SNS) base64-encode when `binary()` is true. Schema identity is the format's job: the payload is
self-describing or the identity travels in format metadata. Avro keeps the Confluent framing on Kafka (no wire
change, TASK-408 AC #2); TASK-275 picks the encoding for Pub/Sub and SNS/SQS within this rule.

**Registries.** Optional and format-owned. The Confluent registry integration becomes part of the Avro format's
Kafka support instead of `KafkaSchemaRegistrySupport` in core.

**Versioning.** `@Event(version)` and the version headers stay transport metadata; migrations run on
`decodeTree`; baselines stay `EventContract`, extended by `validateEvolution`; `@PreviousName` stays neutral for
type renames and each format maps field renames (Avro aliases, Protobuf ignores names, JSON uses
`EventEvolutionModule`).

**Relations.** TASK-126 is absorbed by `contributeEvents` and the custom-type hook. TASK-180: `EventFormat` is
independent of `MessagingProvider`; a messaging provider consumes formats and never implements one. TASK-275 is
the first user of the schema-identity rule.

#### Open questions for the owner

1. `format` as a `String` id (proposed; validated at compile time) or a class literal (type-safe, but couples the
   annotation to format modules)?
2. Avro's runtime leaves `prefab-core` for `prefab-avro`. Avro users already add `prefab-avro-processor`; is the
   extra runtime dependency acceptable, with core keeping a transitive dependency for one minor release?
3. Streams state stores and internal topics stay JSON and off the contract. This narrows TASK-410 AC #1 ("state and
   global stores") to global stores fed from topics. Agreed?
4. Default format as compiler option `-Aprefab.events.format` only, or also a check that a runtime property
   matches it?
#### Owner decisions (2026-11-29)

1. **Selection by class literal**, not a string id: `@Event(format = AvroFormat.class)`. One extra class on the
   compile classpath of event modules is acceptable.
2. **Avro leaves core in two phases**: behind the contract inside `prefab-core` first (TASK-408), moved to
   `prefab-avro` in a later major. Note: core cannot depend on `prefab-avro` during a transition (cycle), so the
   format class gets its final package `be.appify.prefab.avro.format` from the start.
3. **State store formats are pluggable too**, declared on the state type (`@StreamState(format = …)`). Default stays
   JSON so existing stores keep their encoding; stores rebuilt from a topic use the topic's format.
4. **Default format in the POM** (`-Aprefab.events.format`), documented on `@Event` so it is discoverable.

The ADR (decision-015) renames the runtime interface to `SerializationFormat` (it now covers state as well as events)
and the processor SPI to `SerializationFormatPlugin`; the analysis above still says `EventFormat` / `EventFormatPlugin`.
It also adds `requiresMetadata()`, because stores carry no headers and a format used for state must decode without them.
#### Outcome (2026-11-29)

- **ADR:** decision-015 (accepted) records the contract.
- **Prototype:** `test/src/test/java/be/appify/prefab/test/inmemory/messaging/formatspike/`. A draft
  `SerializationFormat`, a `key=value` text format and a stand-in transport codec. `SerializationFormatSpikeTest`
  round-trips an event over `InMemoryEventBus`, migrates a v1 message through `decodeTree` and rejects a message
  with a foreign `prefab-content-type`. It is throw-away; TASK-408 AC #11 removes it.
- **Prototype limits:** it covers values only. Keys, state stores, generic bindings (`EventType`) and the
  compile-time half are not prototyped; the inventory above maps them to the contract.
- **Tasks updated:** TASK-408 (selection, packages, content type, hook deprecation, docs), TASK-409 (HL7 annotation,
  type from `MSH-9`), TASK-410 (rewritten around `@StreamState`), TASK-021, TASK-126 and TASK-275 (decision
  references). New: TASK-423 moves Avro out of core in a major release.
- **Verification:** `mvn -pl test -am test -Dtest=SerializationFormatSpikeTest` gives 3 tests, all passing.
<!-- SECTION:NOTES:END -->
