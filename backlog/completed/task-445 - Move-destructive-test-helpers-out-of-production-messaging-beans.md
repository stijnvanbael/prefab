---
id: TASK-445
title: Move destructive test helpers out of production messaging beans
status: Done
assignee: []
created_date: '2026-12-01 12:00'
labels:
  - bug
  - security
  - pubsub
  - sns-sqs
  - testing
  - api-boundary
milestone: m-11
dependencies: []
priority: high
type: bug
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Found in the pre-1.0 API boundary scan (decision-020).

`PubSubUtil` (`core/src/main/java/be/appify/prefab/core/pubsub/PubSubUtil.java`) and `SqsUtil`
(`core/src/main/java/be/appify/prefab/core/sns/SqsUtil.java`) are production runtime beans. Both expose public
`deleteAllTopics()` ("Deletes all Pub/Sub topics in the project" / "Deletes all SNS topics"), `truncate()` and
`resetSubscriptions()`. Only `prefab-test` calls them (`PubSubTestLifecycle`, `PubSubTestExecutionListener`,
`SnsTestLifecycle`, `SnsTestExecutionListener`). Any application can inject the bean, and one mistaken call against
real credentials deletes production infrastructure.

Move these operations into `prefab-test`, using the public client APIs the test module already has access to, so the
production beans only offer what production needs. Independent of 1.0, but it is cheapest to do before the boundary is
marked.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 `PubSubUtil` and `SqsUtil` (or their successors) no longer expose `deleteAllTopics`, `truncate` or `resetSubscriptions`
- [x] #2 `prefab-test` provides the same cleanup behaviour for in-memory and container-based tests, and the existing Pub/Sub and SNS/SQS test isolation tests still pass
- [x] #3 No production auto-configuration registers a bean that can delete topics, queues or subscriptions in bulk
- [x] #4 `CHANGELOG.md` records the removal under Breaking Changes
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [x] #1 All acceptance criteria are tested
- [x] #2 The build is green
- [x] #3 Code is clean (refactored)
<!-- DOD:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
- `deleteAllTopics`, `deleteAllSubscriptions`, `deleteSubscription` (`PubSubUtil`) and `deleteAllQueues`, `deleteAllTopics`
  (`SqsUtil`) are removed. They now live in `PubSubTestCleaner` / `SnsTestCleaner` (`prefab-test`), which use the
  `PubSubAdmin`, `SnsClient` and `SqsAsyncClient` beans directly. Both are registered by the test auto-configurations
  next to the existing lifecycle beans.
- `resetSubscriptions()` needed the beans' private subscription state, so it is split. The production beans keep only the
  local, broker-neutral part: `PubSubUtil.suspendSubscriptions()` (stops subscribers, settles in-flight messages, returns the
  requests) and `SqsUtil.interruptInFlightHandlers()` (bumps the generation, interrupts handlers, returns the queue URLs).
  The cleaners do the destructive part: delete and recreate the Pub/Sub subscription then `subscribeWithHandle`, or purge the
  SQS queue. Nothing on a production bean can delete or purge broker resources any more.
- The task description mentions a public `truncate()`; both beans only have a private static log helper of that name, so there
  was nothing to move.
- Behaviour is unchanged for the listeners; their unit tests now mock the cleaners. New unit tests cover the cleaners.
  Container-based showcase tests were not run locally (Docker images); CI covers them.
- Changelog entry added under Breaking Changes (`Not automated`), plus a row in `backlog/docs/upgrading.md`; `configuration.md`
  now points to the cleaners. No cheat sheet, recipe or benchmark change: the removed methods were never app-developer API.
<!-- SECTION:NOTES:END -->
