---
id: TASK-497
title: Benchmark runtime hot paths with JMH
status: To Do
assignee: []
created_date: '2026-12-07 12:00'
labels:
  - performance
  - testing
milestone: m-14
dependencies: []
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Prefab has an agent benchmark (`benchmark/`) but no performance benchmark, so runtime regressions and wins are not
measured. Scouting for milestone m-14 found two uncached reflective hot paths by reading code (TASK-494, TASK-495);
there will be more, and they should be found by measurement.

Add a JMH module (named so it is not confused with the agent benchmark, for example `perf/`), not part of the default
reactor build, with benchmarks for:

- reading and writing an aggregate through `PrefabMappingJdbcConverter` (references, single-value records, children);
- decoding a JSON and an Avro event through `FormatDecoding`, with and without a migration;
- a generated service create / getById / list round trip against the in-memory backend;
- rendering a Thymeleaf list screen with 50 rows;
- starting an in-memory `@IntegrationTest` context (includes `InMemoryRepositoriesRegistrar`'s classpath scan).

Run it from a manual or scheduled workflow and keep the results, so a change can be compared with the previous run.
Document how to run one benchmark locally in contributor documentation.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 A JMH module outside the default build benchmarks the five hot paths listed in the description
- [ ] #2 A manual or scheduled workflow runs it and keeps the results for comparison
- [ ] #3 Contributor documentation explains how to run a single benchmark and compare two runs
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
