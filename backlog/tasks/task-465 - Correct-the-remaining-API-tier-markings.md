---
id: TASK-465
title: Correct the remaining API tier markings
status: To Do
assignee: []
created_date: '2026-12-05 12:00'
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
- [ ] #1 `EventRegistry`, `JsonFormat` and `AvroFormat` are final or documented as extension points
- [ ] #2 `@ScreenField` is incubating and the japicmp lists of `prefab-core` exclude it
- [ ] #3 No document or Javadoc calls part of the plugin API provisional
- [ ] #4 Decision-020 rule 4 matches the TASK-446 decision
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
