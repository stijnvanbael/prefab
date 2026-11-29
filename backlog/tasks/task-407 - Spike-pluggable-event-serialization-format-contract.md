---
id: TASK-407
title: 'Spike: pluggable event serialization format contract'
status: To Do
assignee: []
created_date: '2026-11-29 12:00'
updated_date: '2026-11-29 12:00'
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
- [ ] #1 The contract is recorded as an ADR in `backlog/decisions/`, covering selection, compile-time and runtime responsibilities, transport metadata and versioning
- [ ] #2 Every current JSON/Avro branch in the processor and runtime is inventoried and mapped to a contract method, or listed as transport-specific with a reason
- [ ] #3 A throw-away prototype format (for example a trivial text format) round-trips one event over the in-memory bus through the proposed contract
- [ ] #4 Implementation tasks of this milestone are updated to match the decision
<!-- AC:END -->
