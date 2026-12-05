---
id: TASK-472
title: Name Pub/Sub subscriptions and SQS queues after the application
status: To Do
assignee: []
created_date: '2026-12-05 16:30'
labels:
  - messaging
  - pubsub
  - sns-sqs
  - api
milestone: m-11
dependencies: []
priority: high
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Found in the second pre-1.0 compatibility scan of 2026-12-05 (decision-020).

Generated consumers name their broker resources differently per platform:

| Platform | Name | Source |
|----------|------|--------|
| Kafka consumer group | `${spring.application.name}.{handler}-on-{event}` | `KafkaConsumerWriter.kafkaListener` |
| Pub/Sub subscription | `{handler}-on-{event}-{topic}` | `PubSubSubscriberWriter` |
| SQS queue | `{handler}-on-{event}` (generic events: `EventSubscriptionNames.name`, a hash of the handler's fully qualified name) | `SqsSubscriberWriter` |

The dead-letter topic and queue default to `{spring.application.name}.dlt` on every platform, but Pub/Sub subscriptions
and SQS queues do not contain the application name. Two services in the same GCP project or AWS account that both have,
for example, an `OrderProjection` handling `OrderCreated` therefore share one subscription or queue: they become
competing consumers and each sees only part of the messages.

These names are a storage contract: renaming a subscription or queue after 1.0 strands the unacknowledged messages of the
old one, so it is a breaking change (see the 0.11.9 migration note in `configuration.md`, "Subscription names"). Decide
the naming rule before 1.0, the same on all three platforms where the broker allows it (application name, handler,
event, and the topic where a subscription is bound to one topic), and keep generic events deterministic.

Ship it in the last breaking 0.x release with a changelog entry under **Breaking Changes** that explains how to drain or
migrate the old subscriptions and queues (`Not automated: broker resources`), and list it in `upgrading.md`.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Pub/Sub subscription and SQS queue names contain the application name, so two applications with the same handler and event no longer share one
- [ ] #2 The naming rule is the same on Kafka, Pub/Sub and SNS/SQS where the broker allows it, and is documented in `configuration.md`
- [ ] #3 A test per platform asserts the generated name, including a generic event and a topic placeholder
- [ ] #4 The changelog entry is under Breaking Changes with `Not automated` and migration steps, and `upgrading.md` lists it
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
