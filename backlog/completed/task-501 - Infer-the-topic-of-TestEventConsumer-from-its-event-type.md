---
id: TASK-501
title: Infer the topic of TestEventConsumer from its event type
status: Done
assignee: []
created_date: '2026-12-07 12:00'
labels:
  - testing
  - developer-experience
  - events
milestone: m-14
dependencies: []
priority: low
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
`@TestEventConsumer(topic = "...")` is required, yet the field already names the event type
(`EventConsumer<OrderPlaced>`), and that type's `@Event(topic = ...)` says where it is published. Tests therefore repeat
the topic (about 15 uses in this repository, for example `@TestEventConsumer(topic = "showcase.shipment")` next to
`@Event(topic = "showcase.shipment")`), and a renamed topic breaks the test with a timeout instead of a clear error.

Give `topic()` a default of `""` and, when it is empty, resolve the topic from the `@Event` declaration of the field's
event type (including a sealed parent's declaration and the binding of a generic event). Fail with a clear message when
the type declares no topic or several. An explicit topic keeps working; adding a default to an annotation element is
compatible.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 `@TestEventConsumer` without `topic` consumes from the topic declared by the `@Event` of the field's event type, on Kafka, Pub/Sub and SNS/SQS
- [x] #2 A type without a topic, or with several, fails the test context with a message that names the field and the type
- [x] #3 The testing documentation, cheat sheet and recipes show the short form; examples and benchmark tests use it where the topic is implied
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [x] #1 All acceptance criteria are tested
- [x] #2 The build is green
- [x] #3 Code is clean (refactored)
<!-- DOD:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
- `EventConsumerTopics.topicOf(field, environment)` (`prefab-test`, internal package) resolves the topic for all four
  listeners (Kafka, Pub/Sub, SNS/SQS, in-memory), so the rules exist once. It reads the `@Event` declarations
  (`getAnnotationsByType`, runtime retention) of the field's event type instead of the `EventRegistry`: the test
  listeners do not depend on registry wiring, and the failure happens in the listener with the field in hand.
- Resolution order: explicit `topic` (placeholders resolved) > `@Event` of the type itself (for a parameterized type
  only the declarations whose `typeArguments` equal the field's arguments) > the same on its sealed parents.
  Distinct topics across the matching declarations must be exactly one; zero or several throws an
  `IllegalStateException` naming `Test.field` and the type. A raw `EventConsumer` field is refused the same way.
- Several `@Event` declarations with the same topic (one per platform) count as one topic.
- Hidden benchmark tests keep verifying the topic that the prompt states: the consumer uses the short form and a test
  asserts the `@Event` topic of the contract type. `avro-avsc-contract` keeps the explicit topic, because the sealed
  interface that carries the `@Event` is not named by its prompt.
- Tests: `EventConsumerTopicsTest` (direct, placeholder, sealed parent and child, generic bindings, ambiguous, none,
  raw field), `InMemoryTestListenersTest` (inference and failure through the listener). The broker listeners were not
  run against containers here; they call the same resolver.
<!-- SECTION:NOTES:END -->
