---
id: TASK-495
title: Cache event read plans in EventMigrator
status: Done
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

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
1. `EventMigrator` keeps a `ConcurrentHashMap` of read contracts keyed by the event class or the concrete
   `EventType` binding (both have value equality). A contract holds the resolved type, its current version, the
   minimum-version check, the migration chain of the type (looked up once instead of by `ResolvableType.toString()`)
   and the versioned components whose major must match (name + current major), computed once with the existing
   `referencedRecords` walk and filter.
2. The components of each migration step's old type (the possible start structures of a chain) are computed once
   in the constructor, after the chains are built, so a migrating message does no graph walk either.
3. Per message only the produced versions are compared with the cached majors. When nothing has to be migrated the
   contract's shared direct plan is returned. `Plan.apply` on a direct plan binds the tree straight away.
4. `JsonFormat.JsonPayload.tree()` reads the bytes directly.
5. Benchmark with a throwaway harness (JSON and Avro on the Pub/Sub wire, current version and v1 → v2 migration of
   an event with nested records) before and after.
<!-- SECTION:PLAN:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 Decoding a message whose versions match the consumer does no record-graph walk, annotation lookup or version parsing
- [x] #2 Migration behaviour is unchanged: the existing versioning and migration tests pass
- [x] #3 A benchmark of decoding a JSON and an Avro event, with and without a migration, is recorded before and after in the implementation notes
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [x] #1 All acceptance criteria are tested
- [x] #2 The build is green
- [x] #3 Code is clean (refactored)
<!-- DOD:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
- `EventMigrator` resolves a `ReadContract` once per event class or concrete `EventType` binding
  (`ConcurrentHashMap`, both keys have value equality): the resolved type, current major, minimum-version check, the
  type's migration chain and the versioned components (type name + current major) whose produced major decides on
  component migration. The components of every step's old type, the possible start structures of a chain, are
  resolved in the constructor. Per message only the version headers are compared with these cached majors.
- When neither the event nor a component needs migrating, the contract's shared direct plan is returned. Applying a
  direct plan binds the tree straight to the type.
- The filter on components is unchanged (all nested records of a generic structure, otherwise those with a chain),
  so a generic component mismatch without a chain still fails when the plan is applied.
- `JsonFormat.JsonPayload.tree()` parses the payload bytes without building a `String`.
- Tests: `EventMigratorTest` (shared direct plan, direct apply, component mismatch after a cached direct plan) and
  `GenericEventMigrationTest` (shared plan per binding, separate bindings stay separate); existing versioning and
  codec tests in core, avro, pubsub, sns-sqs and test pass.
- Benchmark (throwaway harness, not committed; event with nested records and a `@Versioned` component, Pub/Sub wire,
  `FormatDecoding.decode`, 7 rounds of 300k ops after warm-up, median ns/op, Java 21 container):

  | Case                         | Before | After |
  |------------------------------|-------:|------:|
  | `plan` only, current version | 12 297 |    30 |
  | JSON decode, current version | 17 129 | 2 086 |
  | JSON decode, v1 → v2         | 46 436 | 24 918 |
  | Avro decode, current version | 16 307 | 1 161 |
  | Avro decode, v1 → v2         | 45 528 | 31 207 |

  The migration path still walks the payload tree per message (`migrateComponents`); only the planning is cached.
<!-- SECTION:NOTES:END -->
