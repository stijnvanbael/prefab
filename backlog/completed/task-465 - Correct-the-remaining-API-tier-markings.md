---
id: TASK-465
title: Correct the remaining API tier markings
status: Done
assignee: []
created_date: '2026-12-05T12:00:00Z'
updated_date: '2026-12-05T14:34:17Z'
labels:
  - api
milestone: m-11
dependencies: []
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Found in the pre-1.0 API audit of 2026-12-05 (decision-020).

Small corrections that are cheap now and breaking (or contradictory) after 1.0:

- `EventRegistry`, `JsonFormat` and `AvroFormat` are public, non-final API classes with public constructors that
  nothing subclasses. Make them `final`, unless subclassing is an intended extension point (then document it).
- `@ScreenField` sits in the API package `core.annotations` but configures only the Thymeleaf screens, which are
  incubating (decision-020 rule 8). Mark it `@Incubating`.
- `SerializationFormatPlugin` Javadoc and `extension-points.md` §8.10 still call the format hook "provisional until the
  plugin contract is frozen", while the changelog says the plugin API is stable. The `format` package is
  `@PrefabInternal`: say that, and that promoting it to API later is an addition.
- Decision-020 rule 4 says a runtime artifact never brings "a processor plugin" onto the runtime classpath, while
  TASK-446 decided that `prefab-kafka`, `prefab-pubsub`, `prefab-sns-sqs`, `prefab-rest` and `prefab-thymeleaf` ship
  their inert plugin classes with a `provided` processor dependency. Reword the rule to match the decision.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 `EventRegistry`, `JsonFormat` and `AvroFormat` are final or documented as extension points
- [x] #2 `@ScreenField` is incubating and the japicmp lists of `prefab-core` exclude it
- [x] #3 No document or Javadoc calls part of the plugin API provisional
- [x] #4 Decision-020 rule 4 matches the TASK-446 decision
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [x] #1 All acceptance criteria are tested
- [x] #2 The build is green
- [x] #3 Code is clean (refactored)
<!-- DOD:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
**Analysis.** `EventRegistry` (core.messaging), `JsonFormat` and `AvroFormat` are new since 0.13.2 in their current packages (0.13.2 had `core.kafka.EventRegistry`), so japicmp has no baseline for them and `final` breaks no compared API. Nothing in the repository subclasses them; `GenericKafkaProducerLineageTest` mocks `EventRegistry`, which Mockito 5's inline mock maker still supports. `@ScreenField` is only read by the Thymeleaf frontend.

**Changes.**
- `EventRegistry`, `JsonFormat`, `AvroFormat` are `final` (not extension points: customize via `EventRegistryCustomizer`, add formats via `SerializationFormat`).
- New architecture rule `BoundaryRules.openConcreteClasses` / `ApiBoundaryTest.concreteApiClassesAreFinal`: a concrete API class that is not an exception must not be subclassable (non-final with a public/protected constructor). Fixture test in `BoundaryRulesTest` (`ApiException`, `NotConstructible`). The rule also found four classes in `prefab-test` (`EventConsumer`, `CapturingDomainEventPublisher`, `PublishedEventsExtension`, `InMemoryEventBus`); three are released, so `final` would be a breaking change. They are listed in `OPEN_CLASSES_PENDING` (stale entries fail) and moved to TASK-470.
- `@ScreenField` is `@Incubating`; `core/pom.xml` excludes it from japicmp; `ApiBoundaryTest.thymeleafFrontendIsIncubating` covers it. Verified that `RuntimeApiCompatibilityTest` fails without the exclude.
- `SerializationFormatPlugin` Javadoc, `PluginApiBoundaryTest` comment and `extension-points.md` (coverage table, §8.10 rules) say the `format` package is internal and that promoting it later is an addition; no doc calls part of the plugin API provisional any more.
- Decision-020 rule 4 now allows a runtime artifact to carry its own inert processor plugin with a `provided` processor dependency (TASK-446); rule 8 and §8.13 name `@ScreenField` in the incubating scope.
- `annotation-reference.md` marks `@ScreenField` incubating; `CHANGELOG.md` breaking entry (Not automated) and `upgrading.md` row.

**Verification.** `mvn verify -pl core,avro` (unit tests + japicmp against 0.13.2), all `api-boundary` tests, Kafka `GenericKafkaProducerLineageTest`, `DynamicDeserializerTest`, `GenericJsonEventTest`.

**No benchmark task / cheat sheet / recipe change.** No guidance subclasses these classes; the cheat sheet already marks the Thymeleaf row (which includes `@ScreenField`) incubating. Generated code is unchanged.
<!-- SECTION:NOTES:END -->
