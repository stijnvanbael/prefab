---
id: TASK-479
title: Use durations for time settings
status: To Do
assignee: []
created_date: '2026-12-05 16:30'
updated_date: '2026-12-07 12:00'
labels:
  - configuration
  - messaging
milestone: m-14
dependencies: []
priority: low
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Found in the second pre-1.0 compatibility scan of 2026-12-05 (decision-020).

Time settings use three styles:

- milliseconds as numbers: `prefab.dlt.retries.minimum-backoff-ms`, `prefab.dlt.retries.maximum-backoff-ms` and
  `@EventHandlerConfig(minimumBackoffMs, maximumBackoffMs)`;
- seconds as an `int`: `@Streaming(heartbeatSeconds)`;
- Spring durations: `prefab.streams.inbox-retention` (`7d`).

Spring Boot's convention is `Duration` values (`500ms`, `30s`). Add duration-valued alternatives
(`prefab.dlt.retries.minimum-backoff`, `maximum-backoff`, annotation attributes taking a duration string) next to the
current ones, deprecate the unit-suffixed names and migrate them with a `prefab-rewrite` recipe. Compatible in a minor
release.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Every time setting accepts a duration; the unit-suffixed names keep working with a deprecation warning
- [ ] #2 A `prefab-rewrite` recipe migrates properties and annotation attributes, and the changelog lists the deprecation
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
