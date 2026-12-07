---
id: TASK-483
title: Migrate DomainEventDispatcher.publish calls in the upgrade recipe
status: Done
assignee: []
created_date: '2026-12-07 09:00'
updated_date: '2026-12-07 10:00'
labels:
  - rewrite
  - bug
  - messaging
dependencies:
  - TASK-379
priority: high
type: bug
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Reported: the upgrade recipe does not rewrite calls to `GenericKafkaProducer.publish`, so the application stops
compiling after the migration to 1.0.0. Verify Pub/Sub and SNS too.

### Analysis

Checked against the published `prefab-core` 0.13.2 jar (`javap`):

- `GenericKafkaProducer`, `GenericPubSubPublisher` and `GenericSnsPublisher` declare `canDispatch` and
  `dispatch(Object, String...)` only. Code that called `producer.publish(event)` used the **default method
  `DomainEventDispatcher.publish(Object, String...)`** that the three classes inherit.
- That default method dispatched only when `canDispatch(event)` held, and did nothing otherwise.
- 1.0.0 removed `publish` from `DomainEventDispatcher` (task-230 renamed the implementations to `dispatch` long before,
  but the default kept the old name until the 1.0 clean-up), so the call no longer compiles on any of the three.
- No recipe renames it: `MigrateEventPublishing` only handles `PublishesEvents` and `DomainEventPublisher`, and
  `upgrading.md` lists `DomainEventDispatcher.publish` as "left alone".
- The platform packages move (`core.kafka` → `kafka`, `core.pubsub` → `pubsub`, `core.sns` → `sns`) is already done by
  `MoveMessagingRuntimePackages`; the method lives in `be.appify.prefab.core.domain`, which did not move, so one rule on
  `DomainEventDispatcher` covers Kafka, Pub/Sub, SNS/SQS and any other dispatcher.

Fix: a `MigrateDomainEventDispatcher` recipe (`ChangeMethodName`, `matchOverrides`) renames `DomainEventDispatcher.publish`
to `dispatch`, and `UpgradePrefab` runs it. Behaviour difference to document: `dispatch` no longer checks `canDispatch`.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 `producer.publish(event)` on `GenericKafkaProducer`, `GenericPubSubPublisher` and `GenericSnsPublisher` becomes `producer.dispatch(event)`, with and without topic overrides, also after the package move
- [x] #2 A call through the `DomainEventDispatcher` type is renamed as well; an unrelated `publish` method is left alone
- [x] #3 `UpgradePrefab` includes the recipe, and a second run changes nothing
- [x] #4 `upgrading.md` and the changelog describe the rename, including that `dispatch` skips the `canDispatch` check
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [x] #1 All acceptance criteria are tested
- [x] #2 The build is green
- [x] #3 Code is clean (refactored)
<!-- DOD:END -->

## Implementation Notes

- `MigrateDomainEventDispatcher` is a declarative recipe in `prefab.yml`: `ChangeMethodName` on
  `be.appify.prefab.core.domain.DomainEventDispatcher publish(..)` → `dispatch`, `matchOverrides: true`, run by
  `UpgradePrefab` after `MigrateEventPublishing`. It matches on the core type, which did not move, so it does not depend
  on the order with `MoveMessagingRuntimePackages`; a test runs both on `core.kafka`/`core.pubsub`/`core.sns` receivers.
- Verified against the 0.13.2 jar with `javap`: all three publishers inherit `publish`; Kafka, Pub/Sub and SNS/SQS
  behave the same, so one rule covers them (and any custom dispatcher).
- Behaviour difference, documented in `upgrading.md` and the changelog: the old default `publish` called `dispatch` only
  when `canDispatch` held; `dispatch` always dispatches.
- A class that itself overrides `publish` of the dispatcher has its declaration renamed too (`matchOverrides`); that is a
  custom, `@PrefabInternal` implementation and rare, and a clash with its own `dispatch` is a compile error to fix by hand.
- Tests: `MigrateDomainEventDispatcherTest` (Kafka, Pub/Sub, SNS, the dispatcher type, an unrelated `publish`, combined with
  the package move) and `UpgradePrefabRecipeTest` (recipe list). The 86 tests of `prefab-rewrite` pass.
- No public behaviour change of Prefab itself (cheat sheet, recipe and benchmark unaffected): upgrade tooling and docs only.
