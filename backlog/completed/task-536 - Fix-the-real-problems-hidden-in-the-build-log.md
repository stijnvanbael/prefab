---
id: TASK-536
title: Fix the real problems hidden in the build log
status: Done
updated_date: '2026-12-10 14:00'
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
- [x] #1 Starting the showcase on an empty Kafka broker logs no `MissingSourceTopicException`; a test proves the order (topics provisioned before streams start), or the notes explain why the error is unavoidable and harmless
- [x] #2 `streams-pubsub` tests close their context before the containers stop: no Hikari validation warnings, no "maintenance failed" and no 30 s fork hang at the end of the module
- [x] #3 The generated SNS/SQS names no longer trigger a warning on each start, without changing the names of existing deployments, or the change is a documented breaking change with its upgrade note
- [x] #4 Shutting down the SQS and Pub/Sub subscribers in the tests does not log interruptions as errors
- [x] #5 The showcase variants and `no-rest-application` compile without processor warnings
- [x] #6 Public behaviour changes (topic ordering, names, warnings) are reflected in `backlog/docs/`, the cheat sheet, the recipes and a benchmark task where required by AGENTS.md ("Living document rule"), or the notes say why not
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
No Docker was available in the authoring environment, so the container-backed tests (`PubSubStreamsIntegrationTest`,
the Kafka showcase conformance test) were not run locally; CI has to confirm the end-to-end effect (log contents,
absence of the 30 s fork hang). Everything else was verified with unit tests.

### 1. Kafka Streams started before its source topics existed

Root cause: `TopicProvisioning` only creates topics of *concrete* (generic) event bindings. Ordinary `@Event` topics
such as `showcase.order` were never created by Prefab; producers relied on broker auto-creation, which Kafka Streams
does not (it needs its source topics to exist when the first rebalance runs). The fix is not an ordering problem in
the Spring lifecycle (provisioning already ran in `afterSingletonsInstantiated`, before the streams factory bean
starts) but a coverage problem.

- New `SourceTopicProvisioner` (a `KafkaStreamsInfrastructureCustomizer`, installed through a
  `StreamsBuilderFactoryBeanConfigurer` in `StreamsConfiguration`). Spring Kafka builds the topology and calls
  `configureTopology` right before it creates and starts `KafkaStreams`, so the topics are created strictly before the
  first rebalance. It reads the source topics of the topology, including those of global stores (which `describe()`
  lists separately), and creates only topics registered in the `EventRegistry`: internal repartition topics also show
  up as sources but belong to Kafka Streams.
- It uses the `KafkaAdmin` bean (broker defaults for partitions and replication, like the existing provisioning).
- The showcase's hand-written `KafkaCatalogProductTopicConfiguration` (a `NewTopic` for the global store source) is
  redundant and removed. A user-supplied `StreamsBuilderFactoryBeanConfigurer` that also calls
  `setInfrastructureCustomizer` replaces ours; none exists in Prefab.
- Test: `SourceTopicProvisionerTest` (registered sources, repartition topics left alone, global store sources, no-op).

### 2. Contexts closed after their containers; 30 s hang

- `PubSubStreamsIntegrationTest` stopped its containers in `@AfterAll` while the cached Spring context was only closed
  by the JVM shutdown hook, i.e. after Postgres and the emulator were gone: Hikari validation warnings, the engine's
  maintenance task failing on a dead connection, and Pub/Sub subscribers waiting on a dead emulator until Surefire
  killed the fork after 30 s. The test now captures the context, closes it before stopping the containers and uses
  `@DirtiesContext(AFTER_CLASS)` so the cache does not hold a closed context. Its output subscribers are awaited in
  `@AfterEach`.
- `PubSubStreamSource` subscriptions now wait (5 s) for the subscriber to terminate instead of only requesting a stop.
- `InProcessPrefabStreams.RunningTopology.close()` now stops and awaits the maintenance task and workers first, then
  closes the subscriptions and removes the member. A maintenance failure during shutdown is logged at DEBUG instead of
  ERROR. Test: `InProcessPrefabStreamsShutdownTest`.
- `SnsSqsStreamsIntegrationTest` and `ConcurrentQueuesOnPostgresTest` already close topology and pools before the
  containers.

### 3. SNS and SQS names

Renaming existing resources would be a breaking change for every deployed application, so the mapping (every
character other than letters, digits, `_` and `-` becomes `-`) is unchanged. The sanitisation is now logged once per
name at DEBUG, because the dots come from Prefab's own naming convention (`showcase.order`, `<app>.dlt`) and a user
cannot act on it. Test in `SqsUtilTest`; `backlog/docs/configuration.md` updated. No changelog or upgrade recipe: no
public contract changed.

### 4. Interruptions at shutdown

- `SqsUtil`: a retry that is aborted by an interrupt (`RetryTemplate` keeps the interrupt flag and its exception only
  carries the last handler failure) is logged at DEBUG instead of "Retries exhausted" at ERROR; failures of the poll
  loop after its executor was shut down are DEBUG; `destroy()` and closing a subscription now wait up to 5 s for the
  poller and worker to terminate. Test: `SqsUtilResetSubscriptionsTest.destroyDuringRetryBackOffDoesNotLogAnError`.
- Pub/Sub: `PubSubUtil` already waits in `stopQuietly`; the streams source now does too (see 2).

### 5. Processor diagnostics

`Customer.internalNote` in the showcase is now `@Text` (free text; the generated migrations are produced at build
time, so no migration file changes) and `Item.name` in `no-rest-application` is `@Size(max = 100)`. The showcase
variants and `no-rest-application` compile without the `VARCHAR(255)` warning (checked with `test-compile` of the six
modules).

### Living document rule

`backlog/docs/feature-guides.md` describes the Kafka source topic provisioning and no longer tells users to add a
`NewTopic` bean for a global store source. No cheat sheet entry, recipe, benchmark task or upgrade recipe: no annotation,
attribute, extension point or configuration property changed, the benchmark tasks run Prefab Streams in memory
(no broker), and no generated artefact changed.
<!-- SECTION:NOTES:END -->
