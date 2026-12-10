---
id: TASK-531
title: Remove hard waits from tests
status: Done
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
- [x] #1 `KafkaConfigurationTest` runs in well under 2 s and still asserts the lineage headers and stable fallback id it asserts today
- [x] #2 Each class in the table above is analysed in the task notes: fixed, or kept with the reason
- [x] #3 `grep` over `src/test` for never-completing futures, `.get()`/`.join()` on mocks, `Thread.sleep` of 1 s or more and `await` timeouts above 30 s is recorded in the notes, each hit fixed or justified
- [x] #4 Before and after Surefire times of the affected modules are recorded; the `kafka` module drops by at least 55 s
- [x] #5 No test is skipped or weakened to save time
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
### Fix

`KafkaConfigurationTest`: the two dead-letter tests stubbed `KafkaTemplate.send(...)` with a never-completing
`CompletableFuture`; `DeadLetterPublishingRecoverer` blocks 30 s on it. They now return an already completed future
(`completedSend()`, a completed future holding a mocked `SendResult`). The assertions on the lineage headers
(`MESSAGE_ID`, `CORRELATION_IDS`), the `app.dlt` topic, the stable fallback id and the untouched source record are
unchanged. Measured locally: 9 tests, 1.57 s (was 60.5 s in CI). The two DLT tests take 0.27 s and 0.006 s.

### Class by class

| Class | Verdict |
|---|---|
| `MongoStreamStateRepositoryTest`, `PostgresStreamStateRepositoryTest` | **Kept, no waits to remove.** Lease expiry is tested by passing a later `Instant` to `leaseOutbox(...)` (`now.plusSeconds(6)`), so no test sleeps. The time is the shared container start (static initialiser, counted against the first test) plus a per-test fresh database (`getDb().drop()` + schema, or `DROP TABLE` + schema) that the contract tests rely on for isolation (TASK-067, TASK-092). Dropping it would weaken isolation, so it stays. Not measured here: the sandbox has no Docker. |
| `ShowcaseSecurityAndDocumentationIntegrationTest` | **Kept, handed to TASK-534.** No waits: plain `@IntegrationTest` + `MockMvc`. The 11-12 s is the first Spring context start of the JVM (the class runs early), which the other showcase tests then share through the context cache. Cutting it per variant is the variant de-duplication of TASK-534. |
| `PubSubPublishTimeoutTest` | **Kept, confirmed.** The test is about the timeout. It already configures the shortest value the client accepts (`MINIMUM_TIMEOUT_SECONDS = 10`, documented in the test), so 10.1 s is the floor. |
| `RestServiceKeyIntegrationTest` | **Kept.** Measured locally: 13 tests, 9.6 s, 0.13-1.7 s each. Every test compiles generated sources with `javac` and an annotation processor in-process, then drives it with `MockMvc`. CPU work, no waits. |
| `DbMigrationWriterTest` | **Kept.** 73 small compile-testing tests with no waits and no shared fixture worth extracting; the cost is javac start-up per case. |

### Audit of `src/test`

- Never-completing futures (`new CompletableFuture<>()`): one left, `SqsUtilResetSubscriptionsTest.secondPoll`. It
  models a pending SQS long poll on purpose and the test never blocks on it (latches of 5 s, completed by the test).
- `.get()` / `.join()` on mocks: none. Every `.get()` hit in test sources of classes that use mocks is an
  `AtomicReference`/`AtomicInteger`/`Supplier`.
- `Thread.sleep` of 1 s or more in module tests: none. The remaining sleeps are `SnsSqsStreamsIntegrationTest`
  (250 ms poll step inside a deadline loop, kept: real LocalStack) and the benchmark acceptance tests
  (`benchmark/tasks/*/hidden`, 500 ms and two 1 s) that run against model-written solutions in a separate harness,
  not in the build; not touched.
- `await` / wait timeouts above 30 s: `SnsSqsStreamsIntegrationTest.await` (90 s deadline, polled every 250 ms) and
  `NoRestApplicationIT` (`waitFor` 90 s). Both are failure bounds on real infrastructure or a real process, return as
  soon as the condition holds, and cost nothing when green. Kept.
- Awaitility in showcase tests uses 20-30 s bounds with the default poll interval; unchanged.

### Before / after

| | Before (CI, TASK-530) | After |
|---|---|---|
| `KafkaConfigurationTest` | 60.5 s | 1.57 s (local Surefire) |
| `kafka` module | 74 s | about 15 s (the module minus 58.9 s) |

The drop for `kafka` is 58.9 s, above the 55 s target. The module total was not re-run locally: the other `kafka`
tests need Testcontainers and the sandbox has no Docker, so CI is the confirmation.
<!-- SECTION:NOTES:END -->
