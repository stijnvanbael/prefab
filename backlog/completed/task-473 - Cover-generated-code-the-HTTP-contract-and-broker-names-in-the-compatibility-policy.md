---
id: TASK-473
title: Cover generated code, the HTTP contract and broker names in the compatibility policy
status: Done
assignee: []
created_date: '2026-12-05 16:30'
labels:
  - api
  - release
  - documentation
milestone: m-11
dependencies:
  - TASK-472
priority: high
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Found in the second pre-1.0 compatibility scan of 2026-12-05 (decision-020).

The versioning policy in `CHANGELOG.md` says only a major release may change "generated artefacts", but
`backlog/docs/compatibility.md` (TASK-461) never says which parts of generated code are stable. Applications rely on
three contracts the policy does not mention:

- **Generated code that application code calls**: class names (`{Aggregate}Service`, `Create{Aggregate}Request`,
  `{Aggregate}Response`, `{Aggregate}Repository`, the test client, object mothers, `{Type}ResponseAssert`, ...) and
  their public methods (`generated-artefacts.md` §6.2 to §6.10). Which of these may a minor release rename, and which
  may it only add to?
- **The HTTP contract of generated controllers**: paths, HTTP methods, status codes and the JSON shapes, such as the page
  format `{content, page}`, `Binary` as `{name, contentType, size}` and problem details. TASK-463 already treated the
  JSON of `Binary` as a contract.
- **Broker resource names**: Kafka consumer groups, Pub/Sub subscriptions, SQS queues and dead-letter topics, whose
  rule TASK-472 settles. A renamed handler class changes them, as a renamed event class changes the event identity.

Also complete the platform baseline table: it names Jackson and Spring Data, but not the other libraries whose types
appear in API signatures: Apache Avro (`AvroFormat`), Spring Security (`HttpSecurityCustomizer`), JUnit Jupiter
(`PublishedEventsExtension`, `TopologyTestExtension`), AssertJ (`EventConsumerAssert`) and Kafka Streams
(`KafkaStreamBreakoutAdapter`). The general sentence below the table covers them, but readers look at the table.

Where a promise can be checked cheaply (for example an existing generated-source snapshot under
`annotation-processor/src/test/resources/**/expected`), name the check in "What the build checks"; otherwise say it is
reviewed by hand.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 `compatibility.md` states which names and signatures of generated code are stable in 1.x and what a minor release may add
- [x] #2 `compatibility.md` states the HTTP contract of generated controllers (paths, methods, status codes, JSON shapes)
- [x] #3 `compatibility.md` lists the broker resource names and the rule that derives them
- [x] #4 The platform baseline table lists every third-party library whose types appear in an API signature
- [x] #5 "What the build checks" names a check or says "reviewed by hand" for each new contract
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [x] #1 All acceptance criteria are tested
- [x] #2 The build is green
- [x] #3 Code is clean (refactored)
<!-- DOD:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
- `compatibility.md` gained three sections: "Generated code" (stable class names and public methods, what a minor release may
  add), "HTTP contract" (paths, methods, status codes, JSON of requests, pages, `Binary` and errors) and "Broker resource
  names" (inside "Wire and storage contracts"). The platform baseline table now lists Avro, Spring Security, JUnit Jupiter,
  AssertJ and Kafka Streams.
- Finding: the JSON of a `PrefabPage` also carries the properties Jackson derives from the Spring Data `Page` interface
  (`first`, `pageable`, `sort`, ...). Only `content` and `page` are promised. `PrefabPageJsonTest` pins them.
- Checks named in "What the build checks": the `expected` source snapshots (generated names, controller paths, broker
  names), `PrefabProblemHttpIntegrationTest`, `BinaryJsonTest`, `PrefabPageJsonTest`. Reviewed by hand and listed as such:
  generic-event, Streams and dead-letter resource names, and the meaning of values.
- TASK-472 is not done yet: Pub/Sub subscriptions and SQS queues still lack the application name. The broker names table
  lists the inputs and carries a "Status before 1.0" note. TASK-472 must update the Pub/Sub and SQS rows and delete the
  note when it ships.
- Internal documentation and one test only: no change to public behaviour, so no cheat sheet, recipe, benchmark or
  changelog entry.
<!-- SECTION:NOTES:END -->
