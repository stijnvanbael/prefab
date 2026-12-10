---
id: TASK-535
title: Silence expected errors and configuration dumps in test logs
status: To Do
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
- [ ] #2 No expected 4xx response writes a stack trace in tests; a 5xx or unexpected exception still does
- [ ] #3 The configuration dumps are gone from the log at the default level; they can be turned back on with a logger property
- [ ] #4 Each failure-injection test either asserts its log output or silences its logger for that test only
- [ ] #5 The configuration lives in one shared place; the notes record the decision on shipping quiet defaults to applications, and if shipped, the docs, cheat sheet, recipe and benchmark updates are part of the change
- [ ] #6 A deliberately broken test still shows its stack trace and logs in the CI output
<!-- AC:END -->
