---
id: decision-025
title: Open transport identity on the wire
date: '2026-12-07'
status: accepted
related_tasks:
  - TASK-484
---

## Context

A `SerializationFormat` receives a `Wire` on every call (decision-015, decision-024), so it can frame a payload for
the transport it travels on: Avro uses the Confluent framing with a schema registry on Kafka and a bare datum
elsewhere; JSON uses a Kafka-compatible mapper on Kafka. `Wire.Transport` was an enum of the four transports Prefab
ships, and `Wire` only had factories for them. A third party that adds a transport (RabbitMQ, NATS, ...) could not
create a `Wire` for it without changing Prefab, and after 1.0 the shape of `Wire` is a stable contract.

## Decision

`Wire.Transport` becomes a record identified by a case-insensitive name, like `StreamBackend` in Prefab Streams:

- `Wire.Transport.named(name)` identifies any transport; `KAFKA`, `PUB_SUB`, `SNS_SQS` and `STATE` stay as constants.
- `Wire.of(transport)` and `Wire.of(transport, clientProperties)` create a wire for any transport. A transport creates
  it once and passes the same instance on every call, as before, so formats can cache per wire.
- Formats compare transports with `equals` and treat a transport they do not know like one without
  transport-specific framing.

The built-in constants stay in `prefab-core` instead of moving to the platform modules, as `KafkaStreamBackend.KAFKA`
did: `JsonFormat` (core) and `AvroFormat` (`prefab-avro`, which depends only on core) must recognise Kafka.

Rejected: a `Wire` interface per transport with typed client properties. A format can only specialise for transports
it knows anyway, and a sub-type per transport would turn every Prefab transport into API without giving a format more
than a name and a property map.

## Consequences

- A third-party transport needs no change to Prefab to use the formats; `JsonFormat` and `AvroFormat` work on it.
- `core.format` is new since 0.13.2, so this is not a breaking change of a released contract.
- Choosing the platform of an event (`@Event(platform)`, the enum `Event.Platform`) is still closed; opening it is part
  of the messaging provider SPI (TASK-180) and can be added after 1.0 as a new attribute.
