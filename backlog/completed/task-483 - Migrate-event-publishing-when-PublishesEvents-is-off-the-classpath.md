---
id: TASK-483
title: Migrate event publishing when PublishesEvents is off the classpath
status: Done
assignee: []
created_date: '2026-12-07 09:00'
updated_date: '2026-12-07 09:30'
labels:
  - rewrite
  - bug
dependencies:
  - TASK-482
priority: high
type: bug
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Reported: aggregates that implement `PublishesEvents` are not rewritten to a static `EventPublisher` and fail to compile
after the Prefab version in the pom was updated.

### Analysis

`MigrateEventPublishing` recognised the removed API by type: `MethodMatcher`s on `PublishesEvents.publish`,
`PublishesEvents.publishEvent` and `DomainEventPublisher.publish`, and `TypeUtils.isOfClassType` on the `implements`
clause. Once the application depends on the new version, `PublishesEvents` and `DomainEventPublisher` are not on the
classpath, so `implements PublishesEvents` and every `publish(...)` have no type, nothing matches, and the recipe changes
nothing. The upgrade guide tells users to let the recipe raise the version, but a version raised first (by hand, by a
dependency bot, or by an earlier partial run) is common, and the failure is silent.

Fix: when the type cannot be resolved, recognise the old API by name: `implements PublishesEvents`, an unqualified or
`this.` `publish(x)` in a class that implements it, `PublishesEvents.publishEvent(x)` and
`DomainEventPublisher.getInstance().publish(x)`.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 An aggregate that implements an unresolvable `PublishesEvents` is migrated like one that resolves
- [x] #2 `PublishesEvents.publishEvent` and `DomainEventPublisher.getInstance().publish` are migrated when their types do not resolve
- [x] #3 `implements PublishesEvents` stays when a `publish` call cannot be bound
- [x] #4 `MigrateEventPublishingTest` and `UpgradePrefabRecipeTest` pass
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [x] #1 Acceptance criteria are covered by tests
- [x] #2 The build is green
- [x] #3 Code is clean (refactored)
<!-- DOD:END -->

## Implementation Notes

- `MigrateEventPublishing`: `isStaticPublication` takes the enclosing class and falls back to name matching
  (`isUnresolvedStaticPublish`, `isUnresolvedAggregatePublish`, `isUnresolvedInstancePublish`) when the call has no method
  type or an unknown declaring type; `isPublishesEvents` accepts an unresolved `PublishesEvents` identifier or field access.
- Tests (`MigrateEventPublishingTest`): the aggregate, the static calls and the unbindable-event case with the old API
  stubs left off the parser classpath (`TypeValidation.none()`).
- A no-argument call has a single `J.Empty` argument in OpenRewrite, so `getInstance()` is checked with `allMatch(J.Empty.class::isInstance)`, not `isEmpty()`.
- No changelog entry: the recipe is part of the unreleased `MigrateEventPublishing` entry; no public behaviour changed, so
  no cheat sheet, recipe or benchmark update.
