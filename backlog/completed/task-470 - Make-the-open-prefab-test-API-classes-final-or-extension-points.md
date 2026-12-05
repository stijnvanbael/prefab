---
id: TASK-470
title: Make the open prefab-test API classes final or extension points
status: Done
assignee: []
created_date: '2026-12-05T14:32:45Z'
labels:
  - api
milestone: m-11
dependencies:
  - TASK-465
priority: medium
ordinal: 215000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Found while implementing TASK-465: the new architecture rule `ApiBoundaryTest.concreteApiClassesAreFinal` (a concrete API class is final unless it is an exception) also finds four classes in `prefab-test`:

- `be.appify.prefab.test.EventConsumer` (released in 0.13.2)
- `be.appify.prefab.test.domain.CapturingDomainEventPublisher` (released in 0.13.2)
- `be.appify.prefab.test.domain.PublishedEventsExtension` (released in 0.13.2)
- `be.appify.prefab.test.inmemory.messaging.InMemoryEventBus` (new since 0.13.2)

Nothing in the repository subclasses them. Because three of them are released, making them final is a binary-incompatible change (japicmp `CLASS_NOW_FINAL`) and needs a changelog entry, so it was kept out of TASK-465. They are listed in `OPEN_CLASSES_PENDING` of `ApiBoundaryTest`; that list fails when an entry is no longer open.

For each class decide: final (breaking for the three released ones; acknowledge it with a japicmp `<exclude>` in `test/pom.xml` and a changelog entry with `Not automated: <reason>`), or a documented extension point (then it needs a design that fits the `@Implementable` rule, which only applies to interfaces and abstract classes). Do it before 1.0, when it is cheap.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 Each of the four classes is final or a documented extension point
- [x] #2 `OPEN_CLASSES_PENDING` in `ApiBoundaryTest` is empty and removed
- [x] #3 Every binary-incompatible change has a changelog entry with `Not automated` and a japicmp exclude, and `upgrading.md` lists it
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
Decision: all four classes are `final`. Nothing subclasses them, they were never designed as extension points, and
tests can compose them. Added japicmp excludes for `EventConsumer` and `PublishedEventsExtension` (`CapturingDomainEventPublisher`
was already excluded; `InMemoryEventBus` is not in the baseline). Changelog entry with `Not automated`, row in `upgrading.md`,
and `OPEN_CLASSES_PENDING` removed so `concreteApiClassesAreFinal` now asserts no open classes. `ApiBoundaryTest` passes.
<!-- SECTION:NOTES:END -->
