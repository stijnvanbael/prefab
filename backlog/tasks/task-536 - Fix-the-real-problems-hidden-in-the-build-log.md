---
id: TASK-536
title: Fix the real problems hidden in the build log
status: To Do
assignee: []
created_date: '2026-12-10 12:00'
labels:
  - bug
  - testing
  - kafka
  - streams
  - sns-sqs
milestone: m-14
dependencies: []
references:
  - backlog/completed/task-530 - Spike-CI-and-release-build-duration-and-log-noise.md
priority: high
type: bug
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Found by the spike TASK-530. Most of what the CI log shows is expected (TASK-535), but these entries point at real
problems. Each is a separate investigation; split a finding into its own task if it grows.

1. **Kafka Streams starts before its source topics exist.** In the showcase conformance test (CI log of the 1.0.0
   commit, around the start of `ShipmentDispatchedEventConformanceTest`) `StreamsPartitionAssignor` logs
   `MissingSourceTopicException: Missing source topics. [showcase.streams.order-payment, showcase.streams.order-route,
   showcase.order]`, followed by `INCOMPLETE_SOURCE_TOPIC_METADATA`, a rebalance listener error and consumer
   warnings. If the same ordering happens outside tests, an application logs errors and rebalances on every cold
   start with an empty broker. Find out whether topic provisioning runs after the streams threads start, and make the
   order deterministic.
2. **Contexts close after their containers are gone, and a JVM hangs for 30 s.** In `streams-pubsub` (and in the release
   log) the Postgres container terminates before the application context closes: Hikari
   "Failed to validate connection … has been closed" (9 warnings), `InProcessPrefabStreams` "Streams engine maintenance
   failed" with `PSQLException … terminating connection due to unexpected postmaster exit`, and then
   `[ERROR] Surefire is going to kill self fork JVM. The exit has elapsed 30 seconds after System.exit(0)`, a 30 s hang
   in every full run. Find the thread or pool that keeps the JVM alive, close the context before the container stops
   (test lifecycle, not a shutdown hook), and make the streams engine stop its maintenance task on `close()`.
3. **SNS and SQS names that Prefab itself generates are warned about each time**: `SqsUtil` "SNS topic name
   [showcase.order.fifo] contains invalid characters and was sanitized to [showcase-order.fifo]", the same for queues
   such as `prefab.showcase-sns-sqs.dlt.fifo`: 25 warnings per full run. A user cannot act on a name Prefab composed.
   Generate valid names (and keep the mapping stable for existing deployments: renaming a topic or queue is a breaking
   change, so check the changelog policy first) or log the sanitisation once at DEBUG. Update the docs if names change.
4. **The streams in-process engine and pools do not stop cleanly on interruption**: `RetryException "Interrupted during
   back-off for retryable operation …SqsUtil…"`, `SdkInterruptedException`, `AbortedException`, `InterruptedException`
   (about 30 events) show retries and pollers being interrupted at the end of tests. Check that closing the SQS and
   Pub/Sub subscribers waits for in-flight work and does not log interruption as an error.
5. **Processor diagnostics in builds that should be clean**: "String field 'x' is mapped to VARCHAR(255) by default"
   is reported when compiling the showcase variants and `no-rest-application`. The showcase is what readers and agents
   copy, so it should use `@Size` or `@Text` and compile without warnings.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Starting the showcase on an empty Kafka broker logs no `MissingSourceTopicException`; a test proves the order (topics provisioned before streams start), or the notes explain why the error is unavoidable and harmless
- [ ] #2 `streams-pubsub` tests close their context before the containers stop: no Hikari validation warnings, no "maintenance failed" and no 30 s fork hang at the end of the module
- [ ] #3 The generated SNS/SQS names no longer trigger a warning on each start, without changing the names of existing deployments, or the change is a documented breaking change with its upgrade note
- [ ] #4 Shutting down the SQS and Pub/Sub subscribers in the tests does not log interruptions as errors
- [ ] #5 The showcase variants and `no-rest-application` compile without processor warnings
- [ ] #6 Public behaviour changes (topic ordering, names, warnings) are reflected in `backlog/docs/`, the cheat sheet, the recipes and a benchmark task where required by AGENTS.md ("Living document rule"), or the notes say why not
<!-- AC:END -->
