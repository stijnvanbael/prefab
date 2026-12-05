---
id: TASK-451
title: Remove deprecated APIs before 1.0
status: Done
assignee: []
created_date: '2026-12-01 12:00'
labels:
  - cleanup
  - breaking-change
  - api-boundary
milestone: m-11
dependencies: []
priority: high
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Found in the pre-1.0 API boundary scan (decision-020, rule 6). The versioning policy keeps any deprecated contract for
the whole major version, so whatever is still deprecated at 1.0 must be supported throughout 1.x.

Deprecated contracts on `main` (19 `@Deprecated` annotations plus one deprecated generated form):

- Static global event publishing, deprecated since 0.12.2: `core.domain.DomainEventPublisher` (static `instance`),
  `PublishesEvents`, `DomainEventDispatcher`, `core.spring.SpringDomainEventPublisher` and
  `test.domain.CapturingDomainEventPublisher`.
- `core.domain.Key` members, `forRemoval` since 0.11.0.
- `test.persistence.PostgresTestEnvironmentPostProcessor`, `forRemoval` since 0.9.0.
- Four `EventRegistry.register` overloads taking the old serialization enum (`forRemoval`).
- `@Event.serialization` and its enum, replaced by `@Event.format`.
- Three Avro hooks on `PrefabPlugin`, replaced by `SerializationFormatPlugin#customType`.
- `postgres.spring.data.jdbc.PrefabPersistentEntity` (`forRemoval`).
- The legacy `void` form of `@Update` methods, which the processor already warns about; only the aggregate-returning
  form should remain.

Remove them, or record per item why it must survive into 1.x.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 No `@Deprecated` member remains in published artifacts, or each remaining one has a recorded reason in this task
- [x] #2 Processor paths that only served removed members are deleted, with their tests
- [x] #3 Examples, recipes, cheat sheet, annotation reference and benchmark tasks use no removed API
- [x] #4 `CHANGELOG.md` lists each removal with its replacement
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [x] #1 All acceptance criteria are tested
- [x] #2 The build is green
- [x] #3 Code is clean (refactored)
<!-- DOD:END -->

## Implementation Notes

- Initial review confirms TASK-451 spans deprecated public APIs in `core`, `test`, `postgres` and `annotation-processor`,
  plus the generated `void`-returning `@Update` compatibility path.
- The task also requires migrating in-repository callers and updating the API reference, agent cheat sheet, affected
  recipes/benchmark task, and changelog with replacements.
- Removed the legacy event serialization enum, registry overloads, Avro extension hooks, key helpers, PostgreSQL
  environment postprocessor, and mutable update generation; migrated callers and guides.
- `PrefabPersistentEntity.getIdColumn()` must remain deprecated: Spring Data Relational 4.2 declares it as an abstract
  method on the implemented `RelationalPersistentEntity` interface. Remove the override only when that upstream
  contract allows it; callers should use `AggregatePath.getTableInfo().getIdColumnInfos()` instead.
- The bound `EventPublisher` still uses `DomainEventPublisher` and `DomainEventDispatcher` as internal infrastructure
  bridges. They are marked `@PrefabInternal`, and their former direct publication entry points have been removed.
  The public capture handle now uses composition through `PublishedEventsExtension` rather than exposing the
  internal bridge as a superclass. The public in-memory event bus likewise uses an auto-configured dispatcher adapter.
- Focused event publisher, generic binding, custom Avro mapping, update validation, in-memory messaging and runtime
  and plugin API boundary tests passed. The showcase compiles and its invoice payment unit test confirms the async
  update publishes an event and returns the unchanged invoice.
- Guidance bundle, recipe documentation, benchmark workspace and OpenRewrite migration tests passed. The
  event-format benchmark's standalone assertion rejects the unmodified starter and accepts the reference solution.
- Container-dependent showcase and benchmark integration tests were skipped under the local container policy. The IDE
  project build also failed because its `security` module could not resolve the existing `core.api` package; the
  focused Maven reactor compiled that module successfully.
- The annotation processor's binary compatibility check passed with the three intentionally removed Avro plugin hooks
  acknowledged in its compatibility configuration.
- After rebasing onto TASK-456's runtime compatibility gate, the intentional removals are acknowledged in the core
  and test module filters. The capture publisher's superclass change requires a type-level exclusion until the
  release containing this change becomes the compatibility baseline.
- CI found that the REST extraction tests still supplied a void asynchronous aggregate update. The shared fixture now
  returns the unchanged aggregate, and all 138 REST module tests pass locally, including the three CI failures.
- The frozen `benchmark/apps/shop` base had a void aggregate update and could not compile with the new contract. As the
  benchmark guide forbids editing a base in place, it is now the new base `benchmark/apps/shop-2` (moved with `git mv`)
  whose `Invoice.pay()` returns the invoice, and the seven brownfield tasks point at it. Their recorded baselines on
  `shop` are not comparable and need re-recording with a model run, which cannot be done in CI.
- Remaining `@Deprecated`: `PrefabPersistentEntity.getIdColumn()` (upstream contract, see above) and a fixture in the
  `brownfield-rename-contract` benchmark reference that deprecates a field on purpose.
