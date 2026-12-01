---
id: TASK-455
title: Share subscription and decoding infrastructure between Pub/Sub and SNS/SQS
status: To Do
assignee: []
created_date: '2026-12-01 12:00'
labels:
  - refactoring
  - pubsub
  - sns-sqs
dependencies:
  - TASK-447
priority: low
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Found in the pre-1.0 API boundary scan (decision-020). Not a 1.0 target once these types are internal (TASK-454).

The Pub/Sub and SNS/SQS runtimes evolved in parallel: `SubscriptionRequest` and `SqsSubscriptionRequest` share most of
their builder surface (`consumer`, `eventType`, `executor`, `messageConsumer`, `retryTemplate`, `topic`, `with...`)
and are about 50% textually similar; `PubSubDeserializer` and `SqsDeserializer` about 55%. `PubSubUtil` (423 lines),
`SqsUtil` (627) and `EventRegistry` (791) combine several responsibilities each.

Extract the shared subscription request, retry and decoding logic, and split the large classes by responsibility, after
TASK-447 has moved the runtimes into their modules.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Pub/Sub and SNS/SQS subscription requests and deserializers share one implementation of their common behaviour
- [ ] #2 `PubSubUtil`, `SqsUtil` and `EventRegistry` are split by responsibility with no behaviour change
- [ ] #3 Existing messaging tests pass unchanged
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
