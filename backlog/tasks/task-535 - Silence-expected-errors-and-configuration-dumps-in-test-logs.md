---
id: TASK-535
title: Silence expected errors and configuration dumps in test logs
status: In Progress
assignee: []
created_date: '2026-12-10 12:00'
labels:
  - ci
  - testing
  - logging
milestone: m-14
dependencies: []
references:
  - backlog/completed/task-530 - Spike-CI-and-release-build-duration-and-log-noise.md
  - backlog/completed/task-514 - Avoid repetitive Kafka and conformance test warnings.md
  - backlog/completed/task-069 - Exceptions-in-Pub-Sub-example-test-log.md
priority: medium
type: chore
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Found by the spike TASK-530. The log of a full CI run has 70,223 lines, of which about 8 % is signal. The rest is
expected output of tests that are meant to fail, and configuration dumps. Real problems are hidden in it
(see TASK-536). Quiet the expected output without hiding unexpected failures.

What to silence, with the size in the CI log of the 1.0.0 commit:

| Source | Size | Cause and proposed fix |
|---|---|---|
| Client errors (400, 403, 404) logged at ERROR with a full stack trace by the error-handling library (`LoggingService`) | ~150 events, 29,000 stack frames, 84 % of all frames | Every showcase `application.yml` (and `benchmark/apps/shop-2`) sets `error.handling.exception-logging: WITH_STACKTRACE`, and the tests send invalid requests on purpose. Use `MESSAGE_ONLY` (the library's default) or `NO_LOGGING` in the `test` profile, and check what the library offers to keep stack traces for 5xx only (verify the property names against `error-handling-spring-boot-starter` 5.2.0 before relying on them). Decide whether the showcase itself, which is copied by readers and by the benchmark, should still recommend `WITH_STACKTRACE` |
| `KafkaAvroSerializerConfig` / `KafkaAvroDeserializerConfig values:` | 16,300 lines (101 dumps each) | `io.confluent.kafka.serializers` logs the whole configuration at INFO each time a `DynamicSerializer`/`DynamicDeserializer` is created. Raise that logger to WARN in tests; also check why 101 instances are created (cache or share them if creation is the cost) |
| `ConsumerConfig`, `ProducerConfig`, `AdminClientConfig`, `StreamsConfig values:` | 2,170 lines | Raise `org.apache.kafka.clients.*Config` and `org.apache.kafka.streams.StreamsConfig` to WARN in tests |
| SpringDoc "endpoint is enabled by default", `TenantConfiguration` "No TenantContextProvider", Kafka Streams `state.dir` and "Explicit naming" warnings | ~40 lines | Set the documented properties in the test profile (`springdoc.*`, `state.dir`, explicit naming) or lower the logger for tests; keep the warnings for applications |
| Failure-injection tests: `PubSubUtilConsumeTest`, `KafkaConfigurationTest`, `DynamicDeserializerTest`, thymeleaf `ScreenExceptionHandler`, retries interrupted at shutdown, deliberate `OptimisticLockingFailureException` | ~70 events | The test asserts the behaviour; capture the output (Spring Boot `OutputCaptureExtension` or a Logback `ListAppender`) and assert the message where it carries meaning, otherwise silence that logger for the test only |

Put the shared part in one place instead of a `logback-test.xml` per module: a test resource in a shared test
module, or Surefire `systemPropertyVariables` (`logging.level.*`) in the parent POM. If quiet defaults would also help
applications built with Prefab (they copy the showcase), decide whether `prefab-test` ships them. That is public
behaviour: it then needs reference docs, cheat sheet, recipe and benchmark updates, and a changelog entry.

Never switch the root logger off: an unexpected exception in a test must stay visible, and a failing test keeps its
output (see TASK-538 for reports as artifacts).
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 The log of a full CI run is below 15,000 lines, measured on the same selection as the baseline of 70,223 lines
- [x] #2 No expected 4xx response writes a stack trace in tests; a 5xx or unexpected exception still does
- [x] #3 The configuration dumps are gone from the log at the default level; they can be turned back on with a logger property
- [ ] #4 Each failure-injection test either asserts its log output or silences its logger for that test only
- [x] #5 The configuration lives in one shared place; the notes record the decision on shipping quiet defaults to applications, and if shipped, the docs, cheat sheet, recipe and benchmark updates are part of the change
- [x] #6 A deliberately broken test still shows its stack trace and logs in the CI output
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
### Analysis

- **Configuration dumps.** The logger is `org.apache.kafka.common.config.AbstractConfig`, not `io.confluent.kafka.serializers`:
  the Confluent `KafkaAvro(De)SerializerConfig` classes extend the Kafka `AbstractConfig`, which does the logging, as do
  `ConsumerConfig`, `ProducerConfig`, `AdminClientConfig` and `StreamsConfig`. One logger at WARN silences all of them.
- **101 serializer instances.** The count is test driven: most are `new DynamicSerializer/DynamicDeserializer` calls in plain
  unit tests (`kafka`, `test`, `avro`). An application creates one of each per context, so there is nothing to cache or
  share in production code.
- **Plain tests ignore `logging.level.*`.** Spring Boot only applies those properties after a `SpringApplication` has started
  in the forked JVM, and a module such as `avro` never starts one: it runs with Logback's built-in default (root at DEBUG).
  Surefire `systemPropertyVariables` therefore silenced `kafka` but not `avro`. A Logback file on the test classpath covers
  both kinds of test, and Spring Boot picks `logback-test.xml` up as well.
- **error-handling-spring-boot-starter 5.2.0** (checked against the jar and its configuration metadata):
  `error.handling.exception-logging` is `NO_LOGGING`, `MESSAGE_ONLY` (default) or `WITH_STACKTRACE`;
  `error.handling.full-stacktrace-http-statuses` takes exact codes or the wildcards `50x` and `5xx`;
  `error.handling.full-stacktrace-classes` selects by exception type; `error.handling.log-levels.<status>` sets the level
  (`404`, `40x`, `4xx`). A status that is not listed for stack traces falls back to `exception-logging`.
- **A fixture hid unexpected failures.** Four tests of `ShellScreenTest` rendered `/ui/categories` with an unstubbed mock, so the
  controller threw a `NullPointerException`, the error page rendered and the tests only looked at the shell markup. The
  fixture now stubs the list. The stack traces were a real signal, not expected output.

### Decisions

- **One shared place:** `.mvn/test-logging/logback-test.xml`. The parent POM adds the directory to the test classpath of
  every module with Surefire `additionalClasspathElements` (`${maven.multiModuleProjectDirectory}`, found through the `.mvn`
  marker, also when Maven runs inside a module). Only named loggers are lowered; the root logger stays on INFO. Each level
  can be set back with `-Dlogging.level.<logger>=INFO` (the file reads that property; Spring Boot applies it as well).
- **Showcase recommendation changed.** The showcase variants and `benchmark/apps/shop-2` now set `exception-logging:
  MESSAGE_ONLY`, `full-stacktrace-http-statuses: 5xx` and `log-levels.4xx: WARN`. A client error is one warning line, a
  server error keeps its stack trace at ERROR. `WITH_STACKTRACE` is no longer recommended: readers and the benchmark copy
  this file, and a stack trace for every 400 or 404 buries the failures that matter. No cheat sheet, recipe or benchmark
  entry mentions the property, so none needed a change. `ErrorLoggingConfigurationTest` (showcase, runs in every variant)
  pins the behaviour: a 404 is one WARN line without throwable, a 500 is an ERROR with its stack trace.
- **Not shipped to applications.** `prefab-test` does not carry quiet defaults. Which loggers are noisy depends on the
  application's stack, a shipped `logback-test.xml` would replace the logging setup of every application that uses
  `prefab-test`, and it is public behaviour that would need reference docs, cheat sheet, recipe, benchmark and changelog
  updates. Applications that want it copy the 4xx/5xx setting from the showcase and lower loggers with `logging.level.*`.
  Revisit if the benchmark shows agents struggling with noisy test output.
- **`LogCapture`** (test-jar of `prefab-core`, `be.appify.prefab.core.logging`) captures one logger for one test, keeps its
  events out of the console and restores the logger on close. Failure-injection tests use it and assert the message where
  it carries meaning: `KafkaConfigurationTest`, `DynamicDeserializerTest`, `GenericJsonEventTest`, `PubSubUtilConsumeTest`,
  `GenericPubSubJsonTest`, `PubSubMessageCodecTest`, `SqsUtilTest`, `SqsUtilResetSubscriptionsTest`, `DetailScreenTest`,
  `NavigationTest`, `PrefabThemeResourcesTest`. The start-up diagnostics tests already assert the captured output.
- **HV000271** ("`@Valid` on a container is deprecated") comes from the Thymeleaf fixtures. Moving the annotation to the type
  argument breaks the nested-row error links of the form screens, so the logger is lowered in the shared file and the
  support is tracked in TASK-541.

### Measurements (local, container-free modules)

| Module | Before | After |
|---|---|---|
| `kafka` | 7,297 lines, 80 configuration dumps | 148 lines, 0 dumps |
| `avro` | 24 configuration dumps | 0 dumps (and back with `-Dlogging.level.org.apache.kafka.common.config.AbstractConfig=INFO`) |
| `pubsub` | ~1,800 lines of retries and stack traces | quiet |
| `thymeleaf` | 5 stack traces, 3 warnings, 6 HV000271 warnings | quiet |
| `showcase-inmemory` | 11 ERROR events with stack traces | WARN lines without stack traces, 0 frames |

A deliberately failing test still prints its log event with stack trace and its assertion failure (checked in `avro`).

### Still to verify in CI

The Testcontainers-backed modules cannot pull their images here. The full-run log length (criterion #1), the SNS/SQS and
Pub/Sub retries interrupted at shutdown, and `ProductOptimisticLockingIntegrationTest` need the CI log of this pull request;
the numbers go here when it has run.
<!-- SECTION:NOTES:END -->
