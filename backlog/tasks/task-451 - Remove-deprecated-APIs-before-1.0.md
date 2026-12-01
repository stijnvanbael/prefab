---
id: TASK-451
title: Remove deprecated APIs before 1.0
status: To Do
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
- [ ] #1 No `@Deprecated` member remains in published artifacts, or each remaining one has a recorded reason in this task
- [ ] #2 Processor paths that only served removed members are deleted, with their tests
- [ ] #3 Examples, recipes, cheat sheet, annotation reference and benchmark tasks use no removed API
- [ ] #4 `CHANGELOG.md` lists each removal with its replacement
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
