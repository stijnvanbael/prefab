---
id: TASK-406
title: Stabilize SNS/SQS showcase CustomerOrderHistoryIntegrationTest
status: Done
assignee: []
created_date: '2026-11-28T09:31:13Z'
labels:
  - events
  - testing
dependencies: []
priority: medium
type: bug
ordinal: 215000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
examples/showcase-sns-sqs CustomerOrderHistoryIntegrationTest times out in 3 of 4 tests when the module runs, standalone and in full reactor, on origin/main (verified pre-existing; not caused by TASK-385 Pub/Sub changes). Stale events from earlier tests target cleared tables, analogous to TASK-385 but on the SNS/SQS transport (SnsTestLifecycle, TestSqsSubscriberExecutionListener, SqsUtil retry/dead-letter). Investigate test isolation and subscriber failure handling for SNS/SQS without weakening production retry + dead-letter.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 Stale events from earlier tests cannot starve the SQS poller used by subsequent tests.
- [x] #2 Production retry, redelivery and dead-letter behavior is unchanged.
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
Analysis (2026-11-30): same root cause as TASK-385 on the SNS/SQS transport. `PersistenceTestExecutionListener` clears
all tables before each test while the SQS queues keep messages from earlier tests (e.g. `OrderEvent.Cancelled`). Such a
stale event hits a `@Multicast` handler whose projection is gone, throws, and `SqsUtil.processMessage` retries it inline
(1 s backoff x 1.5, 5 retries) on the queue's single polling thread, then leaves it on the queue until its visibility
timeout expires so it is redelivered. Valid events behind it wait, and awaitility times out.

Fix: `SqsUtil.resetSubscriptions()` keeps every running subscription (request, queue URL, current poller), stops the
pollers (`shutdownNow` interrupts the retry back-off; waits for termination), purges each queue and starts new pollers.
The handle returned by `subscribe` stops the current poller, so it stays valid across a reset. The poll loop also checks
the executor's shutdown flag, because an interrupted back-off can clear the interrupt status. New prefab-test
`SnsTestExecutionListener` (ordered before persistence cleanup and `TestSqsSubscriberExecutionListener`, containers mode
only) calls it before each test; registered in `META-INF/spring.factories`. Queues, topic subscriptions and the DLQ
redrive policy are untouched, so production retry/dead-letter semantics are unchanged.

Tests: `SqsUtilResetSubscriptionsTest`, `SnsTestExecutionListenerTest`. Not run locally: the showcase integration test
(no Docker daemon in the session); left to CI. Docs: `backlog/docs/configuration.md` (Test isolation). No annotation,
config property or generated artefact change, so no cheat-sheet, recipe or benchmark change.
<!-- SECTION:NOTES:END -->
