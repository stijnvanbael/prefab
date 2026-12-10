---
id: TASK-530
title: 'Spike: CI and release build duration, log noise and other improvements'
status: Done
assignee: []
created_date: '2026-12-10 11:00'
updated_date: '2026-12-10 12:30'
labels:
  - ci
  - build
  - spike
milestone: m-14
dependencies: []
references:
  - .github/workflows/ci.yml
  - .github/workflows/release.yml
  - release.sh
priority: high
type: spike
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
CI and release builds take too long and their logs are full of warnings and stack traces. Gather as much data as
possible before deciding what to change:

1. Where does the time go? Are there superfluous tests, tests that wait longer than necessary, or performance problems
   in the build itself?
2. Which warnings and exceptions in the log deserve attention, and which are expected and could be silenced?
3. What else could improve the pipelines?

The spike produces findings and follow-up tasks; it changes no build code.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 Time is attributed to workflow steps, Maven modules, test classes and container work for a full CI run and a release run
- [x] #2 Every kind of WARN/ERROR/exception in the CI log is classified as expected, noise from configuration, or a real problem
- [x] #3 Follow-up tasks exist for each actionable finding, with measured numbers; TASK-471 is updated rather than duplicated
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
### Method

- Downloaded the job logs of the CI run for the 1.0.0 release commit on `main` (run 48520971199, full reactor, 38
  modules, 70,223 log lines, 10 MB) and of the Release runs of 2026-12-10 (48510008751 failed at Central after the
  build, 48521270509 succeeded), plus the step timings of the last 30 CI runs, through `gh api`.
- Parsed Surefire's `Tests run: … Time elapsed … -- in <class>` lines per module, the Reactor Summaries, Testcontainers
  pull/start lines and every WARN/ERROR/`Exception` line with small scripts.
- Ran the annotation-processor and core test suites locally (no Docker in this environment, so container-backed tests
  could not be measured per test) to read per-method times from the Surefire XML reports.
- Limits: per-method timings of container-backed tests are not available (the CI log has class totals only); savings
  below are estimates until the follow-up tasks measure them.

### 1. Where the time goes

**CI, full reactor (push to `main`, 17 min 30 s wall clock).** One job, one sequential Maven invocation per step:

| Step | Time |
|---|---|
| Checkout, planner, JDK | ~10 s |
| Build prerequisites: `install -am -P '!development' -DskipTests` (38 modules, with sources and Javadoc) | 2:47 |
| Verify: `verify -pl <all 38 modules>` (3,645 tests) | 12:28 |
| Upgrade recipe, release bundle guard, documentation checks | ~10 s |
| Release-profile documentation artifacts: `clean verify -P '!development' -DskipTests` (38 modules again) | 1:50 |

Release run (successful, 29 min): 12:09 for `clean deploy -P '!development'` **including the full test suite**, then 17 min
waiting for Maven Central to validate and publish. The Central wait is external and cannot be shortened; the test
suite is a second run of what CI already verified on the same commit.

**Verify step by cause.** Class totals in Surefire sum to 625 s of the 746 s Maven total (84 %): tests, not
compilation or packaging, dominate. Container work is part of those 625 s: 31 container starts took 68 s in total and
the nine images were pulled lazily and one after the other (56 s in total, 16 s for LocalStack and 13 s for the Pub/Sub
emulator alone).

| Module (verify) | Wall | Test time | Tests | Notes |
|---|---|---|---|---|
| annotation-processor | 1:20 | 70 s | 770 | 48.5 s locally, median 47 ms/test, no test above 0.5 s: many small compile-testing tests |
| kafka | 1:16 | 74 s | 94 | `KafkaConfigurationTest` alone 60.5 s (see F1) |
| showcase-pubsub | 0:40 | 36 s | 144 | copied showcase tests |
| streams-sns-sqs | 1:04 | 62 s | 62 | `ConcurrentQueuesOnPostgresTest` 32 s, `SnsSqsStreamsIntegrationTest` 28 s (LocalStack start and pull) |
| streams-pubsub | 1:00 | 29 s | 12 | 30 s JVM exit hang (see F2) |
| showcase | 0:56 | 50 s | 164 | one conformance test 35.8 s: starts Kafka and Schema Registry for a single test |
| rest | 0:45 | 41 s | 150 | |
| prefab-test | 0:41 | 36 s | 317 | |
| showcase-sns-sqs / inmemory / mongodb | 0:36 / 0:25 / 0:21 | 30 / 20 / 17 s | 144 / 170 / 164 | |
| everything else | | | | below 20 s each |

**Findings (speed)**

- **F1: 60 s of timeouts in one test class.** `KafkaConfigurationTest.deadLetterPublishingPreservesLineageHeaders` and
  `…AddsStableFallbackWithoutModifyingSource` stub `KafkaTemplate.send` with a `CompletableFuture` that never
  completes. `DeadLetterPublishingRecoverer` waits 30 s for the send result each time. The two ERROR log lines in the CI
  log are 30 s apart. Completing the future makes both tests instant (~60 s per run, every CI run, every release, every
  local build of `kafka`).
- **F2: a Surefire fork JVM is killed after a 30 s exit hang** in `streams-pubsub` (`[ERROR] Surefire is going to kill
  self fork JVM. The exit has elapsed 30 seconds after System.exit(0)`, also in the release log). Before it, the
  shutdown hook logs Hikari "Failed to validate connection" warnings and the streams engine logs `Streams engine
  maintenance failed … terminating connection due to unexpected postmaster exit`: the Postgres container is gone before
  the application context closes. The hang itself is probably a thread of the streams engine or a connection pool that
  outlives the stopped container (hypothesis, to be confirmed in TASK-536).
- **F3: the reactor is compiled and packaged three times in a full run** (prerequisite install, verify, release-profile
  check) and Javadoc and sources are generated twice (steps 1 and 5). Step 1 builds all 38 modules because the
  selection already contains the whole reactor, so `-am` adds nothing.
- **F4: nothing runs in parallel.** Maven uses one thread, Surefire runs test classes sequentially in one fork per
  module, and the whole pipeline is one job on a 4-vCPU runner (public repository). The module graph has many
  independent branches (messaging platforms, streams backends, showcase variants).
- **F5: container images are pulled lazily, serially, inside test time** (9 images, 56 s). They could be pulled in the
  background during the 2:47 build step.
- **F6: containers are barely reused.** `TESTCONTAINERS_REUSE_ENABLE=true` is set, but only the Postgres and SNS
  auto-configurations call `withReuse(true)`; the CI log has a single "Reusing existing container" against 8
  `postgres:18.6-alpine` creations. Kafka, Schema Registry, MongoDB and the Pub/Sub emulator are never reused, and every
  module forks its own JVM and its own Ryuk (9 starts).
- **F7: four showcase variants re-run the same copied tests** (mongodb, pubsub, sns-sqs, inmemory: 144–171 tests each,
  ~122 s of wall clock). Most of those tests exercise code that does not depend on the technology variant (validation,
  REST contracts, security, documentation). Which tests actually prove the variant is a design decision for TASK-534.
- **F8: not slow, no action:** image pull time, Postgres start (1.7 s each), the planner and upgrade checks, the Central
  wait during a release.

**Other improvements noticed**

- A release repeats the full test suite for a commit that CI already verified (12 min per attempt), and today's
  release attempts failed several times for reasons a cheap dry run could catch: missing release configuration
  (TASK-528), the Javadoc of empty modules (TASK-529), a wrong bundle path and the missing Central POM metadata
  (fixed in #387). Of the four failed and one cancelled runs, only one ran the test suite to the end (11 min) before
  Central rejected the bundle.
- The 10 MB job log has no per-test timing and no uploaded Surefire reports, so a failure can only be diagnosed from the
  raw log and a slow test is only noticed by reading it, which is how a 60 s regression stayed unseen.
- CI and release run on JDK 21 (`maven.compiler.release` is 21) while AGENTS.md states Java 25 as the target. Nothing
  verifies the code on JDK 25; the dynamic Mockito agent warning below becomes an error in a future JDK.
- `actions/create-github-app-token@v2` runs on the deprecated Node.js 20.

### 2. The log

70,223 lines. By kind: 34,713 stack-trace frames (49 %), 18,467 lines of Kafka/Avro/Streams client configuration dumps
(26 %), 7,516 Maven `[INFO]`, 2,824 DEBUG, 1,719 Spring INFO, 547 Maven `[WARNING]`, 335 Spring WARN/ERROR. Only about
8 % of the log is signal.

**Expected errors, noise from configuration (silence)**

| What | Count | Why |
|---|---|---|
| `MethodArgumentNotValidException`, `HttpMessageNotReadableException`, `AuthorizationDeniedException`, `MissingServletRequestParameterException`, `HandlerMethodValidationException`, `NotFoundException` logged at ERROR by the error-handling library (`LoggingService`) | ~150 events, ~29,000 stack frames (84 % of all frames) | The showcase sets `error.handling.exception-logging: WITH_STACKTRACE` in `application.yml` (all five variants and `benchmark/apps/shop-2`). Tests send invalid requests on purpose. A 4xx caused by a client is not an error of the application |
| `KafkaAvroSerializerConfig values:` / `KafkaAvroDeserializerConfig values:` | 101 dumps of ~80 lines each, 16,300 lines | Every `DynamicSerializer`/`DynamicDeserializer` instance logs its full configuration at INFO |
| `ConsumerConfig`, `StreamsConfig`, `AdminClientConfig`, `ProducerConfig values:` | 2,170 lines | Kafka client start-up dumps |
| `SpringDocAppInitializer` (`/v3/api-docs` and `swagger-ui.html` enabled by default) | 14 | Showcase and test profiles |
| `TenantConfiguration`: "No TenantContextProvider bean found" | 8 | Applications without multi-tenancy |
| Kafka `StateDirectory` "OS temp directory in state.dir", `InternalTopologyBuilder` "Explicit naming …" | 19 | Kafka Streams defaults in tests |
| Failure-injection tests: `PubSubUtilConsumeTest` ("No aggregates found for event"), `KafkaConfigurationTest` (DLT), `DynamicDeserializerTest`, thymeleaf `ScreenExceptionHandler` NPE, `IllegalStateException: boom/transient/failed/closed` | ~40 events | The tests assert the failure handling; the logger output is a side effect |
| `RetryException` "Interrupted during back-off" (SQS), "Retry policy … exhausted" (Pub/Sub), `InterruptedException`, `SdkInterruptedException`, `AbortedException` | ~30 events | Executors stopped while a retry sleeps at the end of a test |
| `OptimisticLockingFailureException` | 5 | Deliberate concurrency tests; the retry succeeds |

**Real problems, look at them**

- **Kafka Streams `MissingSourceTopicException`** during the showcase conformance test (`StreamsPartitionAssignor`:
  "Missing source topics. [showcase.streams.order-payment, showcase.streams.order-route, showcase.order]", then
  `INCOMPLETE_SOURCE_TOPIC_METADATA`, about 8 ERROR/WARN lines and a rebalance). The streams threads start before their
  source topics exist. If that ordering also happens outside tests, an application logs errors and rebalances at every
  cold start.
- **Contexts close after their containers are gone**: Hikari "Failed to validate connection … has been closed" (9),
  `Streams engine maintenance failed` with `PSQLException … unexpected postmaster exit`, and the 30 s exit hang of F2.
- **SNS/SQS names Prefab generates are warned about every time**: `SqsUtil` "… contains invalid characters and was
  sanitized" for `showcase.order.fifo`, `prefab.showcase-sns-sqs.dlt.fifo` and others (25 warnings). Prefab builds
  these names itself from the aggregate and topic names, so a user cannot act on the warning. Either sanitise
  silently (once, at DEBUG) or generate valid names.
- **Processor diagnostics appear in builds that should be clean**: "String field 'x' is mapped to VARCHAR(255) by
  default" is reported while compiling the showcase variants and `no-rest-application` (the examples should show the
  recommended style) and in the compile-testing fixtures of the processor tests.
- **Deprecated APIs (about 15 distinct compiler warnings, repeated in every Maven invocation, most marked for
  removal)**: `KafkaProperties.buildProducerProperties()`,
  `buildConsumerProperties()`, `buildStreamsProperties()` (main code in `kafka`, `streams-kafka`, `test`),
  `org.springframework.web.client.RestTemplate` (`core`, `MessageLineageHttpConfiguration`),
  `RelationalPersistentEntity.getIdColumn()` and `findAll(Query, …)` (`postgres`). The next Spring Boot update breaks
  them and AGENTS.md requires zero compiler warnings.
- **Mockito's dynamic agent** ("A Java agent has been loaded dynamically … will be disallowed by default in a future
  release", 16 times) and the JDK's "Sharing is only supported for boot loader classes" (16 times, class-data sharing is
  limited in those forks). Attaching Mockito with `-javaagent` in Surefire's `argLine` removes the first and is what a
  newer JDK will require; whether it also removes the second has to be tried.

**Build-tool noise**

- Javadoc: `reference not found: be.appify.prefab.core.api` for the `{@link be.appify.prefab.core.api}` in the
  `package-info.java` tier comment of ~19 modules (130 warnings across the build and release-profile steps).
- `JAR will be empty - no content was marked for inclusion!` (3) and `I/O error reading dependency state:
  …/api-boundary/target/classes` (2, then "Recompiling the module because of changed dependency").
- japicmp: "Please provide at least one resolvable old version" (6) and "Ignoring missing old artifact" for modules that
  have no earlier release (for example `streams-engine` and `streams-kafka`).
- Warnings of the release workflow: Node.js 20 deprecation for `actions/create-github-app-token@v2`.

### 3. Decisions and follow-ups

- TASK-471 (existing) keeps the structural speed-up (parallel jobs/reactor/JUnit); updated with these measurements and
  a target of the verify step below 6 minutes. Do it after the quick wins so its gain can be measured.
- TASK-531: remove the hard waits in tests (F1, F2 symptom) — about 60 s per run.
- TASK-532: remove redundant work from the CI workflow (F3, F5).
- TASK-533: release without re-running CI's tests and fail early on cheap checks.
- TASK-534: decide which showcase variant tests and containers are really needed (F6, F7).
- TASK-535: silence expected noise in test logs (the "silence" table above).
- TASK-536: fix the real problems behind the log (the "real problems" list above, F2 root cause).
- TASK-537: clear compiler, Javadoc, plugin and workflow warnings.
- TASK-538: make CI logs and failures easier to use (test output to files, reports as artifacts, slowest-test summary,
  JDK 25 check).
- Not recommended: dropping the post-merge CI run on `main` (it protects the merge result), and removing
  container-backed tests. Every finding above can be fixed without lowering coverage.
- No public behaviour changes in this spike, so no reference docs, cheat sheet, recipe or benchmark updates.
<!-- SECTION:NOTES:END -->
