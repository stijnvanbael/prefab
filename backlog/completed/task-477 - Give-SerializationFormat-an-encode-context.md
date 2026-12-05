---
id: TASK-477
title: Give SerializationFormat an encode context
status: Done
assignee: []
created_date: '2026-12-05 16:30'
labels:
  - api
  - serialization
milestone: m-11
dependencies: []
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Found in the second pre-1.0 compatibility scan of 2026-12-05 (decision-020).

`be.appify.prefab.core.format.SerializationFormat` is `@Implementable`, so after 1.0 a minor release can only add
`default` methods to it. Its decode side takes a parameter object, `read(DecodeContext)`, so new information (headers,
the event binding, ...) can be added as a record component. Its encode side does not:
`encode(String topic, Object publication, Wire wire)`, `encodeKey(String, Object, Wire)` and
`decodeKey(String, byte[], Class, Wire)` take positional arguments. Passing more to `encode` later (for example the
`EventType` binding of a generic event, which `DecodeContext.target` already carries, or existing headers) would need a
parallel `default` method that delegates to the old abstract one for all of 1.x.

Decide before 1.0 whether to introduce `EncodeContext` (and key contexts) now. It breaks custom formats written against
0.x once, so it needs a changelog entry with a `prefab-rewrite` recipe or `Not automated`. If the owner keeps the
current shape, close this task with that decision recorded.
<!-- SECTION:DESCRIPTION:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
Decision recorded in decision-024: introduce parameter objects now. `EncodeContext(topic, publication, wire)`,
`EncodeKeyContext(topic, key, wire)` and `DecodeKeyContext<K>(topic, bytes, keyType, wire)` are nested in
`SerializationFormat`; `SerializationFormats.encode(type, context)` follows. Updated `JsonFormat`, `AvroFormat`, the
Kafka, Pub/Sub, SNS/SQS and stream state call sites, the test formats, `extension-points.md`, `upgrading.md`
and the changelog (`Not automated`, with the reason). No cheat sheet, recipe or benchmark entry names these methods
(checked by search), so none changes. Verified: `JsonFormatTest`, the Avro, Kafka, Pub/Sub, SNS/SQS, streams-engine,
streams-kafka and `prefab-test` format tests pass; Docker-based tests were not run.
<!-- SECTION:NOTES:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 The owner decided whether the encode and key methods take parameter objects in 1.0, and the decision is recorded
- [x] #2 If changed: `JsonFormat`, `AvroFormat`, the streams formats and the docs use the new signatures, and the changelog entry names a recipe or `Not automated`
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [x] #1 All acceptance criteria are tested
- [x] #2 The build is green
- [x] #3 Code is clean (refactored)
<!-- DOD:END -->
