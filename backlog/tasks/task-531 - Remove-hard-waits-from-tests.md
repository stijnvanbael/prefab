---
id: TASK-531
title: Remove hard waits from tests
status: To Do
assignee: []
created_date: '2026-12-10 12:00'
labels:
  - ci
  - build
  - testing
milestone: m-14
dependencies: []
references:
  - backlog/completed/task-530 - Spike-CI-and-release-build-duration-and-log-noise.md
  - kafka/src/test/java/be/appify/prefab/kafka/KafkaConfigurationTest.java
priority: high
type: chore
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Found by the spike TASK-530. Two tests in `KafkaConfigurationTest`
(`deadLetterPublishingPreservesLineageHeaders`, `deadLetterPublishingAddsStableFallbackWithoutModifyingSource`) stub
`KafkaTemplate.send(...)` with `new CompletableFuture<>()`, which never completes. `DeadLetterPublishingRecoverer`
waits 30 s for the send result, so the class takes 60.5 s for 9 tests (the two ERROR lines in the CI log are 30 s
apart). That is about 8 % of a full CI verify step, every CI run, every release and every local build of `kafka`.

Fix those two tests, then audit the other slow outliers of the same CI run for waits that are not needed:

| Class | Time | Tests | Question |
|---|---|---|---|
| `MongoStreamStateRepositoryTest` | 16.1 s | 14 | ~1 s per test: real sleeps for lease expiry, or per-test container work? |
| `PostgresStreamStateRepositoryTest` | 14.5 s | 16 | same |
| `ShowcaseSecurityAndDocumentationIntegrationTest` | 14.3 s and 14.9 s (pubsub, sns-sqs variants) | 3 | the Spring context takes 11-12 s to start; why, and can it share a cached context? |
| `PubSubPublishTimeoutTest` | 10.1 s | 1 | the Pub/Sub client refuses a timeout below 10 s; probably unavoidable, confirm |
| `RestServiceKeyIntegrationTest` | 10.1 s | 13 | |
| `DbMigrationWriterTest` | 12.7 s (7 s locally) | 73 | many small compile-testing tests; fine unless a shared fixture can be reused |

Use Awaitility polling with short intervals instead of fixed sleeps, completed futures or fake clocks instead of real
time, and a short timeout configured on the object under test where a timeout is what the test is about.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 `KafkaConfigurationTest` runs in well under 2 s and still asserts the lineage headers and stable fallback id it asserts today
- [ ] #2 Each class in the table above is analysed in the task notes: fixed, or kept with the reason
- [ ] #3 `grep` over `src/test` for never-completing futures, `.get()`/`.join()` on mocks, `Thread.sleep` of 1 s or more and `await` timeouts above 30 s is recorded in the notes, each hit fixed or justified
- [ ] #4 Before and after Surefire times of the affected modules are recorded; the `kafka` module drops by at least 55 s
- [ ] #5 No test is skipped or weakened to save time
<!-- AC:END -->
