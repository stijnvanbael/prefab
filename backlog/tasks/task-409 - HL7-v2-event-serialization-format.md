---
id: TASK-409
title: HL7 v2 event serialization format
status: To Do
assignee: []
created_date: '2026-11-29 12:00'
updated_date: '2026-11-29 12:00'
labels:
  - events
  - feature
  - new-module
milestone: m-7
dependencies:
  - TASK-408
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Healthcare integrations exchange HL7 v2 messages (pipe-delimited segments such as `MSH`, `PID`, `OBX`) over brokers.
Provide an optional `prefab-hl7` format module so an `@Event` can be published and consumed as an HL7 v2 message on
every supported transport.

Decide in the analysis how events map to messages: an HL7-first approach (generate event records from a message
structure or conformance profile, like AVSC-first) and/or a mapping from event records to segments and fields. Evaluate
existing libraries (for example HAPI HL7v2) for parsing, encoding and validation, and their licence and size.
HL7 FHIR resources (JSON/XML) are a different model; record whether they need a separate follow-up task.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 An `@Event` can be published and consumed as an HL7 v2 message on Kafka, Pub/Sub, SNS/SQS and the in-memory bus
- [ ] #2 The message type, trigger event and version are explicit in the event metadata; unsupported field types fail at compile time with a clear error
- [ ] #3 Encoding character set, escaping and segment/field cardinality are covered by tests with real sample messages, including a malformed one that is rejected without being silently dropped
- [ ] #4 AsyncAPI documents the HL7 message type for the event
- [ ] #5 Annotation reference, feature guide, cheat sheet entry, recipe and a benchmark task are added; FHIR is either covered or tracked in a follow-up task
<!-- AC:END -->
