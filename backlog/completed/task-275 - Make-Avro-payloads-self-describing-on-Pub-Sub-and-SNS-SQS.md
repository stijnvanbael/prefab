---
id: TASK-275
title: Make Avro payloads self-describing on Pub/Sub and SNS/SQS
status: Done
assignee: []
created_date: '2026-09-07 06:34'
updated_date: '2026-12-16 12:00'
labels:
  - bug
  - events
  - avro
  - pubsub
  - sns-sqs
  - coverage-gap
milestone: m-7
dependencies:
  - TASK-274
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
`PubSubDeserializer.deserializeAvro` and `SqsDeserializer.deserializeAvro` construct `new GenericDatumReader<GenericRecord>()` with no schema and then call `read(null, decoder)`. The matching serializers write bare Avro binary with no writer schema and no schema id (`PubSubSerializer`, and `SnsSerializer`, which base64-encodes the payload). Binary Avro cannot be decoded without the writer schema, so this path cannot work for real payloads and it blocks Avro schema evolution on those transports (TASK-274).

Make the payload self-describing - either the Confluent wire format (magic byte plus registry schema id, reusing the registry client already present on the Kafka path) or Avro single-object encoding (`C3 01` plus CRC-64-AVRO fingerprint) resolved against a fingerprint-to-schema map built from the generated `*SchemaFactory` beans - and decode against a reader schema so the same resolution behaviour as Kafka applies.

Decision-015 sets the rule: the payload is self-describing or its schema identity travels in format metadata,
transports stamp `prefab-content-type`, and SNS base64-encodes because the Avro format is `binary()`. Implement the
encoding in the Avro format, not in the transports. If TASK-408 has not landed yet, keep it easy to move there.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 Avro events published to Pub/Sub and to SNS/SQS carry enough schema identity for a consumer to recover the writer schema.
- [x] #2 Consumers on both transports decode Avro payloads using the recovered writer schema together with the generated reader schema, so field defaults, aliases and type promotion behave as they do on Kafka.
- [x] #3 The chosen encoding is documented in backlog/docs/, including any required configuration and the migration path for deployments already publishing the current format.
- [x] #4 Integration tests cover round-trip publish and consume of an Avro event over Pub/Sub and over SNS/SQS, including a message written against an older schema version.
<!-- AC:END -->

## Implementation Notes

- Chose Avro single-object encoding (`C3 01`, CRC-64-AVRO fingerprint, binary datum) over the Confluent wire format: Pub/Sub and SNS/SQS have no schema registry and the fingerprint is computed from the schemas the generated `*SchemaFactory` beans already provide. Implemented in `AvroFormat` (decision-015 notes, TASK-275), so transports only pass the format metadata `prefab-avro-encoding: single-object` through.
- Fingerprint to writer schema: every registered reader schema is known; `AvroFormat.registerWriterSchema` adds older versions (an `AvroFormatCustomizer` bean registers them at startup). An unknown fingerprint fails with the fingerprint and the method in the message.
- Decoding reads the datum with its writer schema into a `GenericRecord` and reuses the Kafka path (type resolution by schema name and previous names, reader-schema resolution, `decodeTree` for migrations).
- Migration: messages without the attribute and marker are bare datums and are still read against the reader schema; upgrade consumers before publishers. A payload is also recognised by marker plus known fingerprint when a transport drops the attribute. State stores (`Wire.STATE`) stay bare.
- Tests: `AvroFormatSingleObjectTest` (round trip, older writer schema with default, type promotion and alias, unknown fingerprint, legacy bare datum, state stays bare); the Avro slice of the showcase now runs on `showcase-pubsub` (Pub/Sub emulator) and `showcase-sns-sqs` (LocalStack), and `OlderPaymentVersionPubSubIntegrationTest` / `OlderPaymentVersionSnsSqsIntegrationTest` publish a refund written with an older schema. The Kafka-only schema registry tests moved to `avro-kafka-test` (`showcase.avro.kafka.skip`). The `AVRO` gap of both variants and the coverage matrix are removed.
- Docs: feature guide section "Avro on Pub/Sub and SNS/SQS" (encoding, configuration, migration path), annotation reference, extension points, compatibility, upgrading, changelog (breaking change, `Not automated`), cheat sheet row and recipe line.
- Benchmark: no task added. The encoding is transparent for the current schema, so there is no agent step to measure; the only app-developer action (register an older writer schema) is in the cheat sheet and the publishing recipe.
