---
id: TASK-495
title: Cache event read plans in EventMigrator
status: To Do
assignee: []
created_date: '2026-12-07 12:00'
labels:
  - performance
  - events
milestone: m-14
dependencies: []
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
`FormatDecoding.decode` calls `EventMigrator.plan(...)` for every consumed message. Even when the producer and consumer
are on the same major version and no migration is registered (the usual case), `plan` does all of this per message:

- `EventVersions.current` / `minSupported` / `declarationFor` walk the supertypes and their annotations and parse
  version strings;
- `requiresComponentMigration` calls `referencedRecords`, which walks the event's whole record graph with
  `ResolvableType` and `getRecordComponents()`, allocating a new `HashSet` per branch.

Cache what depends only on the event type (declared version and minimum, referenced record types and their current
versions) per type or binding, and return a shared no-op plan straight away when there are no migration chains at all
or the produced versions equal the current ones. Only the comparison with the message's version headers should remain
per message. While there, `JsonFormat.JsonPayload.tree()` decodes the payload into a `String` before parsing; read the
bytes directly.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Decoding a message whose versions match the consumer does no record-graph walk, annotation lookup or version parsing
- [ ] #2 Migration behaviour is unchanged: the existing versioning and migration tests pass
- [ ] #3 A benchmark of decoding a JSON and an Avro event, with and without a migration, is recorded before and after in the implementation notes
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
