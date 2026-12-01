---
id: TASK-445
title: Move destructive test helpers out of production messaging beans
status: To Do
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
- [ ] #1 `PubSubUtil` and `SqsUtil` (or their successors) no longer expose `deleteAllTopics`, `truncate` or `resetSubscriptions`
- [ ] #2 `prefab-test` provides the same cleanup behaviour for in-memory and container-based tests, and the existing Pub/Sub and SNS/SQS test isolation tests still pass
- [ ] #3 No production auto-configuration registers a bean that can delete topics, queues or subscriptions in bulk
- [ ] #4 `CHANGELOG.md` records the removal under Breaking Changes
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
