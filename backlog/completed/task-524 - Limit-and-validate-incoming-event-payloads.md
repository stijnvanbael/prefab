---
id: TASK-524
title: Limit and validate incoming event payloads
status: Done
assignee: []
created_date: '2026-12-09 12:00'
updated_date: '2026-12-12 12:00'
labels:
  - security
  - messaging
milestone: m-15
dependencies: []
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Event consumers on Kafka, Pub/Sub and SNS/SQS trust their payloads. A compromised producer, or a topic that is
writable by more parties than intended, can send oversized or malicious messages. Verify and enforce:
- a maximum payload size before decoding, configurable per platform;
- JSON decoding never enables polymorphic default typing and only instantiates the declared event types (check the
  polymorphic discriminator);
- Avro decoding uses the registered reader schema;
- rejected messages go to the dead-letter topic without logging their payload (they can contain personal data).
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 Consumers reject payloads above a configurable size before decoding, on all platforms
- [x] #2 Tests show that a payload naming an undeclared type or gadget class is rejected and never instantiated
- [x] #3 Rejections are dead-lettered and logged without payload content
- [x] #4 Configuration reference and the messaging feature guide are updated
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
- **Analysis.** JSON event mappers (`JsonFormat`, Kafka's `KafkaMappers.READER`, the application mapper on Pub/Sub and
  SNS/SQS) never call `activateDefaultTyping`; polymorphism is `@JsonTypeInfo(use = NAME)` over the sealed hierarchy that
  `EventRegistry` allowlists, so no change was needed, but nothing pinned it: `HostilePayloadTransportTest` (`prefab-test`,
  runs on `DynamicDeserializer`, `PubSubDeserializer` and `SqsDeserializer`) now does, for an undeclared type name, a class
  name as discriminator, a class name that is no subtype under `Id.CLASS`, and a class name inside an `Object` field (which
  must stay data). A `Gadget` whose constructor and setter count instantiations stays at zero. Avro already resolves the
  writer schema to the reader schema registered for the event type and ignores unregistered schemas
  (`AvroFormat`, `UnknownEventTypeException`).
- **Size limit.** `PayloadLimit` (core, `be.appify.prefab.core.messaging`) checks the raw payload before decoding and throws
  `PayloadTooLargeException` (sizes only). Properties `prefab.kafka|pubsub|sns-sqs.max-payload-size`; defaults equal each
  platform's maximum (1MB Kafka broker default, 10MB Pub/Sub, 1MB SQS), so they are not a compatibility break; a Kafka
  application with brokers above 1MB must raise it (changelog). Text is measured in UTF-8 bytes (an exact count only when
  `length * 3` could exceed the limit). SQS measures the body including the SNS envelope, so the check also guards
  `parseNotification`, which runs before decoding. The existing constructors of the three deserializers keep the defaults; new
  ones take a `PayloadLimit`, and on Pub/Sub and SQS the `Environment` (the `@Autowired` one).
- **Dead letters without retries.** Kafka: the exception is in `DEFAULT_NOT_RETRYABLE` and surfaces through
  `ErrorHandlingDeserializer` as a `DeserializationException`, which `DefaultErrorHandler` already treats as non-retryable,
  so the record goes to the DLT at once. Pub/Sub and SQS cannot dead-letter from the client (the broker policy does it after
  its attempts), so `PubSubUtil` and `SqsUtil` check the size first, before the retry template, and nack / leave the
  message instead of retrying something that cannot get smaller. `rawConsumer` subscriptions on Pub/Sub skip the check (they
  receive the message undecoded and own its handling).
- **No payload in logs.** New `FailureSummary` reports exception types only (the message of a Jackson exception can quote the
  value). Replaced: the Kafka DLT log (key and value), `DynamicDeserializer`'s failure log, and on Pub/Sub and SQS the
  truncated payload, the full message object (its `toString` holds the data) and the exception messages. Tests assert that an
  email address in the payload and in an exception message never reaches the log. Spring Kafka's own `DefaultErrorHandler`
  logging of the exception is untouched.
- **Test bus.** `InMemoryMessagingAutoConfiguration` reads the three properties, so `@IntegrationTest` sees the production
  behaviour (the benchmark task relies on it). The in-memory SNS codec parses the envelope at publish time, so a limit
  below the envelope size fails at dispatch in tests instead of at consumption; envelopes are a few hundred bytes.
- **Not done.** No local DLT truncation: Kafka's DLT copy keeps the full payload, which the producer's `max.request.size`
  can refuse (logged, as before). No Avro-specific size handling beyond the shared check.
- **Tests:** `PayloadLimitTest`, `FailureSummaryTest` (core); `KafkaConfigurationTest`, `DynamicDeserializerTest`,
  `GenericJsonEventTest` (kafka); `PubSubUtilConsumeTest`; `SqsUtilTest`; `HostilePayloadTransportTest`,
  `InMemoryPubSubSnsMessagingTest` (test). Benchmark task `events-limit-payload-size` (validated with
  `benchmark/run.sh validate`).
- **Agent material:** cheat sheet row, a rule in the `event-handling-create` recipe, feature guide section "Untrusted
  payloads", configuration reference "Event payload limits", troubleshooting entry, changelog (New Features, not a
  breaking change: no recipe needed).
<!-- SECTION:NOTES:END -->
