---
id: TASK-484
title: Let third-party transports identify themselves on the Wire
status: Done
assignee: []
created_date: '2026-12-07 10:00'
updated_date: '2026-12-07 11:00'
labels:
  - api
  - serialization
milestone: m-11
dependencies: []
priority: high
type: feature
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
`Wire.Transport` (`prefab-core`, `be.appify.prefab.core.format`) is an enum of the transports Prefab ships: Kafka,
Pub/Sub, SNS/SQS and the state stores of the in-process engine. A `SerializationFormat` receives the `Wire` on every
call, and `Wire` has only factories for those four transports. A third party that adds a transport (RabbitMQ, NATS,
Azure Service Bus, ...) cannot construct a `Wire` for it, and could only do so by changing Prefab. Fix this before
1.0, because after 1.0 the shape of `Wire` is a stable contract.

### Analysis

- The `core.format` package is new since 0.13.2 (it is not in the japicmp baseline), so changing `Wire.Transport`
  breaks no released contract: no upgrade recipe and no acknowledged japicmp break are needed.
- `StreamBackend` (`prefab-streams`) solved the same problem: it is a record identified by a normalised name, so a
  module names its own constant. `Wire.Transport` follows that shape.
- The four built-in constants stay on `Wire.Transport`: `JsonFormat` (core) and `AvroFormat` (`prefab-avro`, depends
  only on core) need to recognise Kafka, where the payload is framed differently (Kafka JSON mapper, Confluent framing).
  Moving the constants into the platform modules would make the formats depend on them.
- Formats compare transports with `equals`; a format treats a transport it does not know like one without
  transport-specific framing. That is already the behaviour of both built-in formats for every transport but Kafka.
- `Wire` gains `of(Transport)` and `of(Transport, Map)` so a third-party transport can create its wire once and pass
  the same instance on every call (identity semantics for per-wire codec caches are kept).
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 A third-party transport can create a `Wire` for a transport Prefab does not know, without changing Prefab
- [x] #2 Transports are identified by a case-insensitive name; the four built-in transports keep their constants
- [x] #3 `JsonFormat` and `AvroFormat` handle a custom transport like a transport without Kafka framing, proven by tests
- [x] #4 The extension point guide documents how a transport names itself and how a format treats unknown transports
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [x] #1 All acceptance criteria are tested
- [x] #2 The build is green
- [x] #3 Code is clean (refactored)
<!-- DOD:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
- `Wire.Transport` (`prefab-core`) is a record `Transport(String name)` with the name stripped and lower-cased, like
  `StreamBackend`. Constants: `KAFKA` (`kafka`), `PUB_SUB` (`pubsub`), `SNS_SQS` (`sns-sqs`), `STATE` (`state`).
  `toString()` is the name, so the error messages of `AvroFormat` now print `pubsub` instead of `PUB_SUB`.
- `Wire.of(Transport)` and `Wire.of(Transport, Map)` are public; `kafka(...)`, `pubSub()`, `snsSqs()` and `state()`
  stay as shortcuts. `Wire` keeps identity semantics (one instance per transport construction).
- `JsonFormat` and `AvroFormat` compare with `equals` through a private `onKafka(Wire)`; behaviour for the built-in
  transports is unchanged.
- Tests: `WireTest` (naming, equality, property copy, validation), `JsonFormatTest` (round trip on a custom transport,
  which uses the application mapper), `AvroFormatCustomTransportTest` (bare datum on a custom transport, keys rejected
  with the transport's name).
- Not a break of a released contract: `core.format` is not in 0.13.2, the japicmp baseline, so no upgrade recipe or
  acknowledged break. Changelog entry under New Features; ADR decision-025; extension point guide §8.10 "Transports on
  the wire".
- No app-developer guidance changes: the cheat sheet, recipes, benchmark and generated agent context do not mention
  `Wire`, which is used by format and transport authors only.
- The platform selection of `@Event(platform)` (enum `Event.Platform`) is still closed; recorded in TASK-180.
<!-- SECTION:NOTES:END -->
