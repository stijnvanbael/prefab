---
id: m-7
title: "Custom event serialization formats"
---

## Description

Open Prefab's event wire format beyond the closed `@Event(serialization = JSON | AVRO)` choice, so applications can
publish and consume events in formats such as Protobuf and HL7 on every supported transport (Kafka, Pub/Sub, SNS/SQS,
the in-memory test bus and Prefab Streams) without hand-written serializers.

Scope:

- A serialization format contract (SPI) shared by the annotation processor and the runtime: schema generation, payload
  encoding, schema identity in transport metadata, versioning/migration, AsyncAPI documentation and test support.
- JSON and Avro re-implemented as the two built-in formats on that contract, without behaviour change.
- Protobuf and HL7 v2 as the first additional formats, each in its own optional module.
- Formats work for Prefab Streams keys and values and on the in-memory test bus.

Out of scope: REST content negotiation (see the "Custom frontends" milestone) and schema registries other than the
ones a format module needs.

TASK-423 moved to the "Prefab 1.0" milestone (m-11): Avro leaves `prefab-core` in 1.0.
