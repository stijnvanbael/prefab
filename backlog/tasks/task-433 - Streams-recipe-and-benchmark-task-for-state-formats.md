---
id: TASK-433
title: Streams recipe and benchmark task for state formats
status: To Do
assignee: []
created_date: '2026-11-30 18:00'
updated_date: '2026-11-30 18:00'
labels:
  - streams
  - documentation
  - benchmark
milestone: m-7
dependencies:
  - TASK-410
priority: low
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
TASK-410 added `@StreamState(format = …)` and documented it in the feature guide, the annotation reference, the extension
point guide and the cheat sheet. There is no recipe for Prefab Streams yet and the benchmark has one Streams task
(`streams-in-memory`), so the living document rule (recipe and benchmark task for a change of public behaviour) is not
met for state formats. Add a recipe for building a stream topology with state (stores, processors, state format) in
`backlog/docs/recipes/` with a build-verified example, and a benchmark task that makes the agent keep running state in
Avro (or another format) with `@StreamState`.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 A recipe for Prefab Streams state (stores, `StatefulStreamProcessor`, `@StreamState`) with a build-verified example and an index entry
- [ ] #2 A benchmark task whose hidden test fails when state is not stored in the selected format
- [ ] #3 `RecipeDocumentationTest` and `WorkspaceFactoryTest` pass
<!-- AC:END -->
