---
id: TASK-462
title: Narrow the Prefab Streams API tier to what applications use
status: Done
assignee: []
created_date: '2026-12-05 12:00'
labels:
  - streams
  - api
milestone: m-11
dependencies: []
priority: high
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Found in the pre-1.0 API audit of 2026-12-05 (decision-020).

`be.appify.prefab.streams` is marked `@PrefabApi` per package, which also makes backend plumbing API:

- `StreamKeyEncoding` (used only by `streams-engine`, `streams-kafka`, `streams-pubsub`, `streams-sns-sqs`;
  `encode`/`decode` return `null`), `TopologyElement`, `AggregationProcessor` (a public non-final class),
  `GlobalStoreDeclaration` and `GlobalStoreSource` (used only inside `streams`).
- `PrefabStream.unwrap()` and `PrefabStream.knownValueType()`, hooks for backend implementations on the interface
  applications call; `knownValueType()` returns `null` by default (decision-020 rule 5).

Once 1.0 ships each of these can only change in 2.0. Mark the backend-facing types and members `@PrefabInternal` (or
move them to an internal package), make `knownValueType()` return `Optional` or remove it from the API interface,
update the `japicmp` include and exclude lists of `prefab-streams`, and check that `RuntimeApiCompatibilityTest` and
the docs still agree.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 No backend-only type or member of `prefab-streams` is in the API tier
- [x] #2 No API method of `prefab-streams` returns `null`
- [x] #3 `RuntimeApiCompatibilityTest` and the japicmp configuration of `prefab-streams` match the new tiers
- [x] #4 Feature guide and cheat sheet mention no type that left the API tier
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [x] #1 All acceptance criteria are tested
- [x] #2 The build is green
- [x] #3 Code is clean (refactored)
<!-- DOD:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
- `StreamKeyEncoding` and `AggregationProcessor` (now `final`) are `@PrefabInternal` types. `PrefabStream.unwrap()`,
  `knownEventType()` and `knownValueType()` are `@PrefabInternal` members, so the API tier of `prefab-streams` no longer
  contains backend hooks. `knownValueType()` returns `Optional<Class<V>>`; implementations in `streams-engine`,
  `streams-kafka` and the Kafka test decorator are updated.
- `streams/pom.xml` excludes the internal types and members from japicmp (one entry each, naming the changelog entry);
  `RuntimeApiCompatibilityTest` and `ApiBoundaryTest` pass.
- Deliberately kept in the API tier, against the task text: `GlobalStoreSource` and `GlobalStoreDeclaration` are the
  return types of `PrefabStreams.globalStoreFrom(...)`, so applications call their methods in the fluent chain
  (`globalStoreFrom(X.class).updatedBy(...).as(...)`); `TopologyElement` is a backend-neutral supertype of the API types
  `StreamDefinition` and `GlobalStore`. `ApiBoundaryTest` forbids an internal supertype of an API type, and removing it
  makes japicmp fail on the old `StreamDefinition` hierarchy.
- `feature-guides.md` no longer names `StreamKeyEncoding`. The cheat sheet and recipes never mentioned the moved types.
  Changelog entry is `Not automated` (only custom backends implement the hooks).
<!-- SECTION:NOTES:END -->
