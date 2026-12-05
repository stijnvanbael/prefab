---
id: decision-024
title: Parameter objects for format encoding
date: '2026-12-05'
status: accepted
related_tasks:
  - TASK-477
---

## Context

`SerializationFormat` is `@Implementable`, so after 1.0 a minor release may only add `default` methods to it. Its
decode side already takes a parameter object (`read(DecodeContext)`), so new information can be added as a record
component. The encode side took positional arguments: `encode(topic, publication, wire)`, `encodeKey(topic, key,
wire)` and `decodeKey(topic, bytes, keyType, wire)`. Passing more to them later (the `EventType` binding of a generic
event, headers) would have needed a parallel `default` method delegating to the old abstract one for all of 1.x.

## Decision

Change the three methods before 1.0 to take parameter objects, nested in `SerializationFormat` next to `DecodeContext`:

- `encode(EncodeContext(topic, publication, wire))`
- `encodeKey(EncodeKeyContext(topic, key, wire))`
- `decodeKey(DecodeKeyContext<K>(topic, bytes, keyType, wire))`

`SerializationFormats.encode(type, EncodeContext)` follows. Contexts are created by transports and read by formats,
so a minor release may add a component and keep the previous constructor (compatibility policy, records).

## Consequences

- Custom formats written against 0.x change three signatures once. The changelog entry is `Not automated`: a format
  is application-specific and rare, and the rewrite is mechanical but needs each parameter read from the context.
- `JsonFormat`, `AvroFormat`, the transports, the streams modules, the test formats and the docs use the new shape.
