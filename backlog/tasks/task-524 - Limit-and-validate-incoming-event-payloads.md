---
id: TASK-524
title: Limit and validate incoming event payloads
status: To Do
assignee: []
created_date: '2026-12-09 12:00'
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
- [ ] #1 Consumers reject payloads above a configurable size before decoding, on all platforms
- [ ] #2 Tests show that a payload naming an undeclared type or gadget class is rejected and never instantiated
- [ ] #3 Rejections are dead-lettered and logged without payload content
- [ ] #4 Configuration reference and the messaging feature guide are updated
<!-- AC:END -->
