---
id: TASK-501
title: Infer the topic of TestEventConsumer from its event type
status: To Do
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
- [ ] #1 `@TestEventConsumer` without `topic` consumes from the topic declared by the `@Event` of the field's event type, on Kafka, Pub/Sub and SNS/SQS
- [ ] #2 A type without a topic, or with several, fails the test context with a message that names the field and the type
- [ ] #3 The testing documentation, cheat sheet and recipes show the short form; examples and benchmark tests use it where the topic is implied
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
